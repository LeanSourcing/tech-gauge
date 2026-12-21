package com.lean.techgauge.candidate;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** Request objects may reach logs, for example in framework debug output; their personal data must not. */
class CandidateRequestTests {

    @Test
    void leavesPersonalDataOutOfTheTextOfRequests() {
        String create = new CreateCandidateRequest("Ada Lovelace", "ada@example.com", "+44 20 7946 0000",
                "https://example.com/ada", "Referred by Grace").toString();
        String update = new UpdateCandidateRequest("Ada Lovelace", "ada@example.com", "+44 20 7946 0000",
                "https://example.com/ada", "Referred by Grace", 3L).toString();

        assertThat(create).isEqualTo("CreateCandidateRequest[personal data omitted]");
        assertThat(update).isEqualTo("UpdateCandidateRequest[personal data omitted]");
    }
}
