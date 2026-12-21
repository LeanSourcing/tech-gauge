package com.lean.techgauge.template;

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
class InterviewTemplateOpenApiTests {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void describesTheTemplateEndpoints() throws Exception {
        String paths = "$.paths";
        String item = paths + "['/api/v1/interview-templates/{id}']";
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath(paths + "['/api/v1/interview-templates'].get").exists())
                .andExpect(jsonPath(paths + "['/api/v1/interview-templates'].post").exists())
                .andExpect(jsonPath(item + ".get").exists())
                .andExpect(jsonPath(item + ".put").exists())
                .andExpect(jsonPath(paths + "['/api/v1/interview-templates/{id}/status'].patch").exists())
                .andExpect(jsonPath(paths + "['/api/v1/interview-templates/{id}/competencies'].put").exists())
                .andExpect(jsonPath(paths + "['/api/v1/interview-templates/{id}/questions'].put").exists())
                .andExpect(jsonPath(paths + "['/api/v1/interview-templates'].get.parameters[*].name")
                        .value(hasItems("engineeringRoleId", "seniorityLevelId", "status", "search", "page")))
                .andExpect(jsonPath("$.components.schemas.InterviewTemplateResponse.properties.activationIssues")
                        .exists());
    }

    @Test
    void describesTemplateQuestionsWithoutTheirContent() throws Exception {
        String question = "$.components.schemas.TemplateQuestionResponse.properties";
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath(question + ".questionVersionId").exists())
                .andExpect(jsonPath(question + ".newerVersionAvailable").exists())
                .andExpect(jsonPath(question + ".currentQuestionVersionId").exists())
                .andExpect(jsonPath(question + ".status.enum").value(hasItems("DRAFT", "ACTIVE", "ARCHIVED")))
                .andExpect(jsonPath(question + ".questionText").doesNotExist())
                .andExpect(jsonPath(question + ".expectedAnswer").doesNotExist())
                .andExpect(jsonPath(question + ".rubric").doesNotExist());
    }
}
