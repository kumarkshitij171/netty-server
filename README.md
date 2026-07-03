# netty-server

A minimal HTTP server built directly on [Netty](https://netty.io/), demonstrating a small
pluggable routing layer, JSON responses via Jackson, YAML-based configuration, and JWT
authentication for protected routes — without any web framework.

## Requirements

- JDK 24 (the project targets `maven.compiler.source`/`target` 24)
- Maven 3.9+

## Build & Run

```bash
# Build
mvn clean package

# Run tests
mvn test

# Run on the default port (8080)
mvn exec:java

# Run on a custom port
mvn exec:java -Dexec.args="9090"
```

The main class is `org.example.Server`. Configuration is loaded and validated up front, so a
misconfigured setup fails fast at startup. On success you should see:

```
Netty server started on http://localhost:8080
```

## Configuration

Config lives in `src/main/resources/application.yaml` and supports `${VAR}` / `${VAR:default}`
placeholders resolved against **environment variables**, then **system properties**, then the
inline default:

```yaml
auth:
  token-secret: ${TOKEN_SECRET}
  header: Authorization
  bearer-prefix: "Bearer "
```

- **`token-secret`** — HMAC-SHA256 signing secret. Must be **≥ 32 bytes**. If `TOKEN_SECRET`
  is unset, a built-in development default is used and a warning is logged. **Always set
  `TOKEN_SECRET` in production.**
- **`header`** — request header carrying the token (default `Authorization`).
- **`bearer-prefix`** — prefix stripped from the header value (default `Bearer `).

```bash
export TOKEN_SECRET="a-strong-secret-at-least-32-bytes-long!"
mvn exec:java
```

`AppConfig` is a singleton accessed via `AppConfig.get()`.

## Architecture

The server wires a standard Netty pipeline for each connection:

```
HttpServerCodec  ->  HttpObjectAggregator (64 KB)  ->  HttpServerHandler
```

- **`Server`** — bootstraps Netty with a boss `EventLoopGroup` (accepts connections) and a
  worker `EventLoopGroup` (handles requests), and binds the pipeline above. Calls
  `AppConfig.get()` at startup to validate configuration early.
- **`HttpServerHandler`** — reads each `FullHttpRequest`, extracts the method, body (for
  `POST`/`PUT`/`PATCH`), path, and query parameters, resolves a route, enforces JWT auth for
  protected routes, then writes JSON responses with permissive CORS headers. It also handles
  `OPTIONS` preflight.
- **`AppConfig`** — loads `application.yaml` (via SnakeYAML) and resolves placeholders.
- **`RequestRoutingContexts`** — a registry mapping the first path segment to a
  `RequestRoute` implementation. Unmatched paths fall through to `UnknownRoute` (404).
- **`RequestRoute` / `BaseRoute`** — the route contract and an abstract base that stores the
  authenticated `AuthInfo`. Routes opt into auth by overriding `isAuthNeeded()`.
- **`RequestRoutingResponse`** — the response value object (status, body, content type), with
  helpers like `success(...)`, `failure(...)`, and `methodNotAllowed(...)`.
- **`JsonUtil`** — a shared, pre-configured Jackson `ObjectMapper` for serialization plus a
  convenient `map(k, v, ...)` builder.

## Authentication

Routes that override `isAuthNeeded()` to return `true` require a valid JWT.

- The token is read from the configured auth header (default `Authorization`), with the
  `Bearer ` prefix stripped.
- **`JwtTokenValidator`** verifies the HS256 signature and expiry using the configured secret.
  On success it returns an **`AuthInfo`** (subject + claims such as `name`/`email`); on any
  failure (missing, malformed, tampered, expired, or wrong-secret) it returns `null` and the
  handler responds `401 Unauthorized`.
- Validated `AuthInfo` is injected into the route via `setAuthInfo(...)`, so handlers can read
  `getAuthInfo().getName()`, `.getEmail()`, `.getSubject()`, etc.

### Generating a test token

`JwtTokenValidator` has a `main` for minting tokens locally (uses the configured secret):

```bash
mvn compile
mvn exec:java -Dexec.mainClass=org.example.auth.JwtTokenValidator \
  -Dexec.args="Alice alice@example.com 3600000"
# prints a signed JWT (args: name, email, ttlMillis)
```

## Routing

Routing keys off the **first path segment**. For example, `GET /health/foo` routes to
`HealthRoute`. Register new routes in `RequestRoutingContexts`:

```java
static {
    routesMap.put("health", HealthRoute.class.getConstructors()[0]);
    routesMap.put("users", UsersRoute.class.getConstructors()[0]);
}
```

To add a route:

1. Create a class extending `BaseRoute` under `org.example.routes`.
2. Implement `handle(...)`, returning a `RequestRoutingResponse` (use the static helpers for
   common statuses).
3. Optionally override `isAuthNeeded()` to require a valid JWT.
4. Register it in `RequestRoutingContexts` under its path segment.

## Endpoints

| Method | Path      | Auth | Description                                             |
|--------|-----------|------|---------------------------------------------------------|
| `GET`  | `/health` | no   | Health check — returns `{"status":"up"}`                |
| `GET`  | `/users`  | yes  | Returns a sample user list + the caller's name          |
| any    | `/`       | no   | Root — returns `{}`                                     |
| any    | other     | no   | Returns `404` with an error body                        |

Non-`GET` requests to `/health` and `/users` return `405 Method Not Allowed`.

### Examples

```bash
# Public
curl http://localhost:8080/health
# {"status":"up"}

# Protected — requires a valid JWT
curl http://localhost:8080/users \
  -H "Authorization: Bearer <token>"
# {"requestedBy":"Alice","users":[{"id":1,"name":"Alice"},{"id":2,"name":"Bob"}]}

# Without a token
curl http://localhost:8080/users
# {"error":"invalid or missing auth token"}   (401)
```

## Project Layout

```
src/main/java/org/example/
├── Server.java                       # Netty bootstrap & entry point
├── HttpServerHandler.java            # Request handling, auth, CORS, response writing
├── config/
│   └── AppConfig.java                # YAML config + ${VAR} placeholder resolution
├── auth/
│   ├── AuthInfo.java                 # Authenticated principal (subject + claims)
│   ├── TokenValidator.java           # Token validate/create contract
│   └── JwtTokenValidator.java        # JJWT-based HS256 implementation
├── router/
│   ├── RequestRoute.java             # Route interface (auth-aware)
│   ├── BaseRoute.java                # Abstract base holding AuthInfo
│   ├── RequestRoutingContexts.java   # Path -> route registry
│   └── RequestRoutingResponse.java   # Response value object
├── routes/
│   ├── HealthRoute.java              # GET /health (public)
│   ├── UsersRoute.java               # GET /users (protected)
│   └── UnknownRoute.java             # 404 fallback
└── utils/
    └── JsonUtil.java                 # Jackson ObjectMapper helpers

src/main/resources/
└── application.yaml                  # Auth / config

src/test/java/org/example/auth/
├── AuthInfoTest.java                 # AuthInfo claim accessors & immutability
└── JwtTokenValidatorTest.java        # JWT validate/create round-trips & failure modes
```

## Testing

```bash
mvn test
```

Tests use JUnit 5. `AppConfig` resolves `${TOKEN_SECRET}` from system properties too, and the
Surefire plugin supplies a fixed test secret so JWT fixtures sign and verify consistently.

## Dependencies

- **netty-all** `4.1.115.Final` — networking / HTTP
- **jackson-databind** + **jackson-datatype-jsr310** `2.18.2` — JSON (with Java time support)
- **jjwt** (`jjwt-api` / `jjwt-impl` / `jjwt-jackson`) `0.12.6` — JWT creation & validation
- **snakeyaml** `2.3` — YAML config parsing
- **logback-classic** `1.5.12` — logging
- **junit-jupiter** `5.11.4` — testing (test scope)
