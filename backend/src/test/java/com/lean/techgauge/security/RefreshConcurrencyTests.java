package com.lean.techgauge.security;

import static com.lean.techgauge.security.SecurityTestData.PASSWORD;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import com.lean.techgauge.TestcontainersConfiguration;
import jakarta.servlet.http.Cookie;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.RepeatedTest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class RefreshConcurrencyTests {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private SecurityTestData data;

    @BeforeEach
    void setUp() {
        data = new SecurityTestData(jdbcTemplate, passwordEncoder);
    }

    @AfterEach
    void cleanUp() {
        data.deleteAll();
    }

    /** Two tabs that refresh at the same moment with the same cookie both stay logged in. */
    @RepeatedTest(5)
    void simultaneousRefreshesWithTheSameTokenReplaceItOnce() throws Exception {
        data.user("ada@example.com", "HR");
        Cookie cookie = AuthApiTests.refreshCookie(mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\": \"ada@example.com\", \"password\": \"%s\"}".formatted(PASSWORD)))
                .andReturn());
        CountDownLatch start = new CountDownLatch(1);

        try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
            Future<MockHttpServletResponse> first = executor.submit(refresh(cookie, start));
            Future<MockHttpServletResponse> second = executor.submit(refresh(cookie, start));
            start.countDown();
            List<MockHttpServletResponse> responses = List.of(first.get(), second.get());

            assertThat(responses).extracting(MockHttpServletResponse::getStatus).containsExactly(200, 200);
            assertThat(responses).filteredOn(response -> response.getHeader(HttpHeaders.SET_COOKIE) != null)
                    .hasSize(1);
        }
        assertThat(jdbcTemplate.queryForObject("select count(*) from refresh_token", Integer.class)).isEqualTo(2);
        assertThat(jdbcTemplate.queryForObject("select count(*) from refresh_token where revoked_at is not null",
                Integer.class)).isZero();
    }

    /** Two password changes with the same current password: only one may succeed. */
    @RepeatedTest(5)
    void simultaneousPasswordChangesCannotBothSucceed() throws Exception {
        data.user("ada@example.com", "HR");
        String token = AuthApiTests.accessToken(mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\": \"ada@example.com\", \"password\": \"%s\"}".formatted(PASSWORD)))
                .andReturn());
        CountDownLatch start = new CountDownLatch(1);

        try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
            Future<MockHttpServletResponse> first = executor.submit(changePassword(token, "first new password", start));
            Future<MockHttpServletResponse> second = executor.submit(changePassword(token, "second new password", start));
            start.countDown();
            int firstStatus = first.get().getStatus();
            int secondStatus = second.get().getStatus();

            // The loser either sees the version conflict or, if it started later, a wrong current password
            assertThat(List.of(firstStatus, secondStatus)).containsOnlyOnce(200).hasSize(2)
                    .allMatch(status -> status == 200 || status == 400 || status == 409);
            String winner = firstStatus == 200 ? "first new password" : "second new password";
            assertThat(passwordEncoder.matches(winner,
                    jdbcTemplate.queryForObject("select password_hash from app_user", String.class))).isTrue();
        }
    }

    private Callable<MockHttpServletResponse> changePassword(String token, String newPassword, CountDownLatch start) {
        return () -> {
            start.await();
            return mockMvc.perform(put("/api/v1/me/password")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"currentPassword\": \"%s\", \"newPassword\": \"%s\"}"
                                    .formatted(PASSWORD, newPassword)))
                    .andReturn().getResponse();
        };
    }

    private Callable<MockHttpServletResponse> refresh(Cookie cookie, CountDownLatch start) {
        return () -> {
            start.await();
            return mockMvc.perform(post("/api/v1/auth/refresh").cookie(cookie)).andReturn().getResponse();
        };
    }
}
