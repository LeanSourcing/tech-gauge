package com.lean.techgauge.questionbank;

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
class QuestionOpenApiTests {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void describesTheQuestionEndpoints() throws Exception {
        String paths = "$.paths";
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath(paths + "['/api/v1/questions'].get").exists())
                .andExpect(jsonPath(paths + "['/api/v1/questions'].post").exists())
                .andExpect(jsonPath(paths + "['/api/v1/questions/{id}'].get").exists())
                .andExpect(jsonPath(paths + "['/api/v1/questions/{id}'].put").exists())
                .andExpect(jsonPath(paths + "['/api/v1/questions/{id}/status'].patch").exists())
                .andExpect(jsonPath(paths + "['/api/v1/questions/{id}/versions'].get").exists())
                .andExpect(jsonPath(paths + "['/api/v1/questions/{id}/versions'].post").exists())
                .andExpect(jsonPath(paths + "['/api/v1/questions/{id}/versions/{versionId}'].get").exists())
                .andExpect(jsonPath(paths + "['/api/v1/questions'].get.parameters[*].name")
                        .value(hasItem("seniorityLevelId")))
                .andExpect(jsonPath("$.components.schemas.QuestionResponse.properties.currentVersion").exists());
    }

    @Test
    void listsQuestionsWithoutTheirContent() throws Exception {
        String summary = "$.components.schemas.QuestionSummaryResponse.properties";
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath(summary + ".title").exists())
                .andExpect(jsonPath(summary + ".currentVersion").doesNotExist())
                .andExpect(jsonPath(summary + ".questionText").doesNotExist())
                .andExpect(jsonPath(summary + ".expectedAnswer").doesNotExist())
                .andExpect(jsonPath(summary + ".rubric").doesNotExist());
    }
}
