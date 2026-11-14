# mybackend

A reactive backend service built with Spring Boot 4, Kotlin and WebFlux, backed by PostgreSQL via R2DBC.

## Tech stack

- Kotlin 2.3 on Java 25
- Spring Boot 4.1 (WebFlux, Actuator, DevTools)
- Spring Data R2DBC + PostgreSQL
- Kotlin coroutines / Project Reactor
- Gradle 9 (Kotlin DSL, wrapper included)

## Prerequisites

- JDK 25 (Gradle can provision it through the toolchain if it isn't installed)
- A PostgreSQL instance on `localhost:5432`

## Configuration

The database connection is configured through environment variables:

| Variable            | Description       |
| ------------------- | ----------------- |
| `POSTGRES_DB`       | Database name     |
| `POSTGRES_USERNAME` | Database user     |
| `POSTGRES_PASSWORD` | Database password |

The easiest way to set them is a `.env` file in the project root, which the app loads on startup. Copy the template and fill in your values:

```sh
cp .env.example .env
```

`.env` is git-ignored, so your credentials stay local. Environment variables, if set, take precedence over `.env`.

## Running

With `.env` in place, just run `./gradlew bootRun` (`.\gradlew bootRun` on Windows). Alternatively, pass the variables inline with the Gradle command.

**Windows (PowerShell):**

```powershell
$env:POSTGRES_USERNAME="your_user"; $env:POSTGRES_PASSWORD="your_password"; $env:POSTGRES_DB="your_db"; .\gradlew bootRun
```

Note that `$env:` assignments stay set for the rest of the PowerShell session.

**macOS / Linux (bash, zsh):**

```sh
POSTGRES_USERNAME=your_user POSTGRES_PASSWORD=your_password POSTGRES_DB=your_db ./gradlew bootRun
```

Here the variables apply only to that single command.

The app starts on <http://localhost:8080>. Try it:

```sh
curl "http://localhost:8080/hello?name=Carl"
# Hello Carl!
```

Actuator health check: <http://localhost:8080/actuator/health>

## Building and testing

```sh
./gradlew build   # compile, run tests and package the jar into build/libs
./gradlew test    # run tests only
```

Tests start the full Spring context, so pass the database environment variables the same way as for `bootRun`. On Windows, use `.\gradlew` instead of `./gradlew`.
