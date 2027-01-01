# Architecture

The listener accepts sockets. A separate dispatcher takes clients from the queue and submits one task per connection. Request parsing and response formatting run inside the worker.

```mermaid
flowchart LR
    C[Client] --> S[ServerSocket]
    S --> Q[Client queue]
    Q --> D[Queue processor]
    D --> E[Executor queue]
    E --> W[Worker thread]
    W --> H[ClientHandler]
    H --> P[RequestHandler]
    H --> F[(Static files and uploads)]
    H --> R[ResponseHandler]
    R --> C
```

## Request lifecycle

```mermaid
sequenceDiagram
    participant Client
    participant Server
    participant Worker as ClientHandler
    participant Parser as RequestHandler
    participant Files as Resource directory
    participant Response as ResponseHandler
    Client->>Server: Open TCP connection
    Server->>Worker: Dispatch connection through executor
    loop While connection remains open
        Client->>Worker: Request line, headers and optional body
        Worker->>Parser: Parse message and check host, path and method
        alt Invalid request
            Worker->>Response: Select error status
        else GET
            Worker->>Files: Read static file
            Worker->>Response: Send HTML or attachment
        else POST
            Worker->>Files: Save accepted JSON
            Worker->>Response: Send 201 and file path
        end
        Response-->>Client: Status, headers and body bytes
    end
```

## Code map

- [Main](../src/main/java/io/github/vimalyad/http/Main.java) parses the port, address and worker count.
- [Server](../src/main/java/io/github/vimalyad/http/server/Server.java) owns the listener, dispatch thread, worker pool and shutdown hook.
- [ClientHandler](../src/main/java/io/github/vimalyad/http/handlers/ClientHandler.java) reads requests and performs file operations.
- [RequestHandler](../src/main/java/io/github/vimalyad/http/handlers/RequestHandler.java) constructs the request object and checks headers and paths.
- [ResponseHandler](../src/main/java/io/github/vimalyad/http/handlers/ResponseHandler.java) formats status lines, headers and payloads.
