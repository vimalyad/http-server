# HTTP Server

A multithreaded Java server built on TCP sockets. Follow a browser request from `ServerSocket.accept()` to a response written as bytes. The server implements a subset of HTTP/1.1 for local experiments with static files, JSON uploads and persistent connections.

## Run locally

Use JDK 21 and Maven 3.9. From the repository root, run these commands.

```sh
mvn clean verify
java -jar target/http-server.jar
```

Open the [home page](http://127.0.0.1:8080/) or [interactive test console](http://127.0.0.1:8080/test.html). Run the JAR from the checkout because it reads files from `src/main/resources` on disk. Press Ctrl+C to stop it.

The optional arguments are port, bind address and worker count. For example, `java -jar target/http-server.jar 9090 127.0.0.1 4` starts four workers on port 9090. The defaults are port 8080, loopback and ten workers.

## Try an exchange

In a second terminal, compare a page, an attachment and a JSON upload.

```sh
curl -i http://127.0.0.1:8080/about.html
curl -i http://127.0.0.1:8080/sample1.txt
curl -i -H 'Content-Type: application/json' -d '{"message":"hello"}' http://127.0.0.1:8080/upload
```

A successful upload returns 201 and a generated path. Inspect the file under `src/main/resources/uploads/`. Uploads and `server.log` are local artifacts. Use disposable data only.

## Explore the implementation

| Question | Guide |
| --- | --- |
| How does the server pass a socket to a worker? | [Architecture and request lifecycle](docs/architecture.md) |
| What does a request look like on the wire? | [HTTP behavior](docs/http-protocol.md) |
| What happens when workers are busy? | [Concurrency and queue limits](docs/concurrency.md) |
| What was the initial design targeting? | [Design requirements](docs/requirements.md) |
| How does this compare with a sequential server? | [Computer Networks HTTP example](https://github.com/vimalyad/computer-networks/tree/master/03-application-layer/http) |

## Inspect the connection lifecycle

Compare two requests on a persistent connection with two requests that open separate connections. Follow the request boundary, response length and socket cleanup in the [source](src/). For smaller TCP and HTTP examples, see [Computer Networks](https://github.com/vimalyad/computer-networks).

## Verification

- `mvn clean verify` builds the JAR and runs [JUnit integration tests](src/test/java/io/github/vimalyad/http/ServerIT.java) on an ephemeral loopback port with a temporary content directory. No separately running server is required.
- With the server running, use PowerShell 7 and `pwsh -File scripts/test-server.ps1 -Port 8080`. These checks create sample uploads.
- Run the [loopback benchmark](benchmarks/) to measure complete GET requests.
- [CI](.github/workflows/ci.yml) runs Maven verification on pushes and pull requests to main.

## Scope

Keep this learning server on loopback. It buffers files in memory, uses a character-based request reader and does not implement TLS, authentication or chunked transfer encoding. Idle clients can occupy workers and the executor queue can grow without a fixed bound.

Maintained by [Vimal Kumar Yadav](https://github.com/vimalyad).
