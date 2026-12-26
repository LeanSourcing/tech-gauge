package com.lean.techgauge;

import java.nio.file.Files;
import java.nio.file.Path;
import java.security.SecureRandom;
import java.util.Base64;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.test.context.DynamicPropertyRegistrar;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.MountableFile;

/**
 * The tests' database. The application and Liquibase connect as the container's owner account (through the service
 * connection), so that the tests may clean up tables, the audit log included. The restricted application role of
 * AUD-09 still exists, created by the same init script as in Docker Compose, because migration 023 requires it.
 */
@TestConfiguration(proxyBeanMethods = false)
public class TestcontainersConfiguration {

    // Keep in sync with the image in compose.yaml
    private static final String POSTGRES_IMAGE = "postgres:18.7-alpine";

    /** The restricted role of AUD-09, with a password that only exists in a throwaway test container. */
    public static final String APP_ROLE = "techgauge_app";
    public static final String APP_PASSWORD = "app-role-test-password";

    private static final String INIT_SCRIPT = "db/init/10-create-app-role.sh";

    @Bean
    @ServiceConnection
    PostgreSQLContainer postgresContainer() {
        return newDatabase(true);
    }

    /**
     * A new PostgreSQL container. With the role, the repository's init script creates it on the first start, as in
     * Docker Compose; without, the role is missing.
     */
    public static PostgreSQLContainer newDatabase(boolean withAppRole) {
        PostgreSQLContainer container = new PostgreSQLContainer(POSTGRES_IMAGE);
        if (withAppRole) {
            container.withEnv("DB_APP_USERNAME", APP_ROLE)
                    .withEnv("DB_APP_PASSWORD", APP_PASSWORD)
                    .withCopyFileToContainer(MountableFile.forHostPath(initScript()),
                            "/docker-entrypoint-initdb.d/10-create-app-role.sh");
        }
        return container;
    }

    /** Gradle runs from backend/, IntelliJ from the repository root. */
    private static Path initScript() {
        for (Path candidate : new Path[] {Path.of("..", INIT_SCRIPT), Path.of(INIT_SCRIPT)}) {
            if (Files.exists(candidate)) {
                return candidate.toAbsolutePath().normalize();
            }
        }
        throw new IllegalStateException("The init script " + INIT_SCRIPT + " was not found");
    }

    /** A new token signing key for every test run, so that no key is stored in the repository. */
    @Bean
    DynamicPropertyRegistrar tokenKey() {
        byte[] key = new byte[32];
        new SecureRandom().nextBytes(key);
        String encoded = Base64.getEncoder().encodeToString(key);
        return registry -> {
            registry.add("techgauge.auth.jwt-secret", () -> encoded);
            // The role's name for migration 023; the connection comes from the service connection (the owner)
            registry.add("spring.liquibase.parameters.appRole", () -> APP_ROLE);
            // Not read when a service connection supplies the connection, but the placeholders must resolve
            registry.add("spring.datasource.username", () -> "unused");
            registry.add("spring.datasource.password", () -> "unused");
            registry.add("spring.liquibase.user", () -> "unused");
            registry.add("spring.liquibase.password", () -> "unused");
        };
    }
}
