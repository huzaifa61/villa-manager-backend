package com.villamanager.service;

import com.villamanager.config.EmailProperties;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeBodyPart;
import jakarta.mail.internet.MimeMultipart;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;
import org.springframework.web.util.HtmlUtils;
import org.springframework.web.util.UriComponentsBuilder;
import tools.jackson.databind.ObjectMapper;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

@Slf4j
@Service
public class EmailService {
    private final EmailProperties properties;
    private final ObjectProvider<JavaMailSender> smtp;
    private final ObjectMapper json;
    private final String frontendUrl;
    private final String smtpHost;
    private final HttpClient http;
    private final URI resendEndpoint;
    private final URI sendGridEndpoint;

    @Autowired
    public EmailService(EmailProperties properties, ObjectProvider<JavaMailSender> smtp, ObjectMapper json,
                        @Value("${app.frontend-url}") String frontendUrl,
                        @Value("${spring.mail.host:}") String smtpHost) {
        this(properties, smtp, json, frontendUrl, smtpHost,
                HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build(),
                URI.create("https://api.resend.com/emails"), URI.create("https://api.sendgrid.com/v3/mail/send"));
    }

    // Endpoint injection is only used by local contract tests, never environment variables.
    EmailService(EmailProperties properties, ObjectProvider<JavaMailSender> smtp, ObjectMapper json,
                 String frontendUrl, String smtpHost, HttpClient http, URI resendEndpoint, URI sendGridEndpoint) {
        this.properties = properties; this.smtp = smtp; this.json = json;
        this.frontendUrl = frontendUrl; this.smtpHost = smtpHost; this.http = http;
        this.resendEndpoint = resendEndpoint; this.sendGridEndpoint = sendGridEndpoint;
    }

    public enum Status { ACCEPTED, NOT_CONFIGURED, FAILED, UNKNOWN }
    public record Delivery(String inviteUrl, boolean emailSent, Status status) {}

    public enum ConnectionStatus { VERIFIED, NOT_CONFIGURED, AUTHENTICATION_FAILED, CONNECTION_FAILED, UNSUPPORTED }
    public record ConnectionCheck(ConnectionStatus status, boolean connected) {}

    /** Authenticate using the server's secret without sending mail or changing any application records. */
    public ConnectionCheck checkSmtpConnection() {
        if (!selectedProvider().equals("smtp")) return new ConnectionCheck(ConnectionStatus.UNSUPPORTED, false);
        try {
            address(properties.getFrom());
            JavaMailSender sender = smtp.getIfAvailable();
            if (smtpHost.isBlank() || !(sender instanceof JavaMailSenderImpl implementation)
                    || implementation.getUsername() == null || implementation.getUsername().isBlank()
                    || implementation.getPassword() == null || implementation.getPassword().isBlank()) {
                return new ConnectionCheck(ConnectionStatus.NOT_CONFIGURED, false);
            }
            normalizeGoogleAppPassword(implementation);
            implementation.testConnection();
            return new ConnectionCheck(ConnectionStatus.VERIFIED, true);
        } catch (jakarta.mail.internet.AddressException ex) {
            return new ConnectionCheck(ConnectionStatus.NOT_CONFIGURED, false);
        } catch (jakarta.mail.AuthenticationFailedException ex) {
            return new ConnectionCheck(ConnectionStatus.AUTHENTICATION_FAILED, false);
        } catch (Exception ex) {
            // Do not return or log provider exception messages, credentials or mail content.
            log.warn("SMTP connection check failed ({})", ex.getClass().getSimpleName());
            return new ConnectionCheck(ConnectionStatus.CONNECTION_FAILED, false);
        }
    }

    private String selectedProvider() {
        String provider = properties.getProvider().trim().toLowerCase(Locale.ROOT);
        if (provider.equals("auto")) {
            return !properties.getResendApiKey().isBlank() ? "resend"
                    : !properties.getSendgridApiKey().isBlank() ? "sendgrid"
                    : !smtpHost.isBlank() ? "smtp" : "none";
        }
        return provider;
    }

    private void normalizeGoogleAppPassword(JavaMailSender sender) {
        if (smtpHost.equalsIgnoreCase("smtp.gmail.com") && sender instanceof JavaMailSenderImpl implementation) {
            String password = implementation.getPassword();
            if (password != null) {
                String compact = password.replaceAll("(?U)\\s+", "");
                if (compact.matches("[A-Za-z0-9]{16}") && !compact.equals(password)) {
                    implementation.setPassword(compact);
                }
            }
        }
    }

    public Delivery sendInviteEmail(String email, String token, String roleName, String inviterName) {
        String inviteUrl = UriComponentsBuilder.fromUriString(frontendUrl.replaceAll("/+$", ""))
                .path("/accept-invite").queryParam("token", token).build().encode().toUriString();
        String role = switch (roleName) {
            case "GENERAL_MANAGER" -> "General Manager";
            case "VILLA_MANAGER" -> "Property Manager";
            default -> "Viewer";
        };
        String inviter = inviterName == null || inviterName.isBlank() ? "Your administrator" : inviterName;
        String text = "Hello,\n\n" + inviter + " invited you to VillaSphere as " + role
                + ".\n\nAccept your invitation:\n" + inviteUrl
                + "\n\nThis invitation expires in 7 days. If you weren't expecting it, you can ignore this email."
                + "\n\nThe VillaSphere team";
        String html = """
                <!doctype html><html lang="en"><body style="margin:0;background:#f5f4f0;color:#233d36;font-family:Arial,sans-serif">
                <div style="max-width:560px;margin:32px auto;padding:32px;background:#fff;border-radius:16px">
                <p style="font-size:22px;font-weight:bold">VillaSphere</p><h1 style="font-size:26px">You're invited</h1>
                <p>%s invited you to VillaSphere as <strong>%s</strong>.</p>
                <p style="margin:32px 0"><a href="%s" style="background:#284f43;color:#fff;padding:14px 22px;border-radius:8px;text-decoration:none">Accept invitation</a></p>
                <p>This invitation expires in 7 days. You'll choose your own password when you accept.</p>
                <p>If the button doesn't work, open this link:<br><a href="%s">%s</a></p>
                <p style="color:#65756e;font-size:13px">If you weren't expecting this invitation, you can ignore this email.</p>
                </div></body></html>
                """.formatted(escape(inviter), escape(role), escape(inviteUrl), escape(inviteUrl), escape(inviteUrl));
        Status status = send(email, "You're invited to VillaSphere", text, html, token);
        return new Delivery(inviteUrl, status == Status.ACCEPTED, status);
    }

    private Status send(String to, String subject, String text, String html, String token) {
        String provider = selectedProvider();
        if (provider.equals("none")) return Status.NOT_CONFIGURED;
        try {
            InternetAddress from = address(properties.getFrom());
            address(to);
            if (!properties.getReplyTo().isBlank()) address(properties.getReplyTo());
            if (provider.equals("smtp")) {
                JavaMailSender sender = smtp.getIfAvailable();
                if (smtpHost.isBlank() || sender == null) return Status.NOT_CONFIGURED;
                normalizeGoogleAppPassword(sender);
                var message = sender.createMimeMessage();
                var helper = new MimeMessageHelper(message, false, StandardCharsets.UTF_8.name());
                helper.setFrom(from); helper.setTo(to); helper.setSubject(subject);
                if (!properties.getReplyTo().isBlank()) helper.setReplyTo(properties.getReplyTo());
                var alternative = new MimeMultipart("alternative");
                var plainPart = new MimeBodyPart();
                plainPart.setText(text, StandardCharsets.UTF_8.name());
                var htmlPart = new MimeBodyPart();
                htmlPart.setText(html, StandardCharsets.UTF_8.name(), "html");
                alternative.addBodyPart(plainPart); alternative.addBodyPart(htmlPart);
                message.setContent(alternative);
                sender.send(message);
                return Status.ACCEPTED;
            }
            Map<String, Object> body = new LinkedHashMap<>();
            String key;
            URI endpoint;
            if (provider.equals("resend")) {
                key = properties.getResendApiKey(); endpoint = resendEndpoint;
                body.put("from", properties.getFrom()); body.put("to", List.of(to));
                body.put("subject", subject); body.put("text", text); body.put("html", html);
                if (!properties.getReplyTo().isBlank()) body.put("reply_to", properties.getReplyTo());
            } else if (provider.equals("sendgrid")) {
                key = properties.getSendgridApiKey(); endpoint = sendGridEndpoint;
                body.put("from", sendGridAddress(from));
                body.put("personalizations", List.of(Map.of("to", List.of(Map.of("email", to)))));
                body.put("subject", subject);
                body.put("content", List.of(Map.of("type", "text/plain", "value", text), Map.of("type", "text/html", "value", html)));
                body.put("tracking_settings", Map.of("click_tracking", Map.of("enable", false, "enable_text", false),
                        "open_tracking", Map.of("enable", false)));
                if (!properties.getReplyTo().isBlank()) body.put("reply_to", sendGridAddress(address(properties.getReplyTo())));
            } else {
                log.warn("Email provider is not supported; invitation link remains available");
                return Status.NOT_CONFIGURED;
            }
            if (key.isBlank()) return Status.NOT_CONFIGURED;
            var request = HttpRequest.newBuilder(endpoint).timeout(Duration.ofSeconds(15))
                    .header("Authorization", "Bearer " + key).header("Content-Type", "application/json")
                    .header("User-Agent", "VillaSphere/1.0");
            if (provider.equals("resend")) request.header("Idempotency-Key", "villa-invite-"
                    + UUID.nameUUIDFromBytes(token.getBytes(StandardCharsets.UTF_8)));
            var response = http.send(request.POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body))).build(),
                    HttpResponse.BodyHandlers.discarding());
            if (response.statusCode() >= 200 && response.statusCode() < 300) return Status.ACCEPTED;
            log.warn("Invitation email rejected by {} (HTTP {})", provider, response.statusCode());
            return Status.FAILED;
        } catch (jakarta.mail.internet.AddressException ex) {
            log.warn("Invitation email configuration contains an invalid or missing address");
            return Status.NOT_CONFIGURED;
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            return Status.UNKNOWN;
        } catch (Exception ex) {
            // Provider responses/exceptions may contain credentials or invitation links. Never log them.
            log.warn("Invitation email could not be confirmed through {} ({})", provider, ex.getClass().getSimpleName());
            return Status.UNKNOWN;
        }
    }

    private static InternetAddress address(String value) throws jakarta.mail.internet.AddressException {
        if (value == null || value.isBlank() || value.contains("\r") || value.contains("\n"))
            throw new jakarta.mail.internet.AddressException("Invalid address");
        InternetAddress address = new InternetAddress(value, true);
        address.validate();
        return address;
    }

    private static Map<String, String> sendGridAddress(InternetAddress address) {
        return address.getPersonal() == null ? Map.of("email", address.getAddress())
                : Map.of("email", address.getAddress(), "name", address.getPersonal());
    }

    private static String escape(String value) { return HtmlUtils.htmlEscape(value, StandardCharsets.UTF_8.name()); }
}
