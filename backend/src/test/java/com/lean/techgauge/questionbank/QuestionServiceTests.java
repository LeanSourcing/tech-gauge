package com.lean.techgauge.questionbank;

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
import com.lean.techgauge.seniority.SeniorityLevelLookup;
import com.lean.techgauge.seniority.SeniorityLevelReference;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class QuestionServiceTests {

    private static final Long ACTOR = 1L;

    private static final Long ID = 1L;
    private static final Long LEVEL = 2L;
    private static final Long COMPETENCY = 3L;
    private static final QuestionContentRequest CONTENT = new QuestionContentRequest("Text", "Answer",
            new QuestionRubric("1", "2", "3", "4", "5"), null, null);

    @Mock
    private QuestionRepository questions;

    @Mock
    private QuestionVersionRepository versions;

    @Mock
    private CompetencyLookup competencies;

    @Mock
    private SeniorityLevelLookup seniorityLevels;

    @Mock
    private AuditTrail audit;

    @InjectMocks
    private QuestionService service;

    @ParameterizedTest
    @CsvSource({
            "DRAFT, ACTIVE, true", "DRAFT, ARCHIVED, true", "ACTIVE, ARCHIVED, true", "ARCHIVED, ACTIVE, true",
            "ACTIVE, DRAFT, false", "ARCHIVED, DRAFT, false"
    })
    void allowsOnlyTheDefinedStatusTransitions(QuestionStatus from, QuestionStatus to, boolean allowed) {
        assertThat(from.canChangeTo(to)).isEqualTo(allowed);
    }

    @Test
    void doesNotChangeAnArchivedQuestion() {
        Question question = existing(QuestionStatus.ARCHIVED);

        assertThatThrownBy(() -> service.createVersion(ID, new CreateQuestionVersionRequest(CONTENT, 2L), ACTOR))
                .isInstanceOf(ConflictException.class);
        assertThat(question.getCurrentVersionNumber()).isOne();
        verify(questions, never()).saveAndFlush(any());
        verify(versions, never()).saveAndFlush(any());
    }

    @Test
    void doesNotSelectAnInactiveCompetency() {
        when(competencies.findAll(any())).thenReturn(Map.of(COMPETENCY,
                new CompetencyReference(COMPETENCY, "Struts", CompetencyCategory.BACKEND, false)));
        when(seniorityLevels.findAll(any())).thenReturn(Map.of(LEVEL,
                new SeniorityLevelReference(LEVEL, "SENIOR", "Senior", 3, true)));

        assertThatThrownBy(() -> service.create(new CreateQuestionRequest("Title", COMPETENCY,
                QuestionType.CODING, QuestionDifficulty.BASIC, 15, List.of(LEVEL), null, CONTENT), ACTOR))
                .isInstanceOf(InvalidFieldException.class)
                .extracting("field").isEqualTo("competencyId");
        verify(questions, never()).saveAndFlush(any());
    }

    @Test
    void rejectsChangesBasedOnAnOutdatedVersion() {
        existing(QuestionStatus.ACTIVE);

        assertThatThrownBy(() -> service.changeStatus(ID,
                new ChangeQuestionStatusRequest(QuestionStatus.ARCHIVED, 1L), ACTOR))
                .isInstanceOf(ConflictException.class);
        verify(questions, never()).saveAndFlush(any());
    }

    private Question existing(QuestionStatus status) {
        Question question = new Question("Title", COMPETENCY, QuestionType.CODING, QuestionDifficulty.BASIC, 15,
                Set.of(LEVEL), Set.of());
        question.setStatus(status);
        ReflectionTestUtils.setField(question, "version", 2L);
        when(questions.findById(ID)).thenReturn(Optional.of(question));
        return question;
    }
}
