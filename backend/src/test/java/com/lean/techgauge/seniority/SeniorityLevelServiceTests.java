package com.lean.techgauge.seniority;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.lean.techgauge.audit.AuditTrail;
import com.lean.techgauge.common.ChangeStatusRequest;
import com.lean.techgauge.common.ConflictException;
import com.lean.techgauge.common.ResourceNotFoundException;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class SeniorityLevelServiceTests {

    private static final Long ACTOR = 1L;

    private static final Long ID = 1L;

    @Mock
    private SeniorityLevelRepository repository;

    @Mock
    private AuditTrail audit;

    @InjectMocks
    private SeniorityLevelService service;

    @Test
    void rejectsDuplicateCodes() {
        when(repository.existsByCode("SENIOR")).thenReturn(true);

        assertThatThrownBy(() -> service.create(new CreateSeniorityLevelRequest("SENIOR", "Senior", null, 1), ACTOR))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("SENIOR");
        verify(repository, never()).saveAndFlush(any());
    }

    @Test
    void trimsTextAndTreatsABlankDescriptionAsMissing() {
        SeniorityLevel level = existingLevel(3);
        when(repository.saveAndFlush(level)).thenReturn(level);

        SeniorityLevelResponse response =
                service.update(ID, new UpdateSeniorityLevelRequest("  Principal ", "  ", 7, 3L), ACTOR);

        assertThat(response.name()).isEqualTo("Principal");
        assertThat(response.description()).isNull();
        assertThat(response.displayOrder()).isEqualTo(7);
    }

    @Test
    void rejectsUpdatesBasedOnAnOutdatedVersion() {
        existingLevel(3);

        assertThatThrownBy(() -> service.update(ID, new UpdateSeniorityLevelRequest("Other", null, 1, 2L), ACTOR))
                .isInstanceOf(ConflictException.class);
        assertThatThrownBy(() -> service.changeStatus(ID, new ChangeStatusRequest(false, 2L), ACTOR))
                .isInstanceOf(ConflictException.class);
        verify(repository, never()).saveAndFlush(any());
    }

    @Test
    void reportsMissingLevels() {
        when(repository.findById(ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.get(ID)).isInstanceOf(ResourceNotFoundException.class);
    }

    private SeniorityLevel existingLevel(long version) {
        SeniorityLevel level = new SeniorityLevel("SENIOR", "Senior", "Description", 3);
        ReflectionTestUtils.setField(level, "version", version);
        when(repository.findById(ID)).thenReturn(Optional.of(level));
        return level;
    }
}
