package com.lean.techgauge.security;

import static com.lean.techgauge.security.SecurityTestData.PASSWORD;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.lean.techgauge.AppRoleTestcontainersConfiguration;
import com.lean.techgauge.TestcontainersConfiguration;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.json.JsonMapper;

/**
 * The application as in production (AUD-09): its datasource is the restricted role, Liquibase ran as the owner. A
 * login, a change that is audited and the reading of the audit log work through the API.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(AppRoleTestcontainersConfiguration.class)
@DirtiesContext
class AppRoleSmokeTests {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Test
    void worksThroughTheApiAsTheRestrictedRole() throws Exception {
        assertThat(jdbcTemplate.queryForObject("select current_user", String.class))
                .isEqualTo(TestcontainersConfiguration.APP_ROLE);

        SecurityTestData data = new SecurityTestData(jdbcTemplate, passwordEncoder);
        data.user("smoke-hr@example.com", "HR");
        data.user("smoke-admin@example.com", "TECHNICAL_ADMIN");

        String hr = login("smoke-hr@example.com");
        String candidate = mockMvc.perform(post("/api/v1/candidates")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + hr)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\": \"Ada Lovelace\", \"email\": \"smoke-ada@example.com\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        Integer candidateId = JsonPath.read(candidate, "$.id");

        String admin = login("smoke-admin@example.com");
        mockMvc.perform(get("/api/v1/audit-logs")
                        .param("entityType", "CANDIDATE").param("entityId", String.valueOf(candidateId))
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[*].action").value(hasItem("CANDIDATE_CREATED")));
    }

    private String login(String email) throws Exception {
        String response = mockMvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(JSON.writeValueAsString(Map.of("email", email, "password", PASSWORD))))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(response, "$.accessToken");
    }
}
