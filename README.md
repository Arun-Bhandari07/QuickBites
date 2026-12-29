# QuickBites Core (V2)

Single-restaurant REST backend. Java 21, Spring Boot, PostgreSQL, Flyway and Spring Security JWT. The original app is on `main`; switch back to this version with `git switch quickbites-core`.

## Run locally

Create a **new** PostgreSQL database named `quickbites_core` owned by your application database user. Flyway initializes the schema and grants on first startup. V2 uses `src/main/resources/quickbites-core.yml`; the original ignored `application.properties` is not a V2 configuration file.

```bash
export CORE_DB_USER=postgres  # change to your database user
read -rsp 'PostgreSQL password: ' CORE_DB_PASSWORD; export CORE_DB_PASSWORD
export CORE_JWT_SECRET="$(openssl rand -base64 32)"
read -rsp 'Initial admin password: ' CORE_ADMIN_PASSWORD; export CORE_ADMIN_PASSWORD
bash gradlew bootRun
```

`CORE_DB_URL` defaults to `jdbc:postgresql://localhost:5432/quickbites_core`. Protect the JWT secret and keep it stable between runs if existing tokens should remain valid. Use a base64-encoded 32-byte random key. Set `CORE_ADMIN_PASSWORD` (12+ characters, at most 72 UTF-8 bytes) to create `admin` once. Unset it after bootstrap; it does not reset an existing password.

Open [Swagger UI](http://localhost:8080/swagger-ui/index.html). Log in via `POST /api/v1/auth/login` with `{"username":"admin","password":"..."}`. Paste the returned `accessToken` into **Authorize**. Tokens last 15 minutes; log in again after expiry. Grants are loaded from the database on each authenticated request.

## API overview

| Resource | Operations |
| --- | --- |
| `/api/v1/auth/signup/customer` | POST `userName`, `firstName`, `lastName`, `email`, `password` (8+ characters, at most 72 UTF-8 bytes). Registration always assigns `ROLE_CUSTOMER`. |
| `/api/v1/users/me` | GET or PUT the current profile. |
| `/api/v1/admin/users` | GET list, POST customer; GET, PUT or DELETE `/{id}`. Admins replace memberships with PUT `/{id}/roles` and `{"roleIds":[...]}`. |
| `/api/v1/admin/roles`, `/api/v1/admin/permissions` | Admin CRUD. Role bodies include `name`, `description`, `permissionIds`. Role names start with `ROLE_`; permission names cannot. Built-in names are reserved. Custom grants have no effect until checked by code. |
| `/public/food-categories`, `/public/food-items`, `/public/food-variants` | GET lists or `/{id}`. Availability flags control ordering. |
| `/api/v1/admin/food-categories`, `/api/v1/admin/food-items`, `/api/v1/admin/food-variants` | POST, PUT `/{id}`, DELETE `/{id}` with `FOOD_CREATE`, `FOOD_UPDATE`, `FOOD_DELETE` respectively. |
| `/api/v1/user/addresses` | Owner-scoped CRUD. Supply `title`, `fullAddress` and optional coordinates. |
| `/api/v1/cart` | GET cart. POST `/items` with `foodItemId`, `foodVariantId`, `quantity`. PUT `/items/{id}` with `quantity` (1–10). DELETE `/items/{id}` or `/items`. |
| `/api/v1/orders` | POST `{"addressId":1}` to check out the entire cart. GET own list or `/{id}`. POST `/{id}/cancellations` while `PLACED`. |
| `/api/v1/staff/orders` | GET all orders for staff and admins. Staff PATCH `/{id}/status` with `{"status":"PREPARING"}`, then `READY`, then `COMPLETED`. |

List endpoints use `?page=0&size=20` (maximum 100), newest IDs first. Use the IDs returned by the API. Create a category, item and variant before ordering. A variant is required; its price is used for both cart and checkout. Order lines retain names and prices, and the order retains its address even after catalog or address changes.

## Auditing and errors

`BaseEntity` is a mapped superclass for `createdAt`, `updatedAt`, `createdBy`, `updatedBy`. Spring Data populates the fields on insert and update. This is row metadata, not a historical audit log. Actors are `user:<username>`, `anonymous` or `system`.

MVC and security errors use `application/problem+json` with HTTP `status`, `title`, `detail`, `instance` and a machine-readable `code`. Validation errors include `errors` with `field` and `message`; server errors include an `errorId` for log correlation. Missing or unowned resources return 404; constraint conflicts return 409.

## Verification

`bash gradlew build` runs the tests using an in-memory H2 database and packages the application. For PostgreSQL integration tests set `CORE_TEST_DB_URL`, `CORE_TEST_DB_USER`, `CORE_TEST_DB_PASSWORD` to an **empty disposable database** and run `bash gradlew test --rerun-tasks`. The tests write fixture data. With Debian/Ubuntu `pg_virtualenv`:

```bash
pg_virtualenv bash -c 'CORE_TEST_DB_URL="jdbc:postgresql://localhost:$PGPORT/postgres" CORE_TEST_DB_USER="$PGUSER" CORE_TEST_DB_PASSWORD="$PGPASSWORD" bash gradlew test --rerun-tasks'
```
