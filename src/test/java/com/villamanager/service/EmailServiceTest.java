package com.villamanager.service;

import com.sun.net.httpserver.HttpServer;
import com.villamanager.config.EmailProperties;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mail.javamail.JavaMailSender;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.util.Properties;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class EmailServiceTest {
    private final ObjectMapper json = new ObjectMapper();
    private final EmailProperties settings = new EmailProperties();
    @SuppressWarnings("unchecked")
    private final ObjectProvider<JavaMailSender> smtp = mock(ObjectProvider.class);
    private HttpServer server;
    private URI endpoint;
    private JsonNode payload;
    private String authorization, idempotency;
    private final AtomicInteger calls = new AtomicInteger();
    private int status = 202;

    @BeforeEach void start() throws Exception {
        settings.setFrom("VillaSphere <invites@example.test>");
        settings.setReplyTo("help@example.test");
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/send", exchange -> {
            calls.incrementAndGet();
            authorization = exchange.getRequestHeaders().getFirst("Authorization");
            idempotency = exchange.getRequestHeaders().getFirst("Idempotency-Key");
            payload = json.readTree(exchange.getRequestBody().readAllBytes());
            exchange.sendResponseHeaders(status, -1); exchange.close();
        });
        server.start();
        endpoint = URI.create("http://127.0.0.1:" + server.getAddress().getPort() + "/send");
    }
    @AfterEach void stop() { server.stop(0); }
    private EmailService service(String host) {
        return new EmailService(settings, smtp, json, "https://villasphere.example/", host,
                HttpClient.newHttpClient(), endpoint, endpoint);
    }
    private EmailService.Delivery send() {
        return service("").sendInviteEmail("member@example.test", "test-token", "VILLA_MANAGER", "<script>Admin & Co</script>");
    }

    @Test void resendPostsMultipartAlternativesAndEscapesUserContent() {
        settings.setResendApiKey("test-resend-key");
        var result = send();
        assertEquals(EmailService.Status.ACCEPTED, result.status()); assertTrue(result.emailSent());
        assertEquals("https://villasphere.example/accept-invite?token=test-token", result.inviteUrl());
        assertEquals("Bearer test-resend-key", authorization);
        assertTrue(idempotency.startsWith("villa-invite-")); assertFalse(idempotency.contains("test-token"));
        assertEquals("member@example.test", payload.path("to").get(0).asText());
        assertEquals("help@example.test", payload.path("reply_to").asText());
        assertTrue(payload.path("text").asText().contains("Property Manager"));
        assertTrue(payload.path("html").asText().contains("&lt;script&gt;Admin &amp; Co&lt;/script&gt;"));
        assertFalse(payload.path("html").asText().contains("<script>"));
        assertTrue(payload.path("text").asText().contains(result.inviteUrl()));
    }
    @Test void sendgridUsesCorrectEnvelopeAndDisablesLinkTracking() {
        settings.setProvider("sendgrid"); settings.setSendgridApiKey("test-sendgrid-key");
        assertTrue(send().emailSent());
        assertEquals("Bearer test-sendgrid-key", authorization);
        assertEquals("invites@example.test", payload.path("from").path("email").asText());
        assertEquals("VillaSphere", payload.path("from").path("name").asText());
        assertEquals("member@example.test", payload.path("personalizations").get(0).path("to").get(0).path("email").asText());
        assertEquals(2, payload.path("content").size());
        assertFalse(payload.path("tracking_settings").path("click_tracking").path("enable").asBoolean());
    }
    @Test void providerRejectionDoesNotClaimSuccessOrFailOverToSmtp() {
        settings.setResendApiKey("test-key"); status = 403;
        var result = send();
        assertFalse(result.emailSent()); assertEquals(EmailService.Status.FAILED, result.status());
        assertNotNull(result.inviteUrl()); assertEquals(1, calls.get()); verifyNoInteractions(smtp);
    }
    @Test void missingOrDisabledConfigurationNeverContactsAProvider() {
        assertEquals(EmailService.Status.NOT_CONFIGURED, send().status());
        settings.setProvider("resend");
        assertEquals(EmailService.Status.NOT_CONFIGURED, send().status());
        settings.setResendApiKey("test-key"); settings.setFrom("");
        assertEquals(EmailService.Status.NOT_CONFIGURED, send().status());
        settings.setProvider("none");
        assertEquals(EmailService.Status.NOT_CONFIGURED, send().status());
        assertEquals(0, calls.get());
    }
    @Test void smtpSendsUtf8PlainTextAndHtmlUsingConfiguredFrom() throws Exception {
        settings.setProvider("smtp");
        var sender = mock(JavaMailSender.class);
        var message = new MimeMessage(Session.getInstance(new Properties()));
        when(smtp.getIfAvailable()).thenReturn(sender); when(sender.createMimeMessage()).thenReturn(message);
        var result = service("smtp.example.test").sendInviteEmail("member@example.test", "abc", "VIEWER", "مدير العقار");
        assertTrue(result.emailSent()); verify(sender).send(message);
        message.saveChanges();
        assertTrue(message.isMimeType("multipart/alternative"));
        var content = (jakarta.mail.Multipart) message.getContent();
        assertTrue(content.getBodyPart(0).getContent().toString().contains("مدير العقار"));
        assertTrue(content.getBodyPart(1).getContent().toString().contains("Accept invitation"));
        assertEquals("VillaSphere <invites@example.test>", message.getFrom()[0].toString());
    }
    @Test void networkFailurePreservesLinkAndDoesNotReportSent() {
        settings.setResendApiKey("test-key"); server.stop(0);
        var result = send();
        assertFalse(result.emailSent()); assertEquals(EmailService.Status.UNKNOWN, result.status());
        assertNotNull(result.inviteUrl());
    }
}
