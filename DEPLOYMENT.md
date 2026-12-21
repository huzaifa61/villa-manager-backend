# Deploy VillaSphere and its API on Vercel

Use two projects from the two independent repositories. The connected production release is now live; see [production status](PRODUCTION.md) for the verified deployment. These instructions describe configuration and future releases.

## 1. PostgreSQL and secrets

Provision PostgreSQL near the backend region. Use a staging copy for the first migration. Back up an existing database with `pg_dump` before deployment and verify that restore works. The old repository contained committed database credentials and a default JWT key: rotate both. Removing them from source does not remove Git history.

The backend expects a JDBC URL, for example `jdbc:postgresql://HOST:5432/DATABASE?sslmode=require`, database username/password, and a new signing secret of at least 64 random bytes. `openssl rand -base64 64` generates a suitable secret. Keep those values exclusively in backend environment settings.

## 2. Backend project

Import `huzaifa61/villa-manager-backend` into a separate Vercel project using the integration branch. The root `vercel.json` chooses the **Container** framework; Vercel builds the root Dockerfile. Vercel's [Container Runtime](https://vercel.com/docs/functions/runtimes/container) is currently beta and supports Java HTTP servers.

Set backend environment variables for the intended environment:

| Variable | Value |
| --- | --- |
| `PORT` | `8080` (also set in Vercel project settings so routing uses this port) |
| `SPRING_PROFILES_ACTIVE` | `prod` |
| `DB_URL` | JDBC PostgreSQL URL, with provider-required TLS settings |
| `DB_USER`, `DB_PASSWORD` | Database credentials |
| `JWT_SECRET` | Newly generated signing secret |
| `FRONTEND_URL` | Exact frontend URL used in invitation links |
| `CORS_ALLOWED_ORIGINS` | Comma-separated exact allowed frontend origins, no trailing slashes |
| `DB_POOL_SIZE` | Optional; defaults to 5 per container |

For an empty user database only, additionally set `BOOTSTRAP_ADMIN_EMAIL` and `BOOTSTRAP_ADMIN_PASSWORD` (12+ characters) for the first successful start. Remove both after the account is created. Existing users, password hashes and roles are retained; no new known-password accounts are seeded.

The API domain must be accessible to the intended frontend; Vercel deployment protection must not block API requests before application authentication. Do not embed protection bypass tokens in frontend variables. Check `GET https://API-DOMAIN/api/health`, then sign in at `/api/v1/auth/login` with a real test account.

Flyway baselines an existing schema at version 0 and runs versioned migrations. It creates the legacy schema if empty and adds guests, reservations, documents, booking payment links and property/maintenance settings. Hibernate validates the resulting schema and does not update it automatically. Test any previously customized schema on a staging copy first. No deployment command in this workspace has connected to the original database.

## 3. Frontend project

Import `huzaifa61/VillaSphere` as Vite, using the integration branch for a preview first. The included config builds with `npm run build`, serves `dist`, and rewrites internal routes to the SPA.

Set `VITE_API_URL=https://API-DOMAIN/api/v1` and `VITE_DEMO_MODE=false`. These are build-time settings, so redeploy after changing them. Ensure the frontend preview origin is explicitly included in the backend CORS allowlist. A backend production API and frontend preview can be used together only with the intended database/test-account isolation.

Verify sign-in, refresh on `/bookings`, a second independent session reading a saved guest, reservation overlap rejection, payments, documents, exports and logout. Promote the reviewed frontend/backend revisions together after validating against staging. Do not mix the new frontend with an older backend missing the hospitality endpoints.

## 4. Invitations and operation

Configure Google Workspace/SMTP, Resend or SendGrid using [EMAIL.md](EMAIL.md). Keep provider credentials only in backend environment settings and redeploy after changing them. Pending or expired invitations can be resent from the member list, with a one-minute cooldown. Without complete sender credentials, the invitation result includes a link for the inviting administrator to share manually; the UI reports this accurately. Tokens are not logged or included in general user-list responses.

Container instances scale down when idle. Recurring expenses therefore run through the existing authenticated `expense-templates/run-due` operation; no always-on in-process scheduler is assumed. The PostgreSQL service supplies durable storage and backups. The container filesystem is used only for temporary exports.

## Rollback

Retain matching frontend/backend deployment revisions. The added database tables/columns preserve existing records; leave the migrated schema in place for an application rollback. Do not drop tables as an automatic rollback. Restore a tested database backup only as a planned recovery operation, accounting for writes since the backup.

## Verification

Local source builds, API/PostgreSQL tests and browser tests are recorded in the frontend `docs/VERIFICATION.md`. Vercel cloud builds, the production Java container, six production browser checks and live API/export checks have now passed. Record equivalent checks when publishing future releases; see [production status](PRODUCTION.md).
