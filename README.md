# Resource Booking System

A RESTful backend for booking shared resources (rooms, vehicles, equipment) built with Java 17, Spring Boot, Spring Security, JWT, and PostgreSQL.

Users can browse resources and manage their own reservations. Administrators have full CRUD control over resources and reservations.

## Project Overview

- **Resource** — a bookable item (room, vehicle, equipment, etc.) with a name, type, description, price, and availability flag.
- **Reservation** — a booking of a resource by a user for a time window, with a status (`PENDING`, `CONFIRMED`, `CANCELLED`) and a price snapshot.
- **Users** have one of two roles: `ADMIN` (full CRUD on resources and reservations) or `USER` (read-only on resources, full control over only their own reservations).
- Authentication is **stateless JWT** — no server-side sessions.

## Technologies

- Java 17
- Spring Boot 3.3
- Spring Security 6 (modern `SecurityFilterChain`, no `WebSecurityConfigurerAdapter`)
- JJWT (`io.jsonwebtoken`) for JWT generation/validation
- Spring Data JPA + Hibernate
- PostgreSQL (MySQL driver also included as an alternative)
- springdoc-openapi (Swagger UI)
- Maven
- JUnit 5, Mockito, Spring Boot Test, MockMvc, H2 (for tests)
- Lombok (reduces boilerplate on entities/DTOs — constructor injection is used everywhere else)

## Prerequisites

- JDK 17+
- Maven 3.8+
- PostgreSQL 13+ (or Docker)

## Database Setup

Create the database (PostgreSQL):

```sql
CREATE DATABASE resource_booking;
```

The application creates/updates tables automatically on startup via `spring.jpa.hibernate.ddl-auto=update` (see Environment Variables below to change this).

If you prefer MySQL, swap the JDBC URL/driver accordingly — the `mysql-connector-j` dependency is already on the classpath.

## Environment Variables

Copy `.env.example` to `.env` (or export these directly in your shell / IDE run configuration) and fill in real values:

| Variable         | Description                                   | Example                                              |
|------------------|------------------------------------------------|-------------------------------------------------------|
| `DB_URL`         | JDBC URL                                       | `jdbc:postgresql://localhost:5432/resource_booking`  |
| `DB_USERNAME`    | Database username                              | `postgres`                                            |
| `DB_PASSWORD`    | Database password                              | `postgres`                                            |
| `DDL_AUTO`       | Hibernate schema strategy                      | `update`                                              |
| `JWT_SECRET`     | Secret key used to sign JWTs (>= 32 bytes)     | generate with `openssl rand -base64 48`               |
| `JWT_EXPIRATION` | Token lifetime in ms                           | `86400000` (24h)                                      |
| `SERVER_PORT`    | HTTP port                                      | `8080`                                                 |

**Never commit real secrets.** `.env` is git-ignored; `.env.example` documents the required variables without real values.

### Setting environment variables

**Linux/macOS:**
```bash
export DB_URL=jdbc:postgresql://localhost:5432/resource_booking
export DB_USERNAME=postgres
export DB_PASSWORD=postgres
export JWT_SECRET=$(openssl rand -base64 48)
```

**Windows (PowerShell):**
```powershell
$env:DB_URL="jdbc:postgresql://localhost:5432/resource_booking"
$env:DB_USERNAME="postgres"
$env:DB_PASSWORD="postgres"
$env:JWT_SECRET="a-long-random-secret-value"
```

**Eclipse:** Run → Run Configurations → your app → **Environment** tab → add each variable.

If a variable isn't set, sensible local-dev defaults in `application.yml` are used (see that file), but you should always set a real `JWT_SECRET` yourself.

## Running the Application

```bash
mvn clean install
mvn spring-boot:run
```

The API will be available at `http://localhost:8080`.

To run in Eclipse: `File → Import → Existing Maven Projects`, point at this folder, wait for dependencies to resolve, then right-click `BookingApplication.java → Run As → Java Application`.

## Seed Users

On first startup, two test accounts are created automatically (idempotently — they won't be duplicated on restart):

| Role  | Email               | Password    |
|-------|---------------------|-------------|
| ADMIN | admin@example.com   | Admin@123   |
| USER  | user@example.com    | User@123    |

These are **test credentials only** — change or remove the seeding logic (`config/DataSeeder.java`) before using this in a real production environment.

## API Documentation

Swagger UI: `http://localhost:8080/swagger-ui.html`
OpenAPI JSON: `http://localhost:8080/v3/api-docs`

Click **Authorize** in Swagger UI and enter `Bearer <your-jwt>` to test protected endpoints directly from the browser.

## Authentication Flow

```
POST /auth/login  { "email": ..., "password": ... }
        │
        ▼
   200 OK { "token": "<jwt>", "tokenType": "Bearer" }
        │
        ▼
Include on every subsequent request:
Authorization: Bearer <jwt>
        │
        ▼
JwtAuthenticationFilter validates the token and populates
the SecurityContext for that request only (fully stateless —
no session/cookie is ever created).
```

The authenticated user's identity (id, email, role) is always resolved from the JWT/SecurityContext server-side. It is never trusted from a request body — for example, `POST /api/reservations` has no `userId` field; the reservation owner is always the caller.

## API Endpoints

| Method | Endpoint                       | Access        | Description                                  |
|--------|---------------------------------|---------------|-----------------------------------------------|
| POST   | `/auth/login`                   | Public        | Login, returns JWT                            |
| GET    | `/api/resources`                | USER, ADMIN   | List all resources                            |
| GET    | `/api/resources/{id}`           | USER, ADMIN   | Get one resource                              |
| POST   | `/api/resources`                | ADMIN         | Create a resource                             |
| PUT    | `/api/resources/{id}`           | ADMIN         | Update a resource                             |
| DELETE | `/api/resources/{id}`           | ADMIN         | Delete a resource                             |
| POST   | `/api/reservations`             | USER, ADMIN   | Create a reservation (owner = caller)         |
| GET    | `/api/reservations`             | USER, ADMIN   | List reservations (own for USER, all for ADMIN); supports filter/sort/page |
| GET    | `/api/reservations/{id}`        | USER, ADMIN   | Get one reservation (own only for USER)       |
| PUT    | `/api/reservations/{id}`        | ADMIN         | Fully update a reservation                    |
| PATCH  | `/api/reservations/{id}/status` | USER, ADMIN   | USER may cancel their own; ADMIN sets any status |
| DELETE | `/api/reservations/{id}`        | ADMIN         | Delete a reservation                          |

### Filtering, pagination, sorting on `GET /api/reservations`

```
GET /api/reservations?status=CONFIRMED
GET /api/reservations?minPrice=100&maxPrice=500
GET /api/reservations?page=0&size=10
GET /api/reservations?sort=price,desc
GET /api/reservations?status=CONFIRMED&minPrice=100&maxPrice=500&page=0&size=10&sort=createdAt,desc
```

- `page` defaults to `0`, `size` defaults to `10`; `size` must be between 1 and 100, `page` must be >= 0, otherwise `400 Bad Request`.
- `sort` accepts `field,direction`. Allowed fields: `id`, `price`, `startTime`, `endTime`, `createdAt`, `status`. Any other field returns `400 Bad Request` (prevents arbitrary property/SQL injection via sort).
- Filters are applied via Spring Data JPA Specifications (pushed down to the database, not filtered in memory), and for USER requests are always additionally scoped to `userId = <caller>` regardless of what's in the query string.

## Example Requests

**Login:**
```bash
curl -X POST http://localhost:8080/auth/login \
  -H "Content-Type: application/json" \
  -d '{"email":"user@example.com","password":"User@123"}'
```

**Create a resource (ADMIN):**
```bash
curl -X POST http://localhost:8080/api/resources \
  -H "Authorization: Bearer <admin-jwt>" \
  -H "Content-Type: application/json" \
  -d '{"name":"Conference Room A","type":"ROOM","description":"Projector, seats 10","price":50.00,"available":true}'
```

**Create a reservation (USER):**
```bash
curl -X POST http://localhost:8080/api/reservations \
  -H "Authorization: Bearer <user-jwt>" \
  -H "Content-Type: application/json" \
  -d '{"resourceId":1,"startTime":"2026-09-15T10:00:00","endTime":"2026-09-15T12:00:00"}'
```

**List my reservations, filtered and paginated:**
```bash
curl "http://localhost:8080/api/reservations?status=PENDING&minPrice=10&page=0&size=5&sort=startTime,asc" \
  -H "Authorization: Bearer <user-jwt>"
```

## Key Design Decisions

- **Reservation price is server-determined.** At booking time the price is copied from the `Resource.price` at that moment and stored on the `Reservation` (not trusted from the client). This snapshots the historical cost of a booking even if the resource's price later changes, and prevents a client from under-paying by supplying an arbitrary price.
- **Ownership enforcement happens in the service layer**, using the authenticated principal from `SecurityContext`/`Authentication`, not from any client-supplied id — so URL/body manipulation cannot be used to read or modify another user's reservation (IDOR prevention). This is combined with `@PreAuthorize` role checks at the controller layer for defense in depth.
- **Overlap/conflict checking**: two active (non-`CANCELLED`) reservations for the same resource cannot have overlapping time windows. `CANCELLED` reservations are ignored in the conflict check, since a cancelled booking frees the resource for that window.
- **DTOs only** cross the controller boundary; JPA entities are never serialized directly, avoiding infinite bidirectional-relationship serialization and accidentally leaking the password hash.
- **Passwords** are hashed with BCrypt (`BCryptPasswordEncoder`) and are never included in any response DTO.

## Testing

```bash
mvn clean test
```

Tests use an in-memory H2 database (`application-test.yml`, PostgreSQL compatibility mode) so they run without a real database. Coverage includes:

- Authentication: successful login, wrong password, unknown user, invalid email format
- Authorization: ADMIN can create/delete resources, USER cannot (403)
- Reservation ownership: USER sees only their own reservations; USER gets 403 fetching another user's reservation by id; ADMIN sees all
- Validation: `startTime` not before `endTime` is rejected
- Reservation conflicts: overlapping bookings on the same resource are rejected (409)
- Filtering: status/min/max price query params
- Pagination: invalid `size` is rejected
- Sorting: invalid/disallowed sort field is rejected

## Project Structure

```
src/main/java/com/exelynt/booking
├── config            # OpenAPI config, DataSeeder (seed users)
├── controller        # AuthController, ResourceController, ReservationController
├── dto
│   ├── auth           # LoginRequest, LoginResponse
│   ├── resource        # Resource request/response DTOs
│   ├── reservation     # Reservation request/response DTOs
│   ├── user             # UserResponse
│   └── common            # ErrorResponse, PageResponse<T>
├── entity             # User, Resource, Reservation, Role, ReservationStatus
├── exception          # Custom exceptions + GlobalExceptionHandler
├── repository         # Spring Data JPA repositories
├── security           # JwtService, JwtAuthenticationFilter, SecurityConfig, UserDetails
├── service            # AuthService, ResourceService, ReservationService
├── specification      # ReservationSpecification (dynamic filtering)
└── BookingApplication.java
```

## Error Response Format

All errors return a consistent JSON shape (no stack traces leaked):

```json
{
  "timestamp": "2026-08-29T10:00:00",
  "status": 404,
  "error": "NOT_FOUND",
  "message": "Resource not found with id: 99",
  "path": "/api/resources/99"
}
```

Validation errors additionally include a `fieldErrors` map of `field -> message`.
