# Production deployment — 21 December 2026

Both applications are deployed and responding publicly.

| Component | Address | Platform |
| --- | --- | --- |
| VillaSphere | https://villasphere.vercel.app | Vercel Vite project, Node 24 |
| REST API | https://villasphere-api.vercel.app/api/v1 | Vercel Container Runtime, Java 17 / Spring Boot 4.2.1 |
| API readiness | https://villasphere-api.vercel.app/api/health | Returns HTTP 200 with `status: UP` |
| Database | `villasphere-db` | Neon Free plan, `iad1`, new empty database |

Vercel team: `huzaifas-projects-a981baf1`. Projects: `villasphere` and `villasphere-api`.

## Verified on production

All six connected Playwright browser tests passed against the production frontend and API. Coverage includes real sign-in, protected deep links, refresh, logout, guest creation and visibility from an independent browser session, reservation creation, linked payment recording, document persistence, invitation acceptance, viewer restrictions, all 18 application routes and mobile viewport overflow.

Additional API checks confirmed readiness, rejection of anonymous protected requests, rejection of invalid credentials, the general-manager account, an exact CORS allowlist, and rejection of an untrusted origin. Financial splits preserved the full 10.01 total across two units. Expense and maintenance writes succeeded. CSV, PDF and Excel exports returned valid payloads from the deployed Java container; PDF and XLSX signatures were checked.

Every temporary property, unit, guest, reservation, transaction, document, maintenance request, test viewer and generated notification was removed. Final counts: **0 properties, 1 administrator, 0 notifications**. The app starts with property setup rather than fictional records. No existing Villa Manager data was imported or contacted.

## Configuration and credentials

Database credentials are managed through the Neon integration and encrypted backend variables. The backend uses a direct JDBC connection with required TLS; the frontend receives only its public API URL and `VITE_DEMO_MODE=false`. A new JWT signing secret was generated. The one-time bootstrap variables were removed after the administrator was created, and the backend was redeployed without them.

Initial administrator credentials were delivered separately in a private local file outside both repositories. No application passwords, tokens or connection strings are included in this report or committed source.

Branded HTML/plain-text invitation emails and invitation resends are implemented, with property/role checks and a one-minute cooldown. Google SMTP is configured, and production authentication was verified on 22 December 2026 using the replacement app password. The verification authenticated without sending a message, so inbox delivery remains untested. See the backend EMAIL.md for setup. Payment entries record money already received; no payment processor is connected. Document records are links and metadata rather than uploads.

## Release source and future deployments

These production releases were uploaded through the Vercel CLI from the local integration workspace. The tested source is preserved on `codex/villasphere-backend-integration` in both repositories for review. GitHub `main` has not been merged or replaced. The frontend's existing Git integration still targets `main`; review and merge the migration before relying on Git-triggered production releases. The backend is currently deployed through the CLI.

For manual releases, use the checked-out migration source and the linked Vercel project. Changes to environment variables require redeployment. Keep database secrets exclusively in the backend project and add any additional frontend origins explicitly to its CORS allowlist.

## Operational limits

The backend uses Vercel's beta Container Runtime and an external Neon database. Both can scale down when idle. Recurring expenses use the authenticated run-due operation; an always-on process is not assumed. Frontend native-tooling dependencies retain 11 moderate npm advisories, with no high or critical advisories in the recorded audit. Provider quotas, backup retention and future framework maintenance remain normal operating responsibilities.

## Email and UI export update

The backend now supports branded HTML/plain-text invitation delivery with invitation renewal, a one-minute database-enforced cooldown and role/property restrictions. Google SMTP is configured, and production authentication with the replacement app password is verified. [EMAIL.md](EMAIL.md) lists the required backend-only variables.

Read-only UI export verification found that missing optional unit owner/contact fields could cause a server error. Export rows now tolerate those null fields while preserving financial calculations. The regression test verifies CSV, PDF and Excel output for a minimally populated unit. All 26 backend tests and the executable package passed. No production records were created, modified or deleted for the UI tests.

## SMTP activation check

The sender and SMTP username are configured in the backend Production environment. The replacement Google App Password remains a Vercel sensitive secret and is never read back through the API. After redeployment on 22 December 2026, the authenticated, general-manager-only SMTP diagnostic returned `VERIFIED` with `connected: true`. API readiness returned HTTP 200 with `status: UP`, and anonymous diagnostic requests were rejected with HTTP 401. These checks sent no messages and changed no invitation or business records. Inbox delivery must be confirmed when an administrator sends a real invitation. All 31 backend tests and the executable package pass, including diagnostic authorization, credential rejection and copied-password formatting cases.
