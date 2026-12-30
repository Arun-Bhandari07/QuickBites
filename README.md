# QuickBites V3 · `quickbites-production`

Single-restaurant Java 21 backend. Start with [the system walkthrough and recovery runbook](docs/SYSTEM_FLOW.md) or [the design decisions and alternatives](docs/DESIGN_DECISIONS.md). The V3 HTTP contract is `/api/v1`. Clients of the separate V2 implementation need to migrate.

## Start the local stack

Use a JDK 21 and Docker with Compose. From `backend/`, run:

```bash
bash gradlew build
```

Copy `.env.example` to `.env` locally. Set `QB_DB_PASSWORD`, `QB_GRAFANA_PASSWORD` and `QB_ADMIN_PASSWORD` to different strong values. Generate `QB_JWT_SECRET` using `openssl rand -base64 32`. Keep the file private. Bootstrapping `admin` requires 12–72 UTF-8 bytes and at least 12 characters. Remove its password from the environment after initial setup. A restart does not reset existing passwords.

```bash
docker compose up -d --build --wait
docker compose ps
```

The Docker build uses the existing Boot JAR; rebuild with Gradle after Java or resource changes. Flyway creates the schema and roles in an isolated `quickbites_production` database. `docker compose down` stops the local stack and retains named volumes.

| Local URL | Purpose |
| --- | --- |
| [API docs](http://localhost:8080/swagger-ui/index.html) | Set `QB_DOCS=true` for interactive Swagger. POST `/api/v1/auth/sessions` with `username` and `password`, then authorize with the returned `accessToken`. |
| [Catalog](http://localhost:8080/api/v1/catalog/food-items) | Public paginated resource |
| [Grafana](http://localhost:3001) | `admin`, `QB_GRAFANA_PASSWORD`; open **QuickBites • Restaurant operations** or Explore → Tempo/Loki |
| [Prometheus](http://localhost:9090/alerts) | Scrapes the internal management listener and evaluates alerts |
| [Mailpit](http://localhost:8025) | Local-only inbox for email verification and password reset when `QB_EMAIL_ENABLED=true` |

COD runs locally without external accounts. See the walkthrough for Stripe test credentials, optional routing and image storage. For a host JVM use `bash gradlew bootRun` with exported environment variables, PostgreSQL and Redis. Compose `.env` is not loaded by the JVM. The entry point selects `src/main/resources/quickbites-production.yml`; the Gradle resource allowlist excludes V1 local settings and map files.

## Verification

`bash gradlew test` uses isolated PostgreSQL 16 and Redis containers, Spring MVC, a simulated payment provider and real signature validation with a test fixture. `ArchitectureTest` checks the module graph. CI builds the JAR and image. Run `k6 run infrastructure/load-testing/catalog.js` against a local instance for a small smoke test. Results from an empty catalog do not establish production capacity.
