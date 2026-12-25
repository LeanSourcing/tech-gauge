package com.lean.techgauge.competency;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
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
class CompetencyServiceTests {

    private static final Long ACTOR = 1L;

    private static final Long ID = 1L;

    @Mock
    private CompetencyRepository repository;

    @Mock
    private AuditTrail audit;

    @InjectMocks
    private CompetencyService service;

    @Test
    void rejectsANameUsedByAnActiveCompetency() {
        when(repository.existsActiveWithName("Java")).thenReturn(true);

        assertThatThrownBy(() -> service.create(
                new CreateCompetencyRequest(" Java ", null, CompetencyCategory.BACKEND, "Criteria"), ACTOR))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("Java");
        verify(repository, never()).saveAndFlush(any());
    }

    @Test
    void trimsTextAndTreatsABlankDescriptionAsMissing() {
        Competency competency = existing(true, 3);
        when(repository.saveAndFlush(competency)).thenReturn(competency);

        CompetencyResponse response = service.update(ID, new UpdateCompetencyRequest(
                "  Spring ", " ", CompetencyCategory.BACKEND, "\n Criteria \n", 3L), ACTOR);

        assertThat(response.name()).isEqualTo("Spring");
        assertThat(response.description()).isNull();
        assertThat(response.evaluationCriteria()).isEqualTo("Criteria");
    }

    @Test
    void checksTheNameWhenUpdatingAnActiveCompetency() {
        existing(true, 3);
        when(repository.existsOtherActiveWithName("Spring", ID)).thenReturn(true);

        assertThatThrownBy(() -> service.update(ID, new UpdateCompetencyRequest(
                "Spring", null, CompetencyCategory.BACKEND, "Criteria", 3L), ACTOR))
                .isInstanceOf(ConflictException.class);
        verify(repository, never()).saveAndFlush(any());
    }

    @Test
    void doesNotCheckTheNameOfAnInactiveCompetency() {
        Competency competency = existing(false, 3);
        when(repository.saveAndFlush(competency)).thenReturn(competency);

        service.update(ID, new UpdateCompetencyRequest("Spring", null, CompetencyCategory.BACKEND, "Criteria", 3L),
                ACTOR);

        verify(repository, never()).existsOtherActiveWithName(anyString(), any());
    }

    @Test
    void checksTheNameOnlyWhenReactivating() {
        existing(false, 3);
        when(repository.existsOtherActiveWithName("Java", ID)).thenReturn(true);

        assertThatThrownBy(() -> service.changeStatus(ID, new ChangeStatusRequest(true, 3L), ACTOR))
                .isInstanceOf(ConflictException.class);

        Competency active = existing(true, 3);
        when(repository.saveAndFlush(active)).thenReturn(active);
        service.changeStatus(ID, new ChangeStatusRequest(false, 3L), ACTOR);
        assertThat(active.isActive()).isFalse();
    }

    @Test
    void rejectsChangesBasedOnAnOutdatedVersion() {
        existing(true, 3);

        assertThatThrownBy(() -> service.update(ID, new UpdateCompetencyRequest(
                "Java", null, CompetencyCategory.BACKEND, "Criteria", 2L), ACTOR))
                .isInstanceOf(ConflictException.class);
        assertThatThrownBy(() -> service.changeStatus(ID, new ChangeStatusRequest(false, 2L), ACTOR))
                .isInstanceOf(ConflictException.class);
        verify(repository, never()).saveAndFlush(any());
    }

    @Test
    void reportsMissingCompetencies() {
        when(repository.findById(ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.get(ID)).isInstanceOf(ResourceNotFoundException.class);
    }

    private Competency existing(boolean active, long version) {
        Competency competency = new Competency("Java", "Description", CompetencyCategory.BACKEND, "Criteria");
        competency.setActive(active);
        ReflectionTestUtils.setField(competency, "version", version);
        when(repository.findById(ID)).thenReturn(Optional.of(competency));
        return competency;
    }
}
