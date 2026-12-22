package com.villamanager;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import com.villamanager.entity.*;
import com.villamanager.repository.*;
import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

@SpringBootTest
@AutoConfigureMockMvc
class BackendIntegrationTest {
    static final EmbeddedPostgres postgres;
    static { try { postgres = EmbeddedPostgres.start(); } catch (Exception ex) { throw new ExceptionInInitializerError(ex); } }
    @DynamicPropertySource static void database(DynamicPropertyRegistry r) {
        r.add("spring.datasource.url", () -> postgres.getJdbcUrl("postgres", "postgres"));
        r.add("spring.datasource.username", () -> "postgres"); r.add("spring.datasource.password", () -> "");
        r.add("app.jwt.secret", () -> "test-only-key-with-more-than-sixty-four-characters-not-a-production-secret-1234");
        r.add("app.bootstrap.email", () -> "");
        r.add("app.cors.allowed-origins", () -> "https://frontend.example");
        r.add("app.email.provider", () -> "none");
    }
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired UserRepository users;
    @Autowired PasswordEncoder passwords;
    @Autowired JdbcTemplate jdbc;
    String token;
    long villa;

    @BeforeEach void setup() throws Exception {
        jdbc.execute("TRUNCATE TABLE payments, expenses, recurring_expense_templates, bookings, guests, documents, service_requests, notifications, activity_logs, apartments, users, villas RESTART IDENTITY CASCADE");
        jdbc.execute("DELETE FROM expense_categories WHERE id=500");
        User user = new User(); user.setEmail("admin@example.test"); user.setFullName("Test Administrator");
        user.setRole(UserRole.GENERAL_MANAGER); user.setPassword(passwords.encode("test-password-123")); users.save(user);
        token = call(post("/v1/auth/login"), Map.of("email", user.getEmail(), "password", "test-password-123"), 200).path("accessToken").asText();
        villa = call(post("/v1/villas"), Map.of("name", "Integration Property"), 201).path("id").asLong();
    }
    JsonNode call(MockHttpServletRequestBuilder request, Object body, int expected) throws Exception {
        request.servletPath("");
        if (token != null) request.header("Authorization", "Bearer " + token);
        if (body != null) request.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsBytes(body));
        MvcResult result = mvc.perform(request).andReturn();
        assertEquals(expected, result.getResponse().getStatus(), result.getResponse().getContentAsString());
        return result.getResponse().getContentAsString().isBlank() ? json.nullNode() : json.readTree(result.getResponse().getContentAsByteArray()).path("data");
    }
    String path(String suffix) { return "/v1/villas/" + villa + suffix; }
    long unit() throws Exception { return call(post(path("/apartments")), Map.of("apartmentNumber", "U-" + UUID.randomUUID(), "openingBalance", 0), 201).path("id").asLong(); }
    @Test void unitExportsAllowMissingOptionalContactFields() throws Exception {
        unit();
        for (String format : List.of("export", "export-pdf", "export-excel")) {
            var response = mvc.perform(get(path("/apartments/" + format)).header("Authorization", "Bearer " + token))
                    .andReturn().getResponse();
            assertEquals(200, response.getStatus(), format);
            assertTrue(response.getContentAsByteArray().length > 100, format);
            if (format.equals("export-pdf")) assertTrue(new String(response.getContentAsByteArray(), 0, 4).equals("%PDF"));
            if (format.equals("export-excel")) assertEquals('P', response.getContentAsByteArray()[0]);
        }
    }
    long guest() throws Exception { return call(post(path("/guests")), Map.of("name", "Test Guest", "email", UUID.randomUUID()+"@example.test"), 200).path("id").asLong(); }
    @Test void smtpConnectionDiagnosticRequiresGeneralManagerAndDoesNotWriteRecords() throws Exception {
        var status = call(post("/v1/users/email/test-connection"), null, 200);
        assertFalse(status.path("connected").asBoolean());
        assertEquals("UNSUPPORTED", status.path("status").asText());
        User viewer = new User(); viewer.setEmail("mail-viewer@example.test"); viewer.setFullName("Viewer");
        viewer.setPassword(passwords.encode("viewer-password")); viewer.setRole(UserRole.VIEWER); viewer.setVillaId(villa); users.save(viewer);
        long usersBefore = users.count();
        token = call(post("/v1/auth/login"), Map.of("email", viewer.getEmail(), "password", "viewer-password"), 200).path("accessToken").asText();
        call(post("/v1/users/email/test-connection"), null, 403);
        token = null; call(post("/v1/users/email/test-connection"), null, 401);
        assertEquals(usersBefore, users.count());
        assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM notifications", Integer.class));
    }
    @Test void invitationsReportDeliveryStatusAndResendRenewsExpiredLinks() throws Exception {
        call(post("/v1/users/invite"), Map.of("email", "invalid-email", "role", "VIEWER", "villaId", villa), 400);
        var invite = call(post("/v1/users/invite"), Map.of("email", "new-viewer@example.test", "role", "VIEWER", "villaId", villa), 201);
        long id = invite.path("id").asLong();
        assertFalse(invite.path("invitationEmailSent").asBoolean());
        assertEquals("NOT_CONFIGURED", invite.path("invitationEmailStatus").asText());
        String oldToken = users.findById(id).orElseThrow().getInviteToken();
        call(post("/v1/users/" + id + "/resend-invite"), null, 400);
        jdbc.update("UPDATE users SET invite_last_attempt_at=now()-interval '2 minutes', invite_expires_at=now()-interval '1 day' WHERE id=?", id);
        var renewed = call(post("/v1/users/" + id + "/resend-invite"), null, 200);
        String newToken = users.findById(id).orElseThrow().getInviteToken();
        assertNotEquals(oldToken, newToken);
        assertTrue(renewed.path("inviteUrl").asText().contains(newToken));
        assertTrue(users.findById(id).orElseThrow().getInviteExpiresAt().isAfter(java.time.LocalDateTime.now().plusDays(6)));
        assertFalse(call(get("/v1/users"), null, 200).toString().contains(newToken));
        call(post("/v1/auth/accept-invite"), Map.of("token", oldToken, "password", "new-viewer-password"), 400);
        call(post("/v1/auth/accept-invite"), Map.of("token", newToken, "password", "new-viewer-password"), 200);
        call(post("/v1/users/" + id + "/resend-invite"), null, 400);
    }
    @Test void invitationResendsRespectPropertyAndRoleBoundaries() throws Exception {
        long id = call(post("/v1/users/invite"), Map.of("email", "pending@example.test", "role", "VIEWER", "villaId", villa), 201).path("id").asLong();
        jdbc.update("UPDATE users SET invite_last_attempt_at=now()-interval '2 minutes' WHERE id=?", id);
        User manager = new User(); manager.setEmail("manager@example.test"); manager.setFullName("Manager");
        manager.setPassword(passwords.encode("manager-password")); manager.setRole(UserRole.VILLA_MANAGER); manager.setVillaId(villa); users.save(manager);
        String adminToken = token;
        token = call(post("/v1/auth/login"), Map.of("email", manager.getEmail(), "password", "manager-password"), 200).path("accessToken").asText();
        call(post("/v1/users/" + id + "/resend-invite"), null, 200);
        manager.setVillaId(villa + 1000); users.save(manager);
        call(post("/v1/users/" + id + "/resend-invite"), null, 403);
        manager.setVillaId(villa); manager.setRole(UserRole.VIEWER); users.save(manager);
        call(post("/v1/users/" + id + "/resend-invite"), null, 403);
        token = null;
        call(post("/v1/users/" + id + "/resend-invite"), null, 401);
        token = adminToken;
    }
    @Test void concurrentInvitationResendsOnlyAllowOneAttempt() throws Exception {
        long id = call(post("/v1/users/invite"), Map.of("email", "cooldown@example.test", "role", "VIEWER", "villaId", villa), 201).path("id").asLong();
        jdbc.update("UPDATE users SET invite_last_attempt_at=now()-interval '2 minutes' WHERE id=?", id);
        var executor = java.util.concurrent.Executors.newFixedThreadPool(2);
        var start = new java.util.concurrent.CountDownLatch(1);
        java.util.concurrent.Callable<Integer> send = () -> {
            start.await();
            return mvc.perform(post("/v1/users/" + id + "/resend-invite").header("Authorization", "Bearer " + token))
                    .andReturn().getResponse().getStatus();
        };
        try {
            var first = executor.submit(send); var second = executor.submit(send); start.countDown();
            var statuses = new ArrayList<>(List.of(first.get(), second.get())); statuses.sort(Integer::compareTo);
            assertEquals(List.of(200, 400), statuses);
        } finally { executor.shutdownNow(); }
    }
    Map<String,Object> booking(long unit, long guest, String in, String out) {
        return Map.of("apartmentId", unit, "guestId", guest, "checkIn", in, "checkOut", out, "status", "CONFIRMED", "total", 100);
    }
    @Test void authenticatedWorkflowPersistsAndProtectsRelations() throws Exception {
        long unit = unit(), guest = guest();
        long booking = call(post(path("/bookings")), booking(unit, guest, "2027-01-01", "2027-01-03"), 200).path("id").asLong();
        long payment = call(post(path("/payments")), Map.of("apartmentId", unit, "bookingId", booking, "amount", 100, "status", "COMPLETED"), 201).path("id").asLong();
        assertEquals(booking, call(get(path("/payments")), null, 200).get(0).path("bookingId").asLong());
        assertEquals(1, jdbc.queryForObject("select count(*) from bookings", Integer.class));
        call(delete(path("/bookings/"+booking)), null, 400);
        call(delete(path("/guests/"+guest)), null, 400);
        call(delete(path("/apartments/"+unit)), null, 400);
        call(delete(path("/payments/"+payment)), null, 200);
        call(delete(path("/bookings/"+booking)), null, 200);
        call(delete(path("/guests/"+guest)), null, 200);
        call(delete(path("/apartments/"+unit)), null, 200);
    }
    @Test void overlapDatesAndCheckoutBoundary() throws Exception {
        long unit = unit(), guest = guest();
        call(post(path("/bookings")), booking(unit, guest, "2027-01-01", "2027-01-03"), 200);
        call(post(path("/bookings")), booking(unit, guest, "2027-01-02", "2027-01-04"), 400);
        call(post(path("/bookings")), booking(unit, guest, "2027-01-03", "2027-01-05"), 200);
        call(post(path("/bookings")), booking(unit, guest, "2027-01-07", "2027-01-06"), 400);
    }
    @Test void concurrentReservationsCannotDoubleBookAUnit() throws Exception {
        long unit = unit(), guest = guest();
        byte[] body = json.writeValueAsBytes(booking(unit, guest, "2027-02-01", "2027-02-04"));
        java.util.concurrent.ExecutorService executor = java.util.concurrent.Executors.newFixedThreadPool(2);
        java.util.concurrent.CountDownLatch start = new java.util.concurrent.CountDownLatch(1);
        java.util.concurrent.Callable<Integer> submit = () -> {
            start.await();
            return mvc.perform(post(path("/bookings")).header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON).content(body)).andReturn().getResponse().getStatus();
        };
        try {
            var first = executor.submit(submit); var second = executor.submit(submit); start.countDown();
            List<Integer> statuses = new ArrayList<>(List.of(first.get(), second.get())); statuses.sort(Integer::compareTo);
            assertEquals(List.of(200, 400), statuses);
            assertEquals(1, jdbc.queryForObject("select count(*) from bookings", Integer.class));
        } finally { executor.shutdownNow(); }
    }
    @Test void migrationsPreserveAnExistingLegacyDatabase() throws Exception {
        String schema = "legacy_migration_test";
        jdbc.execute("CREATE SCHEMA " + schema);
        try {
            try (var connection = postgres.getPostgresDatabase().getConnection()) {
                connection.setSchema(schema);
                org.springframework.jdbc.datasource.init.ScriptUtils.executeSqlScript(connection,
                    new org.springframework.core.io.ClassPathResource("schema.sql"));
                connection.createStatement().execute("INSERT INTO villas(name) VALUES ('Existing property')");
            }
            org.flywaydb.core.Flyway.configure().dataSource(postgres.getJdbcUrl("postgres", "postgres"), "postgres", "")
                .schemas(schema).defaultSchema(schema).baselineOnMigrate(true).baselineVersion("0").load().migrate();
            assertEquals("Existing property", jdbc.queryForObject("SELECT name FROM " + schema + ".villas", String.class));
            assertEquals("bigint", jdbc.queryForObject("SELECT data_type FROM information_schema.columns WHERE table_schema=? AND table_name='villas' AND column_name='id'", String.class, schema));
            assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM " + schema + ".bookings", Integer.class));
        } finally { jdbc.execute("DROP SCHEMA " + schema + " CASCADE"); }
    }
    @Test void crossPropertyRelationsAreRejectedAndViewersCannotWrite() throws Exception {
        long unit = unit(), guest = guest();
        long other = call(post("/v1/villas"), Map.of("name", "Other Property"), 201).path("id").asLong();
        call(post("/v1/villas/"+other+"/bookings"), booking(unit, guest, "2027-01-01", "2027-01-03"), 404);
        User viewer = new User(); viewer.setEmail("viewer@example.test"); viewer.setFullName("Viewer"); viewer.setVillaId(villa);
        viewer.setPassword(passwords.encode("viewer-password")); viewer.setRole(UserRole.VIEWER); users.save(viewer);
        token = call(post("/v1/auth/login"), Map.of("email", viewer.getEmail(), "password", "viewer-password"), 200).path("accessToken").asText();
        call(get(path("/guests")), null, 200);
        call(post(path("/guests")), Map.of("name", "Blocked", "email", "blocked@example.test"), 403);
        call(get("/v1/villas/"+other+"/guests"), null, 403);
    }
    @Test void splitsAreAtomicScopedAndConserveCents() throws Exception {
        List<Long> units = List.of(unit(), unit(), unit());
        call(post(path("/payments")), Map.of("amount", 10, "splitType", "SELECTED_EQUAL", "selectedApartmentIds", units, "status", "COMPLETED"), 201);
        assertEquals(0, new java.math.BigDecimal("10.00").compareTo(jdbc.queryForObject("select sum(amount) from payments", java.math.BigDecimal.class)));
        call(post(path("/payments")), Map.of("amount", 5, "splitType", "SELECTED_EQUAL", "selectedApartmentIds", List.of(units.get(0), 999999)), 400);
        assertEquals(3, jdbc.queryForObject("select count(*) from payments", Integer.class));
        call(post(path("/expenses")), Map.of("amount", -1, "description", "Invalid", "apartmentId", units.get(0)), 400);
    }
    @Test void documentsValidateLinksAndPersist() throws Exception {
        call(post(path("/documents")), Map.of("title", "Contract", "link", "javascript:alert(1)"), 400);
        long id = call(post(path("/documents")), Map.of("title", "Contract", "link", "https://example.test/contract"), 200).path("id").asLong();
        assertEquals("Contract", call(get(path("/documents")), null, 200).get(0).path("title").asText());
        call(delete(path("/documents/"+id)), null, 200);
    }
    @Test void serverCategoriesAndRecurringTemplatesKeepTheirRealIds() throws Exception {
        long unit = unit();
        jdbc.update("INSERT INTO expense_categories(id, name, is_active) VALUES (500, 'Custom category', true)");
        {
            JsonNode expense = call(post(path("/expenses")), Map.of("categoryId", 500, "amount", 12.34, "description", "Categorized expense", "apartmentId", unit), 201);
            assertEquals("Custom category", expense.path("categoryName").asText());
            call(post(path("/expense-templates")), Map.of("categoryId", 500, "amount", 10, "description", "Recurring item", "templateName", "Recurring", "apartmentId", unit, "dayOfMonth", 1), 201);
            assertEquals(1, call(post(path("/expense-templates/run-due")), null, 200).asInt());
            assertEquals(0, call(post(path("/expense-templates/run-due")), null, 200).asInt());
            long other = call(post("/v1/villas"), Map.of("name", "Other"), 201).path("id").asLong();
            call(post("/v1/villas/"+other+"/expense-templates"), Map.of("amount", 10, "description", "Invalid", "templateName", "Invalid", "apartmentId", unit), 400);
        }
    }
    @Test void disabledAccountLosesAccessWithExistingToken() throws Exception {
        User user = users.findByEmailIgnoreCase("admin@example.test").orElseThrow(); user.setIsActive(false); users.save(user);
        call(get("/v1/auth/me"), null, 401);
    }
    @Test void corsUsesExplicitOriginsAndRegistrationIsClosed() throws Exception {
        assertEquals(200, mvc.perform(options("/v1/auth/login").header("Origin", "https://frontend.example").header("Access-Control-Request-Method", "POST")).andReturn().getResponse().getStatus());
        assertEquals(403, mvc.perform(options("/v1/auth/login").header("Origin", "https://untrusted.example").header("Access-Control-Request-Method", "POST")).andReturn().getResponse().getStatus());
        token = null; call(post("/v1/auth/register"), Map.of(), 401);
    }
}
