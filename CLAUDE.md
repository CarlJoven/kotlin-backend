# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Stack

Spring Boot 4.1 + Kotlin 2.3 on Java 25 (Gradle toolchain), Gradle 9 wrapper with Kotlin DSL. Single module, base package `com.main.mybackend`.

The app is **reactive**: `spring-boot-starter-webflux` (not WebMVC) with R2DBC + PostgreSQL (`r2dbc-postgresql`). Coroutines (`kotlinx-coroutines-reactor`) and `reactor-kotlin-extensions` are on the classpath, so prefer `suspend` functions / `Flow` in controllers and repositories over raw `Mono`/`Flux` where it reads cleaner. Jackson is 3.x (`tools.jackson.*` package, not `com.fasterxml.jackson.*`).

Several Initializr starters are intentionally commented out in [build.gradle.kts](build.gradle.kts) (GraphQL, gRPC server, Security, WebSocket, GCP Pub/Sub and Storage). Uncomment rather than re-adding them; their BOMs (Spring Cloud, Spring Cloud GCP) are already imported.

## Commands

```sh
./gradlew bootRun                      # run the app (port 8080)
./gradlew build                        # compile + test + jar
./gradlew test                         # all tests
./gradlew test --tests "com.main.mybackend.MybackendApplicationTests"   # single class
./gradlew test --tests "*Tests.contextLoads"                           # single method
./gradlew asciidoctor                  # Spring REST Docs (runs tests first; snippets in build/generated-snippets)
```

On Windows PowerShell use `.\gradlew.bat`.

## Configuration

[application.yaml](src/main/resources/application.yaml) reads `POSTGRES_HOST` (`host:port`), `POSTGRES_DB`, `POSTGRES_USERNAME`, `POSTGRES_PASSWORD`, and `JWT_PRIVATE_KEY` / `JWT_PUBLIC_KEY` (ML-DSA key pair as one-line base64 DER or PEM; `java scripts/GenerateJwtKeys.java` prints both `.env` lines).

Profiles: `dev` (default via `spring.profiles.default`), `staging`, `prod`. Overrides live in `application-{profile}.yaml`; select one with `SPRING_PROFILES_ACTIVE` or `--spring.profiles.active=...` (`bootRun --args='--spring.profiles.active=staging'`). Profile names are `const val`s in `configs/Profiles.kt` for use in `@Profile`/`@ActiveProfiles`. The schema lives in `src/main/resources/db/` (one file per function/table/trigger group); `db/master.sql` is the entry point and lists them with psql `\ir` includes, which `DatabaseConfiguration` resolves itself because R2DBC cannot run `\ir`. Add new SQL files to `master.sql` in dependency order. The initializer is `@Profile("!prod")`, so prod does not auto-apply the schema (apply it there with `psql -f src/main/resources/db/master.sql`).

It imports an optional `.env` file from the working directory (`spring.config.import: optional:file:.env[.properties]`), so the usual setup is to copy [.env.example](.env.example) to `.env` (git-ignored) and fill in real values. Real environment variables override `.env`, so they can still be passed inline:

```powershell
# Windows PowerShell
$env:POSTGRES_USERNAME="..."; $env:POSTGRES_PASSWORD="..."; $env:POSTGRES_DB="..."; .\gradlew bootRun
```

```sh
# macOS / Linux
POSTGRES_USERNAME=... POSTGRES_PASSWORD=... POSTGRES_DB=... ./gradlew bootRun
```

The same applies to `test`/`build`: without the variables, the `@SpringBootTest` context fails with a `PlaceholderResolutionException`. Because `db/master.sql` runs on startup (`DatabaseConfiguration` initializer), `contextLoads` needs a reachable Postgres with valid credentials; dummy values are no longer enough.

## Authentication

Stateless JWT auth (`spring-boot-starter-oauth2-resource-server`), configured under `app.auth.*` ([AuthProperties](src/main/kotlin/com/main/mybackend/configs/AuthProperties.kt)):

- `POST /api/v1/auth/login` returns a short-lived access token in the JSON body; the SPA keeps it in memory only (never Web Storage) and sends `Authorization: Bearer …`.
- Access tokens are signed with ML-DSA (post-quantum, FIPS 204; `alg` is the key's parameter set, `ML-DSA-65` by default). Nimbus has no ML-DSA support, so `jwt/MlDsaJwtEncoder` and `jwt/MlDsaReactiveJwtDecoder` build and verify the compact JWS with the JDK provider (JEP 497); the decoder accepts only the configured key's `alg`. Tokens are ~4.5 KB (3309-byte signature), under the 8 KB default request-header limit.
- The refresh token is an opaque value in an `HttpOnly; SameSite=Strict` cookie scoped to `/api/v1/auth`. Only its SHA-256 hash is stored (`auth.refresh_tokens`). `POST /refresh` rotates it (single-use, same family); presenting a rotated token after `reuse-grace-period` revokes the whole family. `POST /logout` revokes the family and clears the cookie.
- [SecurityConfiguration](src/main/kotlin/com/main/mybackend/configs/SecurityConfiguration.kt) is the filter chain: public routes are the three auth endpoints, `POST /api/v1/user` (signup) and the forgot-password pair `POST /api/v1/user/requestPasswordReset` / `resetPassword`; everything else (including actuator) needs a bearer token. New public routes must be added there.
- Password reset: `requestPasswordReset` always returns 202 (no account enumeration) and stores only a SHA-256 hash of a single-use token (`auth.password_reset_tokens`, TTL `password-reset-token-ttl`). The link is built from `PASSWORD_RESET_URL` and handed to a `PasswordResetNotifier`; non-prod logs it, prod has no delivery until a real sender (e.g. email) replaces `UnconfiguredPasswordResetNotifier`. A successful reset revokes all refresh tokens.
- Rate limiting: `ratelimit/RateLimitFilter` applies per-client-IP token buckets to every request (`app.rate-limit.*` in `application.yaml`; first matching rule wins, else `default-limit`; 429 + `Retry-After` when exceeded). State is in-memory per instance. New sensitive endpoints should get their own rule.
- CSRF is disabled on purpose (bearer tokens + SameSite=Strict cookie). `dev` sets `cookie-secure: false` for plain http.

## Commented-out leftovers

Besides the optional starters, these Initializr leftovers are commented out (not deleted) in [build.gradle.kts](build.gradle.kts):

- JPA: `spring-boot-starter-data-jpa`, `kotlin("plugin.jpa")` and the `allOpen` block. Use Spring Data R2DBC (`@Table`, `CoroutineCrudRepository`) for persistence.
- The `com.google.protobuf` plugin (re-enable together with the gRPC starter).
- Test starters for the disabled features (`data-jpa-test`, `graphql-test`, `grpc-server-test`, `security-test`, `websocket-test`) and the MVC-specific `webmvc-test` / `spring-restdocs-mockmvc`. For WebFlux endpoints use `WebTestClient` (and `spring-restdocs-webtestclient` for REST Docs).

When enabling a feature, uncomment its starter together with its matching test starter.

## Code conventions

- Compiler flags: `-Xjsr305=strict` (Spring nullability annotations are enforced in Kotlin types) and `-Xannotation-default-target=param-property`.
- Indentation is currently mixed (tabs from Initializr, 4 spaces in newer code); match the surrounding code.
- Commit messages follow Conventional Commits (`chore(init): ...`).
