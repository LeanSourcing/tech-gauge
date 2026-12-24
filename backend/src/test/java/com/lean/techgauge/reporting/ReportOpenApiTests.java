package com.lean.techgauge.reporting;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.hasItem;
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
class ReportOpenApiTests {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void describesTheReportEndpointsWithoutTheCaller() throws Exception {
        String paths = "$.paths";
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath(paths + "['/api/v1/interviews/{id}/report'].get.parameters[*].name")
                        .value(contains("id")))
                .andExpect(jsonPath(paths + "['/api/v1/reports'].get.parameters[*].name")
                        .value(containsInAnyOrder("page", "size", "sort", "direction")))
                .andExpect(jsonPath(paths + "['/api/v1/reports'].get.parameters[*].name")
                        .value(not(hasItem("caller"))));
    }

    @Test
    void keepsTheNotesAndTheQuestionContentOutOfTheReport() throws Exception {
        String question = "$.components.schemas.ReportQuestionScoreResponse.properties";
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath(question + ".title").exists())
                .andExpect(jsonPath(question + ".score").exists())
                .andExpect(jsonPath(question + ".note").doesNotExist())
                .andExpect(jsonPath(question + ".questionText").doesNotExist())
                .andExpect(jsonPath(question + ".expectedAnswer").doesNotExist())
                .andExpect(jsonPath(question + ".rubric").doesNotExist())
                .andExpect(jsonPath("$.components.schemas.InterviewReportResponse.properties.candidate").exists());
    }
}
