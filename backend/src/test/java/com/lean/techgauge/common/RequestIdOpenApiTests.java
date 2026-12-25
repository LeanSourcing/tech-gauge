package com.lean.techgauge.common;

import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.lean.techgauge.TestcontainersConfiguration;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;

/** The API description names the request ID on every response (AUD A5); it is enabled here on its own. */
@SpringBootTest(properties = "springdoc.api-docs.enabled=true")
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class RequestIdOpenApiTests {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void describesTheRequestIdOnEveryResponse() throws Exception {
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['/api/v1/interviews/{id}/hiring-decision'].post.responses['201']"
                        + ".headers['X-Request-Id'].schema.type").value("string"))
                .andExpect(jsonPath("$.paths['/api/v1/users/{id}'].get.responses['200'].headers['X-Request-Id']")
                        .exists())
                .andExpect(jsonPath("$.paths.*.*.responses.*.headers['X-Request-Id']",
                        hasSize(Matchers.greaterThan(40))))
                .andExpect(jsonPath("$.paths.*.*.responses.*.headers['X-Request-Id'].schema.type",
                        everyItem(is("string"))));
    }
}
