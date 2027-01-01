package io.github.vimalyad.http;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.net.*;
import java.net.http.HttpClient;
import java.net.http.HttpResponse;
import java.nio.file.*;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static java.net.http.HttpRequest.*;
import static java.net.http.HttpResponse.BodyHandlers;
import static java.nio.charset.StandardCharsets.*;
import static org.junit.jupiter.api.Assertions.*;

class ServerIT {
    @TempDir static Path work;
    static Process server;
    static int port;
    static String host;
    static final HttpClient client = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1)
            .connectTimeout(Duration.ofSeconds(3)).build();

    @BeforeAll static void start() throws Exception {
        Path files = Files.createDirectories(work.resolve("src/main/resources"));
        try (var resources = Files.list(Path.of("src/main/resources"))) {
            for (Path source : resources.filter(Files::isRegularFile).collect(Collectors.toList())) {
                Files.copy(source, files.resolve(source.getFileName()));
            }
        }
        try (ServerSocket listener = new ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"))) {
            port = listener.getLocalPort();
        }
        host = "127.0.0.1:" + port;
        Path log = work.resolve("console.log");
        server = new ProcessBuilder(Path.of(System.getProperty("java.home"), "bin", "java").toString(),
                "-jar", Path.of("target/http-server.jar").toAbsolutePath().toString(), String.valueOf(port))
                .directory(work.toFile()).redirectErrorStream(true).redirectOutput(log.toFile()).start();
        for (int i = 0; i < 200 && server.isAlive(); i++) {
            if (Files.readString(log).contains("HTTP Server started on http://" + host)) return;
            Thread.sleep(50);
        }
        fail(Files.readString(log));
    }

    @AfterAll static void stop() throws Exception {
        if (server == null) return;
        server.destroy();
        if (!server.waitFor(12, TimeUnit.SECONDS)) server.destroyForcibly().waitFor();
    }

    static Builder request(String path) {
        return newBuilder(URI.create("http://" + host + path)).timeout(Duration.ofSeconds(5));
    }

    @ParameterizedTest
    @CsvSource({"/,200", "/about.html,200", "/test.html,200", "/contact.html,200",
                "/missing.html,404", "/document.pdf,415"})
    void get(String path, int status) throws Exception {
        var response = client.send(request(path).build(), BodyHandlers.ofByteArray());
        assertEquals(status, response.statusCode());
        assertEquals(response.body().length, response.headers().firstValueAsLong("Content-Length").orElseThrow());
        assertTrue(response.headers().firstValue("Content-Type").orElseThrow().startsWith("text/html"));
    }

    @Test void binaryDownload() throws Exception {
        var response = client.send(request("/photo.jpg").build(), BodyHandlers.ofByteArray());
        assertEquals(200, response.statusCode());
        assertTrue(response.headers().firstValue("Content-Disposition").orElseThrow().contains("photo.jpg"));
        assertArrayEquals(Files.readAllBytes(Path.of("src/main/resources/photo.jpg")), response.body());
    }

    @Test void unsupportedMethod() throws Exception {
        var response = client.send(request("/").DELETE().build(), BodyHandlers.discarding());
        assertEquals(405, response.statusCode());
        assertEquals("GET, POST", response.headers().firstValue("Allow").orElseThrow());
    }

    static HttpResponse<String> upload(String type, String body) throws Exception {
        return client.send(request("/upload").header("Content-Type", type)
                .POST(BodyPublishers.ofString(body)).build(), BodyHandlers.ofString());
    }

    @Test void uploadWritesJson() throws Exception {
        String json = "{\"message\":\"hello\"}";
        var response = upload("application/json", json);
        assertEquals(201, response.statusCode());
        String path = JsonParser.parseString(response.body()).getAsJsonObject().get("filepath").getAsString();
        assertTrue(path.matches("/uploads/upload_[a-zA-Z0-9_-]+[.]json"));
        assertEquals(json, Files.readString(work.resolve("src/main/resources" + path)));
    }

    @Test void malformedJson() throws Exception {
        assertEquals(400, upload("application/json", "{").statusCode());
    }

    @Test void wrongMediaType() throws Exception {
        assertEquals(415, upload("text/plain", "demo").statusCode());
    }

    @Test void concurrentClients() throws Exception {
        List<CompletableFuture<HttpResponse<Void>>> results = IntStream.range(0, 5)
                .mapToObj(i -> client.sendAsync(request("/contact.html").build(), BodyHandlers.discarding()))
                .collect(Collectors.toList());
        for (var result : results) assertEquals(200, result.get(6, TimeUnit.SECONDS).statusCode());
    }

    static String exchange(String... requests) throws Exception {
        try (Socket socket = new Socket("127.0.0.1", port)) {
            socket.setSoTimeout(5000);
            for (String text : requests) socket.getOutputStream().write(text.getBytes(US_ASCII));
            return new String(socket.getInputStream().readAllBytes(), ISO_8859_1);
        }
    }

    @Test void twoRequestsOnOneSocket() throws Exception {
        String wire = exchange("GET / HTTP/1.1\r\nHost: " + host + "\r\n\r\n",
                "GET /missing.html HTTP/1.1\r\nHost: " + host + "\r\nConnection: close\r\n\r\n");
        assertTrue(wire.startsWith("HTTP/1.1 200"));
        assertTrue(wire.indexOf("HTTP/1.1 404") > 0);
    }

    @Test void missingHost() throws Exception {
        assertTrue(exchange("GET / HTTP/1.1\r\nConnection: close\r\n\r\n").startsWith("HTTP/1.1 400"));
    }

    @Test void wrongHost() throws Exception {
        assertTrue(exchange("GET / HTTP/1.1\r\nHost: example.invalid\r\nConnection: close\r\n\r\n")
                .startsWith("HTTP/1.1 403"));
    }
}
