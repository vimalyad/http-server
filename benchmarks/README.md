# Loopback GET benchmark

Build the JAR and launch the server from the repository root with `java -jar target/http-server.jar 18763 127.0.0.1 10`. In another terminal run the following commands with Python 3.

```sh
python3 benchmarks/loopback.py --port 18763 --clients 1
python3 benchmarks/loopback.py --port 18763 --clients 4
```

Each run warms up with 20 requests, then times 200 GETs. Each request opens a new TCP connection and checks the status and full response against the repository’s index.html. Latency includes connection setup, reading the body and checking it. Throughput uses wall-clock time for the measured batch.

## Sample run

| Environment | Clients | Workers | Verified responses | Requests/s | Median | p95 |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| Linux ARM64, JDK 21, isolated loopback | 4 | 10 | 200 | 1,963.7 | 1.89 ms | 2.94 ms |

This short sample uses a warm filesystem and a client on the same host. Logging, JVM warmup and host activity affect the result. It measures this particular run and does not establish sustained or remote capacity.
