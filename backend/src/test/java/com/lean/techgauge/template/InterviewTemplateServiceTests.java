package com.lean.techgauge.template;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.lean.techgauge.audit.AuditTrail;
import com.lean.techgauge.common.ConflictException;
import com.lean.techgauge.common.InvalidFieldException;
import com.lean.techgauge.competency.CompetencyCategory;
import com.lean.techgauge.competency.CompetencyLookup;
import com.lean.techgauge.competency.CompetencyReference;
import com.lean.techgauge.engineeringrole.EngineeringRoleLookup;
import com.lean.techgauge.engineeringrole.EngineeringRoleReference;
import com.lean.techgauge.questionbank.QuestionDifficulty;
import com.lean.techgauge.questionbank.QuestionLookup;
import com.lean.techgauge.questionbank.QuestionReference;
import com.lean.techgauge.questionbank.QuestionStatus;
import com.lean.techgauge.questionbank.QuestionType;
import com.lean.techgauge.seniority.SeniorityLevelLookup;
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
class InterviewTemplateServiceTests {

    private static final Long ACTOR = 1L;

    private static final Long ID = 1L;
    private static final Long ROLE = 2L;
    private static final Long COMPETENCY = 3L;
    private static final Long QUESTION = 4L;
    private static final Long VERSION = 5L;

    @Mock
    private InterviewTemplateRepository repository;

    @Mock
    private EngineeringRoleLookup roles;

    @Mock
    private SeniorityLevelLookup seniorityLevels;

    @Mock
    private CompetencyLookup competencies;

    @Mock
    private QuestionLookup questions;

    @Mock
    private AuditTrail audit;

    @InjectMocks
    private InterviewTemplateService service;

    @Test
    void doesNotActivateATemplateWhoseRoleIsInactive() {
        InterviewTemplate template = complete();
        when(roles.find(ROLE)).thenReturn(Optional.of(new EngineeringRoleReference(ROLE, "Old role", 7L, 60, false)));
        when(questions.findAll(any())).thenReturn(Map.of(QUESTION, question(QuestionStatus.ACTIVE)));
        when(competencies.findAll(any())).thenReturn(Map.of(COMPETENCY, competency()));

        assertThatThrownBy(() -> service.changeStatus(ID,
                new ChangeTemplateStatusRequest(TemplateStatus.ACTIVE, 1L), ACTOR))
                .isInstanceOf(ConflictException.class)
                .hasMessage("The template cannot be activated: the engineering role Old role is inactive.");
        assertThat(template.getStatus()).isEqualTo(TemplateStatus.DRAFT);
        verify(repository, never()).saveAndFlush(any());
    }

    @Test
    void doesNotAddAQuestionThatIsNotActive() {
        InterviewTemplate template = complete();
        template.replaceQuestions(List.of());
        when(questions.findAll(any())).thenReturn(Map.of(QUESTION, question(QuestionStatus.DRAFT)));

        assertThatThrownBy(() -> service.replaceQuestions(ID, new ReplaceTemplateQuestionsRequest(
                List.of(new TemplateQuestionRequest(QUESTION, null, null)), 1L), ACTOR))
                .isInstanceOf(InvalidFieldException.class)
                .extracting("field").isEqualTo("questions[0].questionId");
        assertThat(template.getQuestions()).isEmpty();
        verify(repository, never()).saveAndFlush(any());
    }

    @Test
    void doesNotChangeAnArchivedTemplate() {
        complete().setStatus(TemplateStatus.ARCHIVED);

        assertThatThrownBy(() -> service.replaceCompetencies(ID, new ReplaceTemplateCompetenciesRequest(
                List.of(), 1L), ACTOR))
                .isInstanceOf(ConflictException.class)
                .hasMessage("An archived template cannot be changed. Reactivate it first.");
        verify(repository, never()).saveAndFlush(any());
    }

    /** A draft at version 1 with one competency weighted 100 and one question of it. */
    private InterviewTemplate complete() {
        InterviewTemplate template = new InterviewTemplate("Screening", null, ROLE, 60);
        template.replaceCompetencies(List.of(new TemplateCompetency(COMPETENCY, 100, false, null, 0)));
        template.replaceQuestions(List.of(new TemplateQuestion(QUESTION, VERSION, null, 0)));
        ReflectionTestUtils.setField(template, "version", 1L);
        when(repository.findById(ID)).thenReturn(Optional.of(template));
        return template;
    }

    private static QuestionReference question(QuestionStatus status) {
        return new QuestionReference(QUESTION, "Garbage collection", COMPETENCY, QuestionType.THEORETICAL,
                QuestionDifficulty.ADVANCED, 15, status, VERSION, 1);
    }

    private static CompetencyReference competency() {
        return new CompetencyReference(COMPETENCY, "Java", CompetencyCategory.BACKEND, true);
    }
}
