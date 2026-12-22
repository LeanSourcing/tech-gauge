package com.lean.techgauge.interview;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

class InterviewStatusTests {

    @ParameterizedTest
    @CsvSource({
            "DRAFT,       SCHEDULED CANCELLED",
            "SCHEDULED,   IN_PROGRESS CANCELLED",
            "IN_PROGRESS, COMPLETED CANCELLED"
    })
    void openInterviewsMoveForwardOrAreCancelled(InterviewStatus from, String targets) {
        InterviewStatus[] allowed = Arrays.stream(targets.split(" ")).map(InterviewStatus::valueOf)
                .toArray(InterviewStatus[]::new);

        assertThat(Arrays.stream(InterviewStatus.values()).filter(from::canChangeTo))
                .containsExactlyInAnyOrder(allowed);
    }

    @ParameterizedTest
    @EnumSource(value = InterviewStatus.class, names = {"COMPLETED", "CANCELLED"})
    void completedAndCancelledInterviewsAreFinal(InterviewStatus status) {
        assertThat(Arrays.stream(InterviewStatus.values()).filter(status::canChangeTo)).isEmpty();
    }

    @Test
    void onlyDraftsAndScheduledInterviewsAreEditable() {
        assertThat(Arrays.stream(InterviewStatus.values()).filter(InterviewStatus::isEditable))
                .containsExactly(InterviewStatus.DRAFT, InterviewStatus.SCHEDULED);
    }

    @Test
    void noInterviewGoesBackToDraft() {
        assertThat(Arrays.stream(InterviewStatus.values()).filter(status -> status.canChangeTo(InterviewStatus.DRAFT)))
                .isEmpty();
    }
}
