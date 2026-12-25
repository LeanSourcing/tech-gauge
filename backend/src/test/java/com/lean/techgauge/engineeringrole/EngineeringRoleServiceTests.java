package com.lean.techgauge.engineeringrole;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.lean.techgauge.audit.AuditTrail;
import com.lean.techgauge.common.ChangeStatusRequest;
import com.lean.techgauge.common.ConflictException;
import com.lean.techgauge.common.InvalidFieldException;
import com.lean.techgauge.competency.CompetencyCategory;
import com.lean.techgauge.competency.CompetencyLookup;
import com.lean.techgauge.competency.CompetencyReference;
import com.lean.techgauge.seniority.SeniorityLevelLookup;
import com.lean.techgauge.seniority.SeniorityLevelReference;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class EngineeringRoleServiceTests {

    private static final Long ACTOR = 1L;

    private static final Long ID = 1L;
    private static final Long LEVEL = 2L;
    private static final Long COMPETENCY = 3L;

    @Mock
    private EngineeringRoleRepository repository;

    @Mock
    private SeniorityLevelLookup seniorityLevels;

    @Mock
    private CompetencyLookup competencies;

    @Mock
    private AuditTrail audit;

    @InjectMocks
    private EngineeringRoleService service;

    @Test
    void doesNotActivateARoleWhoseWeightsDoNotTotal100() {
        EngineeringRole role = existing(1);
        role.replaceCompetencies(List.of(new RoleCompetency(COMPETENCY, 99, false, null, null, 0)));

        assertThatThrownBy(() -> service.changeStatus(ID, new ChangeStatusRequest(true, 1L), ACTOR))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("they total 99");
        assertThat(role.isActive()).isFalse();
        verify(repository, never()).saveAndFlush(any());
    }

    @Test
    void doesNotSelectAnInactiveSeniorityLevel() {
        when(seniorityLevels.find(LEVEL)).thenReturn(Optional.of(new SeniorityLevelReference(LEVEL, "OLD", "Old", 1, false)));

        assertThatThrownBy(() -> service.create(new CreateEngineeringRoleRequest("Role", null, LEVEL, 60), ACTOR))
                .isInstanceOf(InvalidFieldException.class)
                .extracting("field").isEqualTo("seniorityLevelId");
        verify(repository, never()).saveAndFlush(any());
    }

    @Test
    void doesNotChangeTheSetWhenAnyCompetencyIsInvalid() {
        EngineeringRole role = existing(1);
        when(competencies.findAll(any())).thenReturn(
                Map.of(COMPETENCY, new CompetencyReference(COMPETENCY, "Java", CompetencyCategory.BACKEND, true)));

        assertThatThrownBy(() -> service.replaceCompetencies(ID, new ReplaceRoleCompetenciesRequest(List.of(
                new RoleCompetencyRequest(COMPETENCY, 50, false, 2, null)), 1L), ACTOR))
                .isInstanceOf(InvalidFieldException.class)
                .extracting("field").isEqualTo("competencies[0].minimumScore");
        assertThat(role.getCompetencies()).isEmpty();
        verify(repository, never()).saveAndFlush(any());
    }

    @Test
    void rejectsChangesBasedOnAnOutdatedVersion() {
        existing(3);

        assertThatThrownBy(() -> service.replaceCompetencies(ID, new ReplaceRoleCompetenciesRequest(List.of(), 2L),
                ACTOR))
                .isInstanceOf(ConflictException.class);
        verify(repository, never()).saveAndFlush(any());
    }

    private EngineeringRole existing(long version) {
        EngineeringRole role = new EngineeringRole("Role", null, LEVEL, 60);
        ReflectionTestUtils.setField(role, "version", version);
        when(repository.findById(ID)).thenReturn(Optional.of(role));
        return role;
    }
}
