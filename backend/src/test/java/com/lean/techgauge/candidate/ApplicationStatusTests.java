package com.lean.techgauge.candidate;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

class ApplicationStatusTests {

    @ParameterizedTest
    @CsvSource({
            "NEW,        IN_PROCESS ON_HOLD REJECTED WITHDRAWN",
            "IN_PROCESS, ON_HOLD HIRED REJECTED WITHDRAWN",
            "ON_HOLD,    IN_PROCESS REJECTED WITHDRAWN"
    })
    void openApplicationsCanMoveOnOrClose(ApplicationStatus from, String targets) {
        ApplicationStatus[] allowed = Arrays.stream(targets.split(" ")).map(ApplicationStatus::valueOf)
                .toArray(ApplicationStatus[]::new);

        assertThat(from.isOpen()).isTrue();
        assertThat(Arrays.stream(ApplicationStatus.values()).filter(from::canChangeTo)).containsExactlyInAnyOrder(allowed);
    }

    @ParameterizedTest
    @EnumSource(value = ApplicationStatus.class, names = {"HIRED", "REJECTED", "WITHDRAWN"})
    void closedApplicationsAreFinal(ApplicationStatus closed) {
        assertThat(closed.isOpen()).isFalse();
        assertThat(Arrays.stream(ApplicationStatus.values()).filter(closed::canChangeTo)).isEmpty();
    }

    @Test
    void noApplicationGoesBackToNew() {
        assertThat(Arrays.stream(ApplicationStatus.values()).filter(status -> status.canChangeTo(ApplicationStatus.NEW)))
                .isEmpty();
    }
}
