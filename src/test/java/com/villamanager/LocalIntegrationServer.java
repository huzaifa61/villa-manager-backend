package com.villamanager;

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import org.springframework.boot.SpringApplication;

/** Disposable localhost-only API and PostgreSQL for browser integration checks. Never packaged into the app. */
public final class LocalIntegrationServer {
    public static void main(String[] args) throws Exception {
        EmbeddedPostgres postgres = EmbeddedPostgres.start();
        Runtime.getRuntime().addShutdownHook(new Thread(() -> { try { postgres.close(); } catch (Exception ignored) {} }));
        SpringApplication.run(VillaManagerApplication.class,
            "--server.address=127.0.0.1", "--server.port=8080",
            "--spring.datasource.url=" + postgres.getJdbcUrl("postgres", "postgres"),
            "--spring.datasource.username=postgres", "--spring.datasource.password=",
            "--app.jwt.secret=local-test-only-key-with-more-than-sixty-four-characters-for-hs512-1234567",
            "--app.bootstrap.email=integration@example.test", "--app.bootstrap.password=local-integration-password",
            "--app.cors.allowed-origins=http://127.0.0.1:4173,http://127.0.0.1:5173,http://localhost:5173",
            "--app.frontend-url=http://127.0.0.1:4173", "--app.email.provider=none", "--spring.mail.host=", "--spring.mail.username=");
    }
}
