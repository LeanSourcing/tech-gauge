package com.lean.techgauge.common;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.lean.techgauge.TestcontainersConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;

/** Every request has an ID, in the response, the log lines and the audit entries (AUD A5). */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class RequestIdFilterTests {

    private static final String UUID = "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}";

    @Autowired
    private MockMvc mockMvc;

    @Value("${logging.pattern.level}")
    private String levelPattern;

    @Test
    void givesEveryRequestANewIdAlsoWhenItIsRefused() throws Exception {
        String first = mockMvc.perform(get("/api/v1/users")).andExpect(status().isUnauthorized())
                .andReturn().getResponse().getHeader(RequestId.HEADER);
        String second = mockMvc.perform(get("/api/v1/me").with(user("1").roles("HR")))
                .andReturn().getResponse().getHeader(RequestId.HEADER);

        assertThat(first).matches(UUID);
        assertThat(second).matches(UUID).isNotEqualTo(first);
        // Nothing is left behind for the next request on the same thread
        assertThat(MDC.get(RequestId.MDC_KEY)).isNull();
    }

    @ParameterizedTest
    @ValueSource(strings = {"proxy-42", "a.b_C-9", "0123456789012345678901234567890123456789012345678901234567890123"})
    void keepsAnAcceptableIdFromAProxy(String incoming) throws Exception {
        assertThat(mockMvc.perform(get("/api/v1/users").header(RequestId.HEADER, incoming))
                .andReturn().getResponse().getHeader(RequestId.HEADER)).isEqualTo(incoming);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "two words", "line\nbreak", "{json}", "é",
        "01234567890123456789012345678901234567890123456789012345678901234"})
    void replacesAnyOtherIdSoThatTheCallerCannotWriteIntoTheLogs(String incoming) throws Exception {
        assertThat(mockMvc.perform(get("/api/v1/users").header(RequestId.HEADER, incoming))
                .andReturn().getResponse().getHeader(RequestId.HEADER)).matches(UUID);
    }

    @Test
    void addsTheIdToEveryLogLine() {
        assertThat(levelPattern).contains("%X{" + RequestId.MDC_KEY);
    }
}
