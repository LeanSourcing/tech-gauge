package com.lean.techgauge.security;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.lean.techgauge.TestcontainersConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;

/** The API description is only published in the local profile; this test enables it on its own. */
@SpringBootTest(properties = "springdoc.api-docs.enabled=true")
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class AuthOpenApiTests {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void describesTheLoginEndpointsWithoutTheRefreshToken() throws Exception {
        String paths = "$.paths";
        String tokens = "$.components.schemas.TokenResponse.properties";
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath(paths + "['/api/v1/auth/login'].post").exists())
                .andExpect(jsonPath(paths + "['/api/v1/auth/refresh'].post").exists())
                .andExpect(jsonPath(paths + "['/api/v1/auth/logout'].post").exists())
                .andExpect(jsonPath(paths + "['/api/v1/me'].get").exists())
                .andExpect(jsonPath(paths + "['/api/v1/me/password'].put").exists())
                .andExpect(jsonPath(paths + "['/api/v1/me'].get.parameters").doesNotExist())
                .andExpect(jsonPath(tokens + ".accessToken").exists())
                .andExpect(jsonPath(tokens + ".refreshToken").doesNotExist())
                .andExpect(jsonPath("$.components.schemas.CurrentUserResponse.properties.passwordHash").doesNotExist());
    }
}
