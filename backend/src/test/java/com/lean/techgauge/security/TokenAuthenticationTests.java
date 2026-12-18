package com.lean.techgauge.security;

import com.lean.techgauge.common.PublicEndpoint;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.lean.techgauge.TestcontainersConfiguration;
import com.nimbusds.jose.jwk.source.ImmutableSecret;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.mvc.method.RequestMappingInfo;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

/** Every endpoint that is not public rejects callers without a valid token with 401, before any other check. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class TokenAuthenticationTests {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    @Qualifier("requestMappingHandlerMapping")
    private RequestMappingHandlerMapping handlerMapping;

    @Autowired
    private JwtEncoder encoder;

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

    @Test
    void rejectsRequestsWithoutAValidTokenOnEveryProtectedEndpoint() throws Exception {
        UUID admin = data.user("ada@example.com", "TECHNICAL_ADMIN");
        UUID inactive = data.user("old@example.com", false, false, "TECHNICAL_ADMIN");
        Instant now = Instant.now();
        Map<String, String> tokens = new LinkedHashMap<>();
        tokens.put("no token", null);
        tokens.put("not a token", "not-a-token");
        tokens.put("another key", token(otherKeyEncoder(), admin.toString(), "techgauge", now, now.plusSeconds(900)));
        tokens.put("expired", token(encoder, admin.toString(), "techgauge",
                now.minus(Duration.ofMinutes(20)), now.minus(Duration.ofMinutes(5))));
        tokens.put("other issuer", token(encoder, admin.toString(), "elsewhere", now, now.plusSeconds(900)));
        tokens.put("unknown user", token(encoder, UUID.randomUUID().toString(), "techgauge", now, now.plusSeconds(900)));
        tokens.put("not a user ID", token(encoder, "admin", "techgauge", now, now.plusSeconds(900)));
        tokens.put("deactivated user", token(encoder, inactive.toString(), "techgauge", now, now.plusSeconds(900)));
        tokens.put("before the password change",
                token(encoder, admin.toString(), "techgauge", now.minus(Duration.ofDays(2)), now.plusSeconds(900)));

        List<MockHttpServletRequestBuilder> requests = protectedEndpoints();
        assertThat(requests).hasSizeGreaterThan(30);
        for (Map.Entry<String, String> token : tokens.entrySet()) {
            for (MockHttpServletRequestBuilder request : protectedEndpoints()) {
                if (token.getValue() != null) {
                    request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token.getValue());
                }
                mockMvc.perform(request)
                        .andExpect(status().isUnauthorized())
                        .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                        .andExpect(jsonPath("$.detail").value("Authentication is required."));
            }
        }
        assertThat(jdbcTemplate.queryForObject("select count(*) from app_user", Integer.class)).isEqualTo(2);
    }

    @Test
    void acceptsAValidTokenOfAnActiveUser() throws Exception {
        UUID admin = data.user("ada@example.com", "TECHNICAL_ADMIN");
        Instant now = Instant.now();

        mockMvc.perform(MockMvcRequestBuilders.get("/api/v1/users").header(HttpHeaders.AUTHORIZATION,
                        "Bearer " + token(encoder, admin.toString(), "techgauge", now, now.plusSeconds(900))))
                .andExpect(status().isOk());
    }

    @Test
    void onlyTheLoginEndpointsArePublic() {
        List<String> publicEndpoints = handlerMapping.getHandlerMethods().entrySet().stream()
                .filter(entry -> isPublic(entry.getValue()))
                .flatMap(entry -> entry.getKey().getPatternValues().stream())
                .sorted()
                .toList();

        assertThat(publicEndpoints).containsExactly(
                "/api/v1/auth/login", "/api/v1/auth/logout", "/api/v1/auth/refresh");
    }

    /** One request per mapped method and path; path variables get a made-up ID, bodies are empty JSON objects. */
    private List<MockHttpServletRequestBuilder> protectedEndpoints() {
        List<MockHttpServletRequestBuilder> requests = new ArrayList<>();
        for (Map.Entry<RequestMappingInfo, HandlerMethod> entry : handlerMapping.getHandlerMethods().entrySet()) {
            HandlerMethod handler = entry.getValue();
            if (!handler.getBeanType().getPackageName().startsWith("com.lean.techgauge") || isPublic(handler)) {
                continue;
            }
            for (String pattern : entry.getKey().getPatternValues()) {
                String path = pattern.replaceAll("\\{[^}]+}", new UUID(0, 1).toString());
                for (var method : entry.getKey().getMethodsCondition().getMethods()) {
                    requests.add(MockMvcRequestBuilders.request(HttpMethod.valueOf(method.name()), path)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{}"));
                }
            }
        }
        return requests;
    }

    private static boolean isPublic(HandlerMethod handler) {
        return AnnotatedElementUtils.hasAnnotation(handler.getBeanType(), PublicEndpoint.class)
                || AnnotatedElementUtils.hasAnnotation(handler.getMethod(), PublicEndpoint.class);
    }

    private static String token(JwtEncoder encoder, String subject, String issuer, Instant issuedAt,
            Instant expiresAt) {
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(issuer)
                .subject(subject)
                .issuedAt(issuedAt)
                .expiresAt(expiresAt)
                .claim("roles", List.of("TECHNICAL_ADMIN"))
                .build();
        return encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims))
                .getTokenValue();
    }

    private static JwtEncoder otherKeyEncoder() {
        byte[] key = new byte[32];
        new SecureRandom().nextBytes(key);
        return new NimbusJwtEncoder(new ImmutableSecret<>(new SecretKeySpec(key, "HmacSHA256")));
    }
}
