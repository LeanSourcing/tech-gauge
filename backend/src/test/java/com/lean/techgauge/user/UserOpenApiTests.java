package com.lean.techgauge.user;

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
class UserOpenApiTests {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void describesTheUserEndpointsWithoutPasswordData() throws Exception {
        String paths = "$.paths";
        String user = "$.components.schemas.UserResponse.properties";
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath(paths + "['/api/v1/users'].get").exists())
                .andExpect(jsonPath(paths + "['/api/v1/users'].post").exists())
                .andExpect(jsonPath(paths + "['/api/v1/users/{id}'].get").exists())
                .andExpect(jsonPath(paths + "['/api/v1/users/{id}'].put").exists())
                .andExpect(jsonPath(paths + "['/api/v1/users/{id}/roles'].put").exists())
                .andExpect(jsonPath(paths + "['/api/v1/users/{id}/status'].patch").exists())
                .andExpect(jsonPath(paths + "['/api/v1/users/{id}/password-reset'].post").exists())
                // The caller is taken from the security context, not from a request parameter
                .andExpect(jsonPath(paths + "['/api/v1/users/{id}/roles'].put.parameters[*].name")
                        .value(org.hamcrest.Matchers.contains("id")))
                .andExpect(jsonPath(user + ".email").exists())
                .andExpect(jsonPath(user + ".mustChangePassword").exists())
                .andExpect(jsonPath(user + ".passwordHash").doesNotExist())
                .andExpect(jsonPath(user + ".temporaryPassword").doesNotExist())
                .andExpect(jsonPath("$.components.schemas.CreateUserRequest.properties.temporaryPassword").exists());
    }
}
