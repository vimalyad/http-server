# HTTP behavior

The following request uses the default address. Each line ends with CRLF, including the blank line after the headers.

```http
GET /about.html HTTP/1.1
Host: 127.0.0.1:8080
Connection: close

```

Compare the response headers with the actual file using `curl -i http://127.0.0.1:8080/about.html`.

| Request | Behavior |
| --- | --- |
| GET / | Returns index.html as UTF-8 HTML. |
| GET /photo.jpg | Returns an attachment with a byte count and filename. PNG, JPEG and TXT extensions are also supported. |
| POST /upload with JSON | Saves the parsed body to disk and returns a generated path. POST handling is shared across accepted paths. JSON files are excluded from the GET extension list. |
| Missing Host or malformed request | 400 Bad Request |
| Host mismatch or rejected path | 403 Forbidden |
| Missing file with a supported extension | 404 Not Found |
| PUT, DELETE, PATCH or OPTIONS | 405 Method Not Allowed with an Allow header for GET and POST |
| Unsupported extension or POST media type | 415 Unsupported Media Type |

## Message boundaries

A persistent connection can carry multiple responses. Read the declared Content-Length bytes before starting the next response. The integration suite checks two responses over one socket.

Use short ASCII JSON payloads for these examples. The request parser applies an 8 KiB size check, but the body reader counts characters and performs a single read. Fragmented or multibyte bodies can be misread. The size check is not a hard memory limit. Browser URL normalization can also change paths before the request reaches the server.
