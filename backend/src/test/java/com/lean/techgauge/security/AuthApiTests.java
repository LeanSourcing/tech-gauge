package com.lean.techgauge.security;

import static com.lean.techgauge.security.SecurityTestData.PASSWORD;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.lean.techgauge.TestcontainersConfiguration;
import jakarta.servlet.http.Cookie;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.json.JsonMapper;

/** The real login: no mock users. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@ExtendWith(OutputCaptureExtension.class)
class AuthApiTests {

    private static final String LOGIN = "/api/v1/auth/login";
    private static final String REFRESH = "/api/v1/auth/refresh";
    private static final String LOGOUT = "/api/v1/auth/logout";
    private static final String NEW_PASSWORD = "a brand new password";
    private static final String INVALID_LOGIN = "Invalid email or password.";
    private static final String ENDED = "Your login has ended. Log in again.";
    private static final JsonMapper JSON = JsonMapper.builder().build();

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtDecoder jwtDecoder;

    @Autowired
    private JwtEncoder jwtEncoder;

    private SecurityTestData data;

    @BeforeEach
    void setUp() {
        data = new SecurityTestData(jdbcTemplate, passwordEncoder);
    }

    @AfterEach
    void cleanUp() {
        data.deleteAll();
    }

    // Login

    @Test
    void logsInWithAnAccessTokenAndARefreshTokenCookie() throws Exception {
        Long id = data.user("ada@example.com", "TECHNICAL_ADMIN", "HR");

        MvcResult result = login(" ADA@Example.com ", PASSWORD)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.expiresIn").value(900))
                .andExpect(jsonPath("$.refreshToken").doesNotExist())
                .andExpect(jsonPath("$.user.id").value(id.toString()))
                .andExpect(jsonPath("$.user.email").value("ada@example.com"))
                .andExpect(jsonPath("$.user.roles").value(contains("HR", "TECHNICAL_ADMIN")))
                .andExpect(jsonPath("$.user.mustChangePassword").value(false))
                .andReturn();

        String cookie = result.getResponse().getHeader(HttpHeaders.SET_COOKIE);
        assertThat(cookie).startsWith(RefreshTokenCookie.NAME + "=")
                .contains("Path=/api/v1/auth", "HttpOnly", "SameSite=Strict", "Secure")
                .containsPattern("Max-Age=(2879\\d|28800)");
        Jwt jwt = jwtDecoder.decode(accessToken(result));
        assertThat(jwt.getSubject()).isEqualTo(id.toString());
        assertThat(jwt.getClaimAsString("iss")).isEqualTo("techgauge");
        assertThat(jwt.getClaimAsStringList("roles")).containsExactly("HR", "TECHNICAL_ADMIN");
        assertThat(jwt.getExpiresAt()).isEqualTo(jwt.getIssuedAt().plusSeconds(900));
        assertThat(jdbcTemplate.queryForObject("select count(*) from refresh_token where user_id = ?",
                Integer.class, id)).isOne();

        mockMvc.perform(withToken(get("/api/v1/users"), accessToken(result))).andExpect(status().isOk());
        mockMvc.perform(withToken(get("/api/v1/me"), accessToken(result)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id.toString()))
                .andExpect(jsonPath("$.firstName").value("Ada"))
                .andExpect(jsonPath("$.roles").value(contains("HR", "TECHNICAL_ADMIN")));
    }

    @Test
    void theTokenGrantsOnlyTheUsersRoles() throws Exception {
        data.user("ada@example.com", "HR");
        String token = accessToken(login("ada@example.com", PASSWORD).andReturn());

        mockMvc.perform(withToken(get("/api/v1/users"), token)).andExpect(status().isForbidden());
        mockMvc.perform(withToken(get("/api/v1/competencies"), token)).andExpect(status().isOk());
    }

    @Test
    void rejectsEveryFailedLoginWithTheSameResponse() throws Exception {
        data.user("ada@example.com", "HR");
        data.user("old@example.com", false, false, "HR");

        for (Map<String, String> attempt : List.of(
                Map.of("email", "ada@example.com", "password", "wrong password"),
                Map.of("email", "nobody@example.com", "password", PASSWORD),
                Map.of("email", "old@example.com", "password", PASSWORD),
                Map.of("email", "ada@example.com", "password", "é".repeat(80)))) {
            mockMvc.perform(json(post(LOGIN), JSON.writeValueAsString(attempt)))
                    .andExpect(status().isUnauthorized())
                    .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                    .andExpect(jsonPath("$.detail").value(INVALID_LOGIN))
                    .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE));
        }
        assertThat(jdbcTemplate.queryForObject("select count(*) from refresh_token", Integer.class)).isZero();
    }

    /** AUD-15 D-1: PostgreSQL rejects NUL, which used to end in a 500 and an ERROR log with a stack trace. */
    @Test
    void treatsAControlCharacterInTheEmailAsAnyOtherFailedLogin(CapturedOutput output) throws Exception {
        data.user("ada@example.com", "HR");

        for (String email : List.of("a\u0000b@example.com", "ada@example.com\u0000", "a\u0085b@example.com",
                "a\uD800b@example.com", "ada\u0007@example.com")) {
            mockMvc.perform(json(post(LOGIN), JSON.writeValueAsString(Map.of("email", email, "password", PASSWORD))))
                    .andExpect(status().isUnauthorized())
                    .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                    .andExpect(jsonPath("$.detail").value(INVALID_LOGIN))
                    .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE));
        }
        assertThat(output.getAll()).doesNotContain("ERROR").doesNotContain("Exception");
    }

    @Test
    void validatesTheLoginRequest() throws Exception {
        mockMvc.perform(json(post(LOGIN), "{\"password\": \"x\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[*].field").value(contains("email")));
    }

    @Test
    void locksTheAccountAfterFiveFailedLogins() throws Exception {
        Long id = data.user("ada@example.com", "HR");

        for (int attempt = 0; attempt < 4; attempt++) {
            login("ada@example.com", "wrong password").andExpect(status().isUnauthorized());
        }
        assertThat(failedAttempts(id)).isEqualTo(4);
        login("ada@example.com", PASSWORD).andExpect(status().isOk());
        assertThat(failedAttempts(id)).isZero();

        for (int attempt = 0; attempt < 5; attempt++) {
            login("ada@example.com", "wrong password").andExpect(status().isUnauthorized());
        }
        assertThat(jdbcTemplate.queryForObject(
                "select locked_until between now() + interval '14 minutes' and now() + interval '15 minutes' "
                        + "from app_user", Boolean.class)).isTrue();
        login("ada@example.com", PASSWORD)
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail").value(INVALID_LOGIN));

        jdbcTemplate.update("update app_user set locked_until = now() - interval '1 second'");
        login("ada@example.com", PASSWORD).andExpect(status().isOk());
    }

    // Temporary passwords and password changes

    @Test
    void aTemporaryPasswordGrantsNoRolesUntilItIsChanged() throws Exception {
        Long id = data.user("ada@example.com", true, true, "TECHNICAL_ADMIN");
        MvcResult temporary = login("ada@example.com", PASSWORD)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.user.mustChangePassword").value(true))
                .andReturn();
        String token = accessToken(temporary);
        assertThat(jwtDecoder.decode(token).getClaimAsStringList("roles")).isEmpty();

        mockMvc.perform(withToken(get("/api/v1/users"), token)).andExpect(status().isForbidden());
        mockMvc.perform(withToken(get("/api/v1/me"), token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.mustChangePassword").value(true));

        MvcResult changed = changePassword(token, PASSWORD, NEW_PASSWORD)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.user.mustChangePassword").value(false))
                .andExpect(header().string(HttpHeaders.SET_COOKIE,
                        org.hamcrest.Matchers.startsWith(RefreshTokenCookie.NAME + "=")))
                .andReturn();
        mockMvc.perform(withToken(get("/api/v1/users"), accessToken(changed))).andExpect(status().isOk());
        assertThat(passwordEncoder.matches(NEW_PASSWORD,
                jdbcTemplate.queryForObject("select password_hash from app_user", String.class))).isTrue();
        assertThat(jdbcTemplate.queryForObject("select must_change_password from app_user where id = ?",
                Boolean.class, id)).isFalse();

        // The login from before the change has ended
        refresh(refreshCookie(temporary)).andExpect(status().isUnauthorized());
        refresh(refreshCookie(changed)).andExpect(status().isOk());
        login("ada@example.com", NEW_PASSWORD).andExpect(status().isOk());
        login("ada@example.com", PASSWORD).andExpect(status().isUnauthorized());
    }

    @Test
    void aPasswordChangeEndsTheUsersOtherLogins() throws Exception {
        data.user("ada@example.com", "HR");
        MvcResult laptop = login("ada@example.com", PASSWORD).andReturn();
        MvcResult phone = login("ada@example.com", PASSWORD).andReturn();

        changePassword(accessToken(laptop), PASSWORD, NEW_PASSWORD).andExpect(status().isOk());

        refresh(refreshCookie(phone)).andExpect(status().isUnauthorized());
        assertThat(jdbcTemplate.queryForObject(
                "select count(*) from refresh_token where revoked_at is null", Integer.class)).isOne();
    }

    @Test
    void checksTheCurrentAndTheNewPassword() throws Exception {
        Long id = data.user("ada@example.com", "HR");
        String token = accessToken(login("ada@example.com", PASSWORD).andReturn());

        changePassword(token, "wrong password", NEW_PASSWORD)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("currentPassword"));
        assertThat(failedAttempts(id)).isOne();
        changePassword(token, PASSWORD, PASSWORD)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("newPassword"))
                .andExpect(jsonPath("$.errors[0].message").value("must differ from the current password"));
        changePassword(token, PASSWORD, "ada@example.com")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].message").value("must not be the email address"));
        changePassword(token, PASSWORD, "short")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[*].field").value(contains("newPassword")));
        assertThat(passwordEncoder.matches(PASSWORD,
                jdbcTemplate.queryForObject("select password_hash from app_user", String.class))).isTrue();
        assertThat(failedAttempts(id)).isOne();
    }

    @Test
    void aPasswordChangeResetsTheFailedLogins() throws Exception {
        Long id = data.user("ada@example.com", "HR");
        String token = accessToken(login("ada@example.com", PASSWORD).andReturn());
        for (int attempt = 0; attempt < 3; attempt++) {
            login("ada@example.com", "wrong password").andExpect(status().isUnauthorized());
        }

        changePassword(token, PASSWORD, NEW_PASSWORD).andExpect(status().isOk());

        assertThat(failedAttempts(id)).isZero();
    }

    @Test
    void aLockedAccountCannotChangeThePassword() throws Exception {
        data.user("ada@example.com", "HR");
        String token = accessToken(login("ada@example.com", PASSWORD).andReturn());
        jdbcTemplate.update("update app_user set locked_until = now() + interval '10 minutes'");

        changePassword(token, PASSWORD, NEW_PASSWORD)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("currentPassword"));
    }

    // Refresh and logout

    @Test
    void refreshReplacesTheRefreshToken() throws Exception {
        data.user("ada@example.com", "HR");
        MvcResult loggedIn = login("ada@example.com", PASSWORD).andReturn();

        MvcResult refreshed = refresh(refreshCookie(loggedIn))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.user.email").value("ada@example.com"))
                .andReturn();
        Cookie next = refreshCookie(refreshed);
        assertThat(next.getValue()).isNotEqualTo(refreshCookie(loggedIn).getValue());
        mockMvc.perform(withToken(get("/api/v1/me"), accessToken(refreshed))).andExpect(status().isOk());
        // A new token keeps the expiry of the login
        assertThat(jdbcTemplate.queryForObject(
                "select count(distinct expires_at) from refresh_token", Integer.class)).isOne();
        refresh(next).andExpect(status().isOk());
    }

    @Test
    void aReplacedTokenWorksOnlyDuringTheGracePeriod() throws Exception {
        data.user("ada@example.com", "HR");
        MvcResult loggedIn = login("ada@example.com", PASSWORD).andReturn();
        Cookie first = refreshCookie(loggedIn);
        Cookie second = refreshCookie(refresh(first).andReturn());

        // Another tab that sent the old token at the same moment
        refresh(first)
                .andExpect(status().isOk())
                .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE));

        // Much later the old token is a copy: the whole login ends
        jdbcTemplate.update("update refresh_token set used_at = now() - interval '11 seconds' where used_at is not null");
        refresh(first)
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail").value(ENDED))
                .andExpect(header().string(HttpHeaders.SET_COOKIE,
                        org.hamcrest.Matchers.containsString("Max-Age=0")));
        refresh(second).andExpect(status().isUnauthorized());
    }

    @Test
    void rejectsMissingUnknownAndExpiredRefreshTokens() throws Exception {
        data.user("ada@example.com", "HR");
        MvcResult loggedIn = login("ada@example.com", PASSWORD).andReturn();

        mockMvc.perform(post(REFRESH))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.detail").value(ENDED));
        refresh(new Cookie(RefreshTokenCookie.NAME, "made-up")).andExpect(status().isUnauthorized());

        jdbcTemplate.update("update refresh_token set created_at = now() - interval '9 hours', "
                + "expires_at = now() - interval '1 hour'");
        refresh(refreshCookie(loggedIn)).andExpect(status().isUnauthorized());
    }

    @Test
    void logoutEndsTheLogin() throws Exception {
        data.user("ada@example.com", "HR");
        MvcResult loggedIn = login("ada@example.com", PASSWORD).andReturn();

        mockMvc.perform(post(LOGOUT).cookie(refreshCookie(loggedIn)))
                .andExpect(status().isNoContent())
                .andExpect(header().string(HttpHeaders.SET_COOKIE, org.hamcrest.Matchers.allOf(
                        org.hamcrest.Matchers.startsWith(RefreshTokenCookie.NAME + "=;"),
                        org.hamcrest.Matchers.containsString("Max-Age=0"))));
        refresh(refreshCookie(loggedIn)).andExpect(status().isUnauthorized());
        mockMvc.perform(post(LOGOUT)).andExpect(status().isNoContent());
    }

    @Test
    void logoutWithAReplacedTokenEndsTheWholeLogin() throws Exception {
        data.user("ada@example.com", "HR");
        Cookie first = refreshCookie(login("ada@example.com", PASSWORD).andReturn());
        Cookie second = refreshCookie(refresh(first).andReturn());

        mockMvc.perform(post(LOGOUT).cookie(first)).andExpect(status().isNoContent());

        refresh(second).andExpect(status().isUnauthorized());
    }

    // Changes that apply immediately

    @Test
    void deactivationEndsAccessImmediately() throws Exception {
        Long id = data.user("ada@example.com", "HR");
        MvcResult loggedIn = login("ada@example.com", PASSWORD).andReturn();
        jdbcTemplate.update("update app_user set active = false where id = ?", id);

        mockMvc.perform(withToken(get("/api/v1/me"), accessToken(loggedIn)))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
        refresh(refreshCookie(loggedIn))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string(HttpHeaders.SET_COOKIE, org.hamcrest.Matchers.containsString("Max-Age=0")));
    }

    @Test
    void reactivationDoesNotBringBackEarlierLogins() throws Exception {
        data.user("grace@example.com", "TECHNICAL_ADMIN");
        Long ada = data.user("ada@example.com", "HR");
        String adminToken = accessToken(login("grace@example.com", PASSWORD).andReturn());
        MvcResult loggedIn = login("ada@example.com", PASSWORD).andReturn();
        // Ada's login is a few seconds older than the deactivation
        jdbcTemplate.update("update refresh_token set created_at = now() - interval '5 seconds' where user_id = ?", ada);
        String accessToken = signedToken(ada, Instant.now().minusSeconds(5));
        mockMvc.perform(withToken(get("/api/v1/me"), accessToken)).andExpect(status().isOk());

        changeStatus(adminToken, ada, false, 0).andExpect(status().isOk());
        changeStatus(adminToken, ada, true, 1).andExpect(status().isOk());

        mockMvc.perform(withToken(get("/api/v1/me"), accessToken)).andExpect(status().isUnauthorized());
        refresh(refreshCookie(loggedIn)).andExpect(status().isUnauthorized());
        login("ada@example.com", PASSWORD).andExpect(status().isOk());
    }

    /** Token times have whole seconds: a token of the second in which the tokens became invalid is still accepted. */
    @Test
    void tokensOfTheSecondOfAPasswordChangeAreStillAccepted() throws Exception {
        Long ada = data.user("ada@example.com", "HR");
        Instant second = Instant.now().minusSeconds(30).truncatedTo(ChronoUnit.SECONDS);
        jdbcTemplate.update("update app_user set tokens_valid_from = ?",
                java.sql.Timestamp.from(second.plusMillis(500)));

        mockMvc.perform(withToken(get("/api/v1/me"), signedToken(ada, second))).andExpect(status().isOk());
        mockMvc.perform(withToken(get("/api/v1/me"), signedToken(ada, second.minusSeconds(1))))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void publicEndpointsIgnoreAnExpiredOrInvalidAccessToken() throws Exception {
        Long ada = data.user("ada@example.com", "HR");
        MvcResult loggedIn = login("ada@example.com", PASSWORD).andReturn();
        String expired = signedToken(ada, Instant.now().minusSeconds(3600));

        for (String token : List.of(expired, "not-a-token")) {
            mockMvc.perform(withToken(post(REFRESH).cookie(refreshCookie(loggedIn)), token))
                    .andExpect(status().isOk());
            mockMvc.perform(withToken(json(post(LOGIN), JSON.writeValueAsString(
                            Map.of("email", "ada@example.com", "password", PASSWORD))), token))
                    .andExpect(status().isOk());
            mockMvc.perform(withToken(get("/actuator/health"), token)).andExpect(status().isOk());
            mockMvc.perform(withToken(post(LOGOUT), token)).andExpect(status().isNoContent());
        }
    }

    @Test
    void aPasswordResetEndsAccessImmediately() throws Exception {
        data.user("ada@example.com", "HR");
        MvcResult loggedIn = login("ada@example.com", PASSWORD).andReturn();
        // As an administrator's password reset, a moment after the login
        jdbcTemplate.update("update app_user set tokens_valid_from = now() + interval '2 seconds'");

        mockMvc.perform(withToken(get("/api/v1/me"), accessToken(loggedIn))).andExpect(status().isUnauthorized());
        refresh(refreshCookie(loggedIn)).andExpect(status().isUnauthorized());
    }

    @Test
    void roleChangesApplyImmediately() throws Exception {
        Long id = data.user("ada@example.com", "TECHNICAL_ADMIN", "HR");
        String token = accessToken(login("ada@example.com", PASSWORD).andReturn());
        mockMvc.perform(withToken(get("/api/v1/users"), token)).andExpect(status().isOk());

        jdbcTemplate.update("delete from app_user_role where user_id = ? and role = 'TECHNICAL_ADMIN'", id);

        mockMvc.perform(withToken(get("/api/v1/users"), token)).andExpect(status().isForbidden());
        mockMvc.perform(withToken(get("/api/v1/me"), token))
                .andExpect(jsonPath("$.roles").value(contains("HR")));
    }

    @Test
    void theCallerIsIdentifiedByTheToken() throws Exception {
        Long admin = data.user("ada@example.com", "TECHNICAL_ADMIN");
        data.user("grace@example.com", "TECHNICAL_ADMIN");
        String token = accessToken(login("ada@example.com", PASSWORD).andReturn());

        mockMvc.perform(withToken(json(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .patch("/api/v1/users/" + admin + "/status"), "{\"active\": false, \"version\": 0}"), token))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("You cannot deactivate your own account."));
    }

    // Helpers

    private ResultActions login(String email, String password) throws Exception {
        return mockMvc.perform(json(post(LOGIN), JSON.writeValueAsString(Map.of("email", email, "password", password))));
    }

    private ResultActions refresh(Cookie cookie) throws Exception {
        return mockMvc.perform(post(REFRESH).cookie(cookie));
    }

    private ResultActions changePassword(String token, String current, String next) throws Exception {
        return mockMvc.perform(withToken(json(put("/api/v1/me/password"),
                JSON.writeValueAsString(Map.of("currentPassword", current, "newPassword", next))), token));
    }

    private ResultActions changeStatus(String token, Long id, boolean active, long version) throws Exception {
        return mockMvc.perform(withToken(json(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                .patch("/api/v1/users/" + id + "/status"), "{\"active\": %s, \"version\": %d}".formatted(active, version)),
                token));
    }

    /** An access token issued at the given time, as the backend issues them. */
    private String signedToken(Long userId, Instant issuedAt) {
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer("techgauge")
                .subject(userId.toString())
                .issuedAt(issuedAt)
                .expiresAt(issuedAt.plusSeconds(900))
                .claim("roles", List.of("HR"))
                .build();
        return jwtEncoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims))
                .getTokenValue();
    }

    private int failedAttempts(Long id) {
        return jdbcTemplate.queryForObject("select failed_login_attempts from app_user where id = ?", Integer.class, id);
    }

    static String accessToken(MvcResult result) throws Exception {
        return JsonPath.read(result.getResponse().getContentAsString(), "$.accessToken");
    }

    static Cookie refreshCookie(MvcResult result) {
        String header = result.getResponse().getHeader(HttpHeaders.SET_COOKIE);
        assertThat(header).as("refresh token cookie").isNotNull();
        String value = header.substring(header.indexOf('=') + 1, header.indexOf(';'));
        return new Cookie(RefreshTokenCookie.NAME, value);
    }

    static MockHttpServletRequestBuilder withToken(MockHttpServletRequestBuilder request, String token) {
        return request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
    }

    private static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, String body) {
        return request.contentType(MediaType.APPLICATION_JSON).content(body);
    }
}
