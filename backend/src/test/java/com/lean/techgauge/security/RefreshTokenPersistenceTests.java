package com.lean.techgauge.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.lean.techgauge.TestcontainersConfiguration;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
class RefreshTokenPersistenceTests {

    private static final String HASH = "a".repeat(64);

    @Autowired
    private RefreshTokenService service;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private SecurityTestData data;
    private UUID user;

    @BeforeEach
    void setUp() {
        data = new SecurityTestData(jdbcTemplate, passwordEncoder);
        user = data.user("ada@example.com", "HR");
    }

    @AfterEach
    void cleanUp() {
        data.deleteAll();
    }

    @Test
    void storesOnlyAHashOfTheToken() {
        RefreshTokenService.IssuedToken token = service.issue(user);

        String stored = jdbcTemplate.queryForObject("select token_hash from refresh_token", String.class);
        assertThat(stored).hasSize(64).isEqualTo(RefreshTokenService.hash(token.value())).isNotEqualTo(token.value());
        assertThat(token.toString()).doesNotContain(token.value());
    }

    @ParameterizedTest
    @ValueSource(strings = {"short", "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA"})
    void databaseRejectsInvalidHashes(String hash) {
        assertThatThrownBy(() -> insert(user, hash, "now() + interval '1 hour'"))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("ck_refresh_token_hash");
    }

    @Test
    void databaseRejectsInvalidTokens() {
        insert(user, HASH, "now() + interval '1 hour'");

        assertThatThrownBy(() -> insert(user, HASH, "now() + interval '1 hour'"))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("uq_refresh_token_hash");
        assertThatThrownBy(() -> insert(UUID.randomUUID(), "b".repeat(64), "now() + interval '1 hour'"))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("fk_refresh_token_user");
        assertThatThrownBy(() -> insert(user, "c".repeat(64), "now() - interval '1 hour'"))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("ck_refresh_token_expires_at");
    }

    @Test
    void deletesTokensThatExpiredMoreThanADayAgo() {
        jdbcTemplate.update("""
                insert into refresh_token (id, user_id, family_id, token_hash, expires_at, created_at) values
                (gen_random_uuid(), ?, gen_random_uuid(), ?, now() - interval '25 hours', now() - interval '33 hours'),
                (gen_random_uuid(), ?, gen_random_uuid(), ?, now() - interval '23 hours', now() - interval '31 hours')
                """, user, "d".repeat(64), user, "e".repeat(64));
        service.issue(user);

        assertThat(service.deleteExpired()).isOne();
        assertThat(jdbcTemplate.queryForObject("select count(*) from refresh_token", Integer.class)).isEqualTo(2);
    }

    private void insert(UUID userId, String hash, String expiresAt) {
        jdbcTemplate.update("insert into refresh_token (id, user_id, family_id, token_hash, expires_at, created_at) "
                + "values (gen_random_uuid(), ?, gen_random_uuid(), ?, " + expiresAt + ", now())", userId, hash);
    }
}
