# Villa Manager API for VillaSphere

**Production is live:** [Production deployment and live verification](PRODUCTION.md).

Spring Boot 4.2, Java 17 and PostgreSQL API for [VillaSphere](https://github.com/huzaifa61/VillaSphere). The integration adds real accounts and shared persistence to the former browser-only frontend.

## Run locally

Use Java 17+ and Maven 3.9+. Create a local PostgreSQL database, copy `.env.example` and set its variables in your shell (Spring Boot does not automatically load a `.env` file):

```sh
set -a
. ./.env
set +a
mvn spring-boot:run
```

Set `DB_URL` (JDBC format), `DB_USER`, `DB_PASSWORD` and a newly generated `JWT_SECRET` of at least 64 random bytes. The API base URL is `http://localhost:8080/api/v1`; health is `/api/health`. Local defaults never connect to a remote database.

For an empty user database, set `BOOTSTRAP_ADMIN_EMAIL` and `BOOTSTRAP_ADMIN_PASSWORD` (12+ characters) once, then remove them. Known default accounts are no longer created. Existing users and password hashes remain valid, but rotating the old signing secret invalidates their old sessions.

## Schema and access

Flyway creates or baselines the original schema and adds property-scoped guests, bookings, documents, linked booking payments and operation settings. Hibernate uses schema validation rather than implicit updates. Reservation writes lock the unit before checking overlap. Financial writes validate scoped units and exact allocations before committing. CORS allows only configured origins; unauthenticated self-registration is closed.

Existing `/v1/villas`, apartment, payment, expense, recurring-template, service-request, vendor, user, notification and export routes remain available. New routes include:

- `GET /v1/auth/me`, `PUT /v1/users/me`.
- `GET/POST /v1/villas/{villaId}/guests`, `PUT/DELETE .../guests/{id}`.
- `GET/POST /v1/villas/{villaId}/bookings`, `PUT/DELETE .../bookings/{id}`.
- `GET/POST /v1/villas/{villaId}/documents`, `PUT/DELETE .../documents/{id}`.

These paths are under the `/api` servlet context and return the existing `ApiResponse` envelope. Guest, booking and document writes require a general manager or the property's manager. Reads require property access. Booking/payment/guest/unit relationships are validated on the server.

Invitations use `/v1/users/invite` and `/v1/auth/accept-invite`. Pending invitations can be resent through `/v1/users/{id}/resend-invite`, with a one-minute cooldown and property/role checks. Configure Resend, SendGrid or SMTP using [EMAIL.md](EMAIL.md) for branded HTML and plain-text delivery. Otherwise the invite response provides an administrator-only shareable link and accurately reports that no email was confirmed. General user lists never include invitation tokens.

## Test

```sh
mvn clean verify
```

Integration tests start a disposable embedded PostgreSQL database, exercise real authentication and controllers, and test migrations, allocations, concurrency and property isolation. They do not use your database settings. Embedded PostgreSQL needs a supported OS binary; on this Apple Silicon machine its x64 fallback runs through Rosetta.

To run the companion frontend's browser tests against an isolated API:

```sh
mvn test-compile exec:java -Dexec.mainClass=com.villamanager.LocalIntegrationServer -Dexec.classpathScope=test
```

The test-only helper binds the HTTP server to localhost and starts disposable PostgreSQL. See the frontend README for browser commands. It is never packaged in the application.

## Deploy

See [deployment details](DEPLOYMENT.md). The root Dockerfile and `vercel.json` prepare a Vercel Container project. PostgreSQL remains an external managed database. Set `PORT=8080` in Vercel so container routing matches Spring Boot.

The original repository included committed database credentials, a shared default JWT key and compiled artifacts. Source configuration now uses environment variables and build outputs are untracked. The previously exposed values remain in Git history; the new deployment uses independent database credentials and a new signing key. The new production deployment uses a fresh Neon database; the original hosted database was not modified.
