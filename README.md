# netty-server

A minimal HTTP server built directly on [Netty](https://netty.io/), demonstrating a small
pluggable routing layer, JSON responses via Jackson, YAML-based configuration, JWT
authentication for protected routes, and a layered persistence stack (service → repository →
PostgreSQL via HikariCP) with a register/login flow and BCrypt-hashed passwords — without any
web framework.

## Requirements

- JDK 24 (the project targets `maven.compiler.source`/`target` 24)
- Maven 3.9+
- PostgreSQL (any recent version; the connection is read from config — see below)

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
db:
  url: ${DB_URL:jdbc:postgresql://localhost:5432/postgres}
  username: ${DB_USERNAME:postgres}
  password: ${DB_PASSWORD:postgres}
  pool:
    max-size: ${DB_POOL_MAX_SIZE:10}
    min-idle: ${DB_POOL_MIN_IDLE:2}
```

**Auth**

- **`token-secret`** — HMAC-SHA256 signing secret. Must be **≥ 32 bytes**. If `TOKEN_SECRET`
  is unset, a built-in development default is used and a warning is logged. **Always set
  `TOKEN_SECRET` in production.**
- **`header`** — request header carrying the token (default `Authorization`).
- **`bearer-prefix`** — prefix stripped from the header value (default `Bearer `).

**Database**

- **`url` / `username` / `password`** — PostgreSQL JDBC connection settings.
- **`pool.max-size` / `pool.min-idle`** — HikariCP pool sizing.
- The pool is built once at startup and **fails fast** if the database is unreachable, so a bad
  connection surfaces immediately rather than on the first request.

```bash
export TOKEN_SECRET="a-strong-secret-at-least-32-bytes-long!"
export DB_URL="jdbc:postgresql://localhost:5432/mydb"
export DB_USERNAME="myuser"
export DB_PASSWORD="mypassword"
mvn exec:java
```

`AppConfig` is a singleton accessed via `AppConfig.get()`; DB settings are exposed as an
immutable `DbSettings` record via `AppConfig.get().getDb()`.

### Database schema

The register/login flow expects a `users` table:

```sql
CREATE TABLE users (
    id            UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    name          TEXT NOT NULL,
    email         TEXT NOT NULL UNIQUE,
    password_hash TEXT NOT NULL,
    created_at    TIMESTAMPTZ NOT NULL DEFAULT now()
);
```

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
  helpers like `success(...)`, `created(...)`, `badRequest(...)`, `unauthorized(...)`,
  `conflict(...)`, and `methodNotAllowed(...)`.
- **`JsonUtil`** — a shared, pre-configured Jackson `ObjectMapper` for serialization plus a
  convenient `map(k, v, ...)` builder.

### Layered persistence

Requests flow through clean layers so each concern is isolated and independently testable:

```
routes (HTTP)  ->  service (business logic)  ->  repository (data access)  ->  db (infra)
```

- **routes** — thin HTTP adapters: parse a request DTO, validate presence, delegate to a
  service, and map domain exceptions to HTTP statuses. No business logic.
- **`UserService`** — register / login / list-users logic (hashing, token issuing, uniqueness
  checks). Its `UserRepository` and `TokenValidator` are constructor-injected, so it is unit
  tested without a database.
- **`UserRepository`** — data access returning the typed `User` domain model (never raw maps).
- **`db`** — infrastructure only:
  - **`Database`** — owns the HikariCP `DataSource`; `init()` builds/validates the pool at
    startup, `getConnection()` hands out pooled connections, `close()` shuts it down.
  - **`Db`** — a small JDBC executor (`query` / `queryOne` / `update`) using
    try-with-resources and positional parameters, mapping rows via a `RowMapper<T>`.
- **DTOs / model** — `RegisterRequest`, `LoginRequest`, `AuthResponse`, and `UserView` are the
  API contracts; `User` is the internal domain model. `UserView` omits `password_hash`, so it
  is structurally impossible to leak the hash in a response.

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

### Register & login

Two public endpoints issue tokens backed by the database:

- **`POST /register`** — validates the body, rejects a duplicate email (`409`), hashes the
  password with **BCrypt** (`PasswordEncoder`), stores the user, and returns `201` with a JWT.
- **`POST /login`** — verifies the password against the stored BCrypt hash and returns a JWT.
  Unknown email and wrong password both return the same generic `401` to avoid revealing which
  emails are registered.

Passwords are **never stored in plain text** — only the salted BCrypt hash is persisted, and
it is never included in any API response.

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
    routesMap.put("register", RegisterRoute.class.getConstructors()[0]);
    routesMap.put("login", LoginRoute.class.getConstructors()[0]);
}
```

To add a route:

1. Create a class extending `BaseRoute` under `org.example.routes`.
2. Implement `handle(...)`, returning a `RequestRoutingResponse` (use the static helpers for
   common statuses).
3. Optionally override `isAuthNeeded()` to require a valid JWT.
4. Register it in `RequestRoutingContexts` under its path segment.

## Endpoints

| Method | Path        | Auth | Description                                                     |
|--------|-------------|------|-----------------------------------------------------------------|
| `GET`  | `/health`   | no   | Health check — returns `{"status":"up"}`                        |
| `POST` | `/register` | no   | Creates a user (BCrypt-hashed password); returns `201` + a JWT  |
| `POST` | `/login`    | no   | Verifies credentials; returns a JWT                             |
| `GET`  | `/users`    | yes  | Returns all users (from PostgreSQL) + the caller's name         |
| any    | `/`         | no   | Root — returns `{}`                                             |
| any    | other       | no   | Returns `404` with an error body                                |

Requests with an unsupported method (e.g. non-`POST` to `/login`) return `405 Method Not Allowed`.

### Examples

```bash
# Public
curl http://localhost:8080/health
# {"status":"up"}

# Register — returns a token and the created user
curl -X POST http://localhost:8080/register \
  -H "Content-Type: application/json" \
  -d '{"name":"Alice","email":"alice@example.com","password":"s3cr3t-pass"}'
# {"token":"<jwt>","user":{"id":"<uuid>","name":"Alice","email":"alice@example.com"}}   (201)

# Login — returns a token
curl -X POST http://localhost:8080/login \
  -H "Content-Type: application/json" \
  -d '{"email":"alice@example.com","password":"s3cr3t-pass"}'
# {"token":"<jwt>","user":{"id":"<uuid>","name":"Alice","email":"alice@example.com"}}

# Protected — requires a valid JWT
curl http://localhost:8080/users \
  -H "Authorization: Bearer <token>"
# {"requestedBy":"Alice","users":[{"id":"<uuid>","name":"Alice","email":"alice@example.com"}]}

# Without a token
curl http://localhost:8080/users
# {"error":"invalid or missing auth token"}   (401)
```

## Project Layout

```
src/main/java/org/example/
├── Server.java                       # Netty bootstrap, DB pool lifecycle & entry point
├── HttpServerHandler.java            # Request handling, auth, CORS, response writing
├── config/
│   ├── AppConfig.java                # YAML config + ${VAR} placeholder resolution
│   └── DbSettings.java               # Immutable DB/pool settings record
├── auth/
│   ├── AuthInfo.java                 # Authenticated principal (subject + claims)
│   ├── TokenValidator.java           # Token validate/create contract
│   ├── JwtTokenValidator.java        # JJWT-based HS256 implementation
│   └── PasswordEncoder.java          # BCrypt password hashing / verification
├── db/
│   ├── Database.java                 # HikariCP pool (init/getConnection/close)
│   ├── Db.java                       # JDBC executor (query/queryOne/update)
│   └── RowMapper.java                # ResultSet row -> object mapper
├── model/
│   └── User.java                     # Domain model
├── dto/
│   ├── RegisterRequest.java          # POST /register body
│   ├── LoginRequest.java             # POST /login body
│   ├── AuthResponse.java             # token + public user view
│   └── UserView.java                 # Public user projection (no password hash)
├── exception/
│   ├── DuplicateEmailException.java  # -> 409
│   └── InvalidCredentialsException.java  # -> 401
├── repository/
│   └── UserRepository.java           # User data access (returns User)
├── service/
│   └── UserService.java              # register / login / listUsers business logic
├── router/
│   ├── RequestRoute.java             # Route interface (auth-aware)
│   ├── BaseRoute.java                # Abstract base holding AuthInfo
│   ├── RequestRoutingContexts.java   # Path -> route registry
│   └── RequestRoutingResponse.java   # Response value object
├── routes/
│   ├── HealthRoute.java              # GET /health (public)
│   ├── RegisterRoute.java            # POST /register (public)
│   ├── LoginRoute.java               # POST /login (public)
│   ├── UsersRoute.java               # GET /users (protected)
│   └── UnknownRoute.java             # 404 fallback
└── utils/
    └── JsonUtil.java                 # Jackson ObjectMapper helpers

src/main/resources/
└── application.yaml                  # Auth & database config

src/test/java/org/example/
├── auth/
│   ├── AuthInfoTest.java             # AuthInfo claim accessors & immutability
│   ├── JwtTokenValidatorTest.java    # JWT validate/create round-trips & failure modes
│   └── PasswordEncoderTest.java      # BCrypt hashing / verification
├── repository/
│   └── InMemoryUserRepository.java   # In-memory repository fake for service tests
└── service/
    └── UserServiceTest.java          # register / login / listUsers logic
```

## Testing

```bash
mvn test
```

Tests use JUnit 5 and require **no database** — `UserService` is exercised against an in-memory
`UserRepository` fake, and `AppConfig` only parses config (it opens no connection). `AppConfig`
resolves `${TOKEN_SECRET}` from system properties too, and the Surefire plugin supplies a fixed
test secret so JWT fixtures sign and verify consistently.

## Dependencies

- **netty-all** `4.1.115.Final` — networking / HTTP
- **jackson-databind** + **jackson-datatype-jsr310** `2.18.2` — JSON (with Java time support)
- **jjwt** (`jjwt-api` / `jjwt-impl` / `jjwt-jackson`) `0.12.6` — JWT creation & validation
- **snakeyaml** `2.3` — YAML config parsing
- **postgresql** `42.7.4` — PostgreSQL JDBC driver
- **HikariCP** `6.2.1` — JDBC connection pool
- **jbcrypt** `0.4` — BCrypt password hashing
- **logback-classic** `1.5.12` — logging
- **junit-jupiter** `5.11.4` — testing (test scope)
