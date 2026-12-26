package com.lean.techgauge;

import java.security.SecureRandom;
import java.util.Base64;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.test.context.DynamicPropertyRegistrar;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * The production setup (AUD-09): Liquibase connects as the container's owner account, the application's datasource as
 * the restricted role. There is no service connection, because it would give both the owner's connection. Only the
 * tests that need the restricted application use it; the rest of the suite runs as the owner.
 */
@TestConfiguration(proxyBeanMethods = false)
public class AppRoleTestcontainersConfiguration {

    @Bean(destroyMethod = "stop")
    PostgreSQLContainer postgresContainer() {
        PostgreSQLContainer container = TestcontainersConfiguration.newDatabase(true);
        container.start();
        return container;
    }

    @Bean
    DynamicPropertyRegistrar appRoleProperties(PostgreSQLContainer container) {
        byte[] key = new byte[32];
        new SecureRandom().nextBytes(key);
        String encoded = Base64.getEncoder().encodeToString(key);
        return registry -> {
            registry.add("techgauge.auth.jwt-secret", () -> encoded);
            registry.add("spring.datasource.url", container::getJdbcUrl);
            registry.add("spring.datasource.username", () -> TestcontainersConfiguration.APP_ROLE);
            registry.add("spring.datasource.password", () -> TestcontainersConfiguration.APP_PASSWORD);
            registry.add("spring.liquibase.url", container::getJdbcUrl);
            registry.add("spring.liquibase.user", container::getUsername);
            registry.add("spring.liquibase.password", container::getPassword);
            registry.add("spring.liquibase.parameters.appRole", () -> TestcontainersConfiguration.APP_ROLE);
        };
    }
}
