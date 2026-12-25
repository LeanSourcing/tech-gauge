package com.lean.techgauge.audit;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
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
class AuditLogOpenApiTests {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void describesTheReadOnlyAuditLog() throws Exception {
        String paths = "$.paths";
        String entry = "$.components.schemas.AuditLogResponse.properties";
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath(paths + "['/api/v1/audit-logs'].get.parameters[*].name")
                        .value(containsInAnyOrder("actorUserId", "action", "entityType", "entityId", "from", "to",
                                "page", "size", "sort", "direction")))
                .andExpect(jsonPath(paths + "['/api/v1/audit-logs'].post").doesNotExist())
                .andExpect(jsonPath(paths + "['/api/v1/audit-logs/{id}'].get.parameters[*].name").value(contains("id")))
                .andExpect(jsonPath(paths + "['/api/v1/audit-logs/{id}'].put").doesNotExist())
                .andExpect(jsonPath(paths + "['/api/v1/audit-logs/{id}'].delete").doesNotExist())
                .andExpect(jsonPath(entry + ".details.type").value("object"))
                .andExpect(jsonPath(entry + ".actor").exists())
                .andExpect(jsonPath("$.components.schemas.AuditActorResponse.properties.email").doesNotExist());
    }
}
