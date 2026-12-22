# Invitation email delivery

VillaSphere sends branded HTML and plain-text member invitations. The acceptance link opens the production frontend, expires after seven days, and lets the recipient choose their own password. Passwords are never sent by email.

The member list provides **Resend invitation** for pending or expired invitations. Resending creates a fresh seven-day link and invalidates the previous link. There is a database-enforced, one-minute cooldown between attempts per invitation. A general manager can resend any invitation; a property manager can resend only viewer invitations for their own property. Active accounts cannot be reinvited.

## Configure production

Set secrets in the **villasphere-api** project's Vercel environment settings for **Production**, then redeploy the backend. Do not add email credentials to the frontend or use `VITE_` names for secrets. `FRONTEND_URL` must remain `https://villasphere.vercel.app`.

Choose one provider:

| Provider | Required variables |
| --- | --- |
| Resend | `MAIL_PROVIDER=resend`, `RESEND_API_KEY`, `MAIL_FROM` |
| SendGrid | `MAIL_PROVIDER=sendgrid`, `SENDGRID_API_KEY`, `MAIL_FROM` |
| SMTP / Google Workspace | `MAIL_PROVIDER=smtp`, `MAIL_HOST`, `MAIL_PORT`, `MAIL_USERNAME`, `MAIL_PASSWORD`, `MAIL_FROM` |

`MAIL_FROM` accepts an address or a display name, for example `VillaSphere <invites@your-domain.com>`. Use a sender authorized by your provider. `MAIL_REPLY_TO` is optional. `MAIL_PROVIDER=none` explicitly disables delivery. The default `auto` chooses Resend if its key exists, otherwise SendGrid if its key exists, otherwise configured SMTP. It does not fail over after attempting a send, to avoid duplicate messages after ambiguous network errors.

For SMTP port 587, keep the default `MAIL_STARTTLS_ENABLE=true`, `MAIL_STARTTLS_REQUIRED=true`, and `MAIL_SSL_ENABLE=false`. For implicit TLS on port 465, use `MAIL_SSL_ENABLE=true`, `MAIL_STARTTLS_ENABLE=false`, and `MAIL_STARTTLS_REQUIRED=false`. Google Workspace generally uses `smtp.gmail.com:587` with an app password where allowed by account policy; do not use your regular Google password.

Provider setup references: [Resend domain verification](https://resend.com/docs/dashboard/domains/introduction), [SendGrid sender verification](https://www.twilio.com/docs/sendgrid/ui/sending-email/sender-verification), [Google app passwords](https://support.google.com/accounts/answer/185833). Resend's default test sender is restricted; configure an authorized sending domain for invitations to other people.

## API and honest delivery feedback

`POST /api/v1/users/invite` creates an invitation. `POST /api/v1/users/{id}/resend-invite` renews it. The authenticated response contains the administrator-only `inviteUrl`, `invitationEmailSent`, and `invitationEmailStatus`:

| Status | Meaning |
| --- | --- |
| `ACCEPTED` | Provider or SMTP server accepted the message; `invitationEmailSent=true`. Inbox receipt is not guaranteed. |
| `NOT_CONFIGURED` | Delivery is disabled or configuration is incomplete. |
| `FAILED` | The HTTP provider rejected the request. |
| `UNKNOWN` | Delivery could not be confirmed, such as after a timeout. The provider may still have accepted it. |

The member screen reports acceptance or provides a shareable link if delivery cannot be confirmed. General user lists never expose invitation tokens or URLs. Provider credentials, recipient addresses, response bodies and invitation links are not logged by the email service. Sender configuration is backend-only. Email requests finish before the API returns; network timeouts are bounded. No background task is required for delivery.

## Verification

The backend tests use an isolated local HTTP server to inspect Resend and SendGrid requests, including both message alternatives, escaped HTML, reply-to, failed responses, missing configuration and connection errors. SMTP tests inspect a UTF-8 MIME message without sending mail. Database/API tests cover validation, renewal of expired links, invalidation of old links, cooldowns and property/role restrictions. Production needs a real provider credential and verified sender before an inbox delivery check is possible.

This implementation covers member invitations and resends. Password recovery, booking notifications and bulk/marketing email are separate features.

## Verify SMTP without sending email

A general manager can call `POST /api/v1/users/email/test-connection` with their normal application bearer token. The backend uses its stored SMTP secret to authenticate, closes the connection without sending a message, and returns only `status` and `connected`. This endpoint never returns credentials or provider exception details and does not alter invitations or business records. Other roles receive 403 and anonymous requests receive 401.

A `VERIFIED` result confirms that the deployed backend reached the SMTP server and authenticated successfully; it does not claim inbox delivery. `AUTHENTICATION_FAILED` indicates rejected credentials, `NOT_CONFIGURED` indicates missing SMTP configuration, and `CONNECTION_FAILED` indicates a connection/TLS failure. Copied whitespace and line breaks in 16-character Google app passwords are normalized in memory for SMTP authentication.
