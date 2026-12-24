package com.lean.techgauge.interview;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasItems;
import static org.hamcrest.Matchers.not;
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
class InterviewOpenApiTests {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void describesTheInterviewEndpoints() throws Exception {
        String paths = "$.paths";
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath(paths + "['/api/v1/interviews'].get").exists())
                .andExpect(jsonPath(paths + "['/api/v1/interviews'].post").exists())
                .andExpect(jsonPath(paths + "['/api/v1/interviews/{id}'].get").exists())
                .andExpect(jsonPath(paths + "['/api/v1/interviews/{id}'].put").exists())
                .andExpect(jsonPath(paths + "['/api/v1/interviews/{id}/interviewers'].put").exists())
                .andExpect(jsonPath(paths + "['/api/v1/interviews/{id}/hiring-managers'].put").exists())
                .andExpect(jsonPath(paths + "['/api/v1/interviews/hiring-manager-options'].get").exists())
                .andExpect(jsonPath(paths + "['/api/v1/interviews/{id}/status'].patch").exists())
                .andExpect(jsonPath(paths + "['/api/v1/interviews/interviewer-options'].get").exists())
                .andExpect(jsonPath(paths + "['/api/v1/interviews/template-options'].get").exists())
                .andExpect(jsonPath(paths + "['/api/v1/interviews/assigned-to-me'].get").exists())
                .andExpect(jsonPath(paths + "['/api/v1/interviews/assigned-to-me'].get.parameters[*].name")
                        .value(hasItems("status", "page", "size", "sort", "direction")))
                .andExpect(jsonPath(paths + "['/api/v1/interviews/{id}/workspace'].get").exists())
                .andExpect(jsonPath(paths + "['/api/v1/interviews/{id}'].get.parameters[0].schema.type")
                        .value("integer"))
                .andExpect(jsonPath(paths + "['/api/v1/interviews'].get.parameters[*].name")
                        .value(hasItems("status", "candidateId", "interviewerUserId", "from", "to", "page")));
    }

    @Test
    void describesTheWorkspaceWithTheFullContentAndWithoutTheCaller() throws Exception {
        String question = "$.components.schemas.WorkspaceQuestionResponse.properties";
        String paths = "$.paths";
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath(question + ".questionText").exists())
                .andExpect(jsonPath(question + ".expectedAnswer").exists())
                .andExpect(jsonPath(question + ".rubric").exists())
                .andExpect(jsonPath(question + ".followUpQuestions").exists())
                .andExpect(jsonPath("$.components.schemas.InterviewerNameResponse.properties.email").doesNotExist())
                .andExpect(jsonPath(paths + "['/api/v1/interviews/{id}/workspace'].get.parameters[*].name")
                        .value(contains("id")))
                .andExpect(jsonPath(paths + "['/api/v1/interviews/assigned-to-me'].get.parameters[*].name")
                        .value(not(hasItem("caller"))));
    }

    @Test
    void keepsTheQuestionContentOutOfEveryResponse() throws Exception {
        String question = "$.components.schemas.InterviewQuestionResponse.properties";
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath(question + ".title").exists())
                .andExpect(jsonPath(question + ".questionText").doesNotExist())
                .andExpect(jsonPath(question + ".expectedAnswer").doesNotExist())
                .andExpect(jsonPath(question + ".rubric").doesNotExist())
                .andExpect(jsonPath(question + ".practicalScenario").doesNotExist())
                .andExpect(jsonPath(question + ".followUpQuestions").doesNotExist())
                .andExpect(jsonPath("$.components.schemas.InterviewSummaryResponse.properties.questions")
                        .doesNotExist())
                .andExpect(jsonPath("$.components.schemas.InterviewResponse.properties.status.enum")
                        .value(contains("DRAFT", "SCHEDULED", "IN_PROGRESS", "COMPLETED", "CANCELLED")));
    }
}
