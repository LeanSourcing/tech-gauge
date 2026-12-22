package com.lean.techgauge.evaluation;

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
class EvaluationOpenApiTests {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void describesTheEvaluationEndpoints() throws Exception {
        String paths = "$.paths";
        String evaluation = "$.components.schemas.EvaluationResponse.properties";
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath(paths + "['/api/v1/interviews/{interviewId}/evaluations'].post").exists())
                .andExpect(jsonPath(paths + "['/api/v1/interviews/{interviewId}/evaluations'].get").exists())
                .andExpect(jsonPath("$.components.schemas.EvaluationResultsResponse.properties.overallScore")
                        .exists())
                .andExpect(jsonPath("$.components.schemas.CompetencyResultResponse.properties.thresholdMet")
                        .exists())
                .andExpect(jsonPath("$.components.schemas.InterviewerProgressResponse.properties.progress.enum")
                        .value(hasItems("NOT_STARTED", "IN_PROGRESS", "SUBMITTED")))
                .andExpect(jsonPath(paths + "['/api/v1/interviews/{interviewId}/evaluations/mine'].get").exists())
                .andExpect(jsonPath(paths + "['/api/v1/evaluations/{id}'].get").exists())
                .andExpect(jsonPath(paths + "['/api/v1/evaluations/{id}'].put").exists())
                .andExpect(jsonPath(paths + "['/api/v1/evaluations/{id}/submit'].post").exists())
                .andExpect(jsonPath(evaluation + ".recommendation.enum")
                        .value(hasItems("STRONG_YES", "YES", "MIXED", "NO", "STRONG_NO")))
                .andExpect(jsonPath(evaluation + ".scores").exists())
                .andExpect(jsonPath("$.components.schemas.EvaluationScoreRequest.properties.score.maximum")
                        .value(5));
    }
}
