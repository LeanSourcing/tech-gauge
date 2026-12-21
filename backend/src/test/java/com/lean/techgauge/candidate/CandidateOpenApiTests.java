package com.lean.techgauge.candidate;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasItems;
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
class CandidateOpenApiTests {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void describesTheCandidateEndpoints() throws Exception {
        String paths = "$.paths";
        String application = paths + "['/api/v1/candidates/{id}/applications/{applicationId}']";
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath(paths + "['/api/v1/candidates'].get").exists())
                .andExpect(jsonPath(paths + "['/api/v1/candidates'].post").exists())
                .andExpect(jsonPath(paths + "['/api/v1/candidates/{id}'].get").exists())
                .andExpect(jsonPath(paths + "['/api/v1/candidates/{id}'].put").exists())
                .andExpect(jsonPath(paths + "['/api/v1/candidates/{id}/applications'].post").exists())
                .andExpect(jsonPath(application + ".put").exists())
                .andExpect(jsonPath(application + "['/status']").doesNotExist())
                .andExpect(jsonPath(paths + "['/api/v1/candidates/{id}/applications/{applicationId}/status'].patch")
                        .exists())
                .andExpect(jsonPath(paths + "['/api/v1/candidates'].get.parameters[*].name")
                        .value(hasItems("search", "engineeringRoleId", "applicationStatus", "page")));
    }

    @Test
    void keepsContactDetailsAndNotesOutOfTheList() throws Exception {
        String summary = "$.components.schemas.CandidateSummaryResponse.properties";
        String details = "$.components.schemas.CandidateResponse.properties";
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath(summary + ".email").exists())
                .andExpect(jsonPath(summary + ".phone").doesNotExist())
                .andExpect(jsonPath(summary + ".profileReference").doesNotExist())
                .andExpect(jsonPath(summary + ".internalNotes").doesNotExist())
                .andExpect(jsonPath(details + ".internalNotes").exists())
                .andExpect(jsonPath("$.components.schemas.CandidateApplicationResponse.properties.status.enum")
                        .value(contains("NEW", "IN_PROCESS", "ON_HOLD", "HIRED", "REJECTED", "WITHDRAWN")));
    }
}
