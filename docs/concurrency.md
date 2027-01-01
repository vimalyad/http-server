# Concurrency and queue limits

The server uses a blocking socket per connection. A worker handles requests on that socket sequentially and returns to the pool when the connection closes. Separate clients can run concurrently.

| Stage | Default behavior |
| --- | --- |
| TCP listener | Requests a backlog of 50 from the operating system. |
| Client queue | Checks for 50 waiting clients before enqueueing. A full queue can trigger 503 and Retry-After. |
| Dispatcher | Submits tasks to a fixed pool of ten workers. |
| Executor | Uses its own unbounded queue. The client queue size does not include these tasks. |
| Persistent connection | Handles up to 100 requests. The advertised 30-second timeout is checked between reads. A blocked read has no socket deadline. |

When ten clients hold connections open, the next request can wait in the executor queue even if the client queue appears empty. The logged queue length therefore describes only the first queue. Measure client latency alongside worker counts.

The shutdown hook closes the listener, requests executor shutdown and waits up to ten seconds before requesting interruption. A thread blocked on socket input may remain blocked until its socket closes.

## Local experiment

Run the [benchmark](../benchmarks/) with one client and then four. Keep the worker count and response file unchanged. The client opens a new connection per request, so the result includes connection setup and excludes keep-alive reuse.
