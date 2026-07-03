# netty-server

A minimal HTTP server built directly on [Netty](https://netty.io/), demonstrating a small
pluggable routing layer, JSON responses via Jackson, and CORS support — without any
web framework.

## Requirements

- JDK 24 (the project targets `maven.compiler.source`/`target` 24)
- Maven 3.9+

## Build & Run

```bash
# Build
mvn clean package

# Run on the default port (8080)
mvn exec:java

# Run on a custom port
mvn exec:java -Dexec.args="9090"
```

The main class is `org.example.Server`. On startup you should see:

```
Netty server started on http://localhost:8080
```

## Architecture

The server wires a standard Netty pipeline for each connection:

```
HttpServerCodec  ->  HttpObjectAggregator (64 KB)  ->  HttpServerHandler
```

- **`Server`** — bootstraps Netty with a boss `EventLoopGroup` (accepts connections) and a
  worker `EventLoopGroup` (handles requests), and binds the pipeline above.
- **`HttpServerHandler`** — reads each `FullHttpRequest`, extracts the method, body (for
  `POST`/`PUT`/`PATCH`), path, and query parameters, then delegates to a route. It also
  handles `OPTIONS` preflight and writes JSON responses with permissive CORS headers.
- **`RequestRoutingContexts`** — a registry mapping the first path segment to a
  `RequestRoute` implementation. Unmatched paths fall through to `UnknownRoute` (404).
- **`RequestRoute` / `RequestRoutingResponse`** — the route contract and its response value
  object (status, body, content type), with helpers like `success(...)`, `failure(...)`,
  and `methodNotAllowed(...)`.
- **`JsonUtil`** — a shared, pre-configured Jackson `ObjectMapper` for serialization and a
  convenient `map(k, v, ...)` builder.

## Routing

Routing keys off the **first path segment**. For example, `GET /health/foo` routes to
`HealthRoute`. Register new routes in `RequestRoutingContexts`:

```java
static {
    routesMap.put("health", HealthRoute.class.getConstructors()[0]);
}
```

To add a route:

1. Create a class implementing `RequestRoute` under `org.example.routes`.
2. Return a `RequestRoutingResponse` (use the static helpers for common statuses).
3. Register it in `RequestRoutingContexts` under its path segment.

## Endpoints

| Method | Path      | Description                          |
|--------|-----------|--------------------------------------|
| `GET`  | `/health` | Health check — returns `{"status":"up"}` |
| any    | `/`       | Root — returns `{}`                  |
| any    | other     | Returns `404` with an error body     |

Non-`GET` requests to `/health` return `405 Method Not Allowed`.

### Example

```bash
curl http://localhost:8080/health
# {"status":"up"}
```

## Project Layout

```
src/main/java/org/example/
├── Server.java                       # Netty bootstrap & entry point
├── HttpServerHandler.java            # Request handling, CORS, response writing
├── router/
│   ├── RequestRoute.java             # Route interface
│   ├── RequestRoutingContexts.java   # Path -> route registry
│   └── RequestRoutingResponse.java   # Response value object
├── routes/
│   ├── HealthRoute.java              # GET /health
│   └── UnknownRoute.java             # 404 fallback
└── utils/
    └── JsonUtil.java                 # Jackson ObjectMapper helpers
```

## Dependencies

- **netty-all** `4.1.115.Final` — networking / HTTP
- **jackson-databind** + **jackson-datatype-jsr310** `2.18.2` — JSON (with Java time support)
- **logback-classic** `1.5.12` — logging
