package com.lean.techgauge.evaluation;

import static org.assertj.core.api.Assertions.assertThat;

import com.lean.techgauge.evaluation.EvaluationScoring.Competency;
import com.lean.techgauge.evaluation.EvaluationScoring.CompetencyResult;
import com.lean.techgauge.evaluation.EvaluationScoring.InterviewerScore;
import com.lean.techgauge.evaluation.EvaluationScoring.Results;
import com.lean.techgauge.evaluation.EvaluationScoring.Submitted;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** The scoring rules (E4, S3), without Spring or the database. */
class EvaluationScoringTests {

    private static final Long JAVA = 1L;
    private static final Long DESIGN = 2L;
    private static final Long DATABASE = 3L;

    /** The roadmap's example: Java 40%, System Design 40% (mandatory, minimum 4), Database 20%. */
    private static final List<Competency> ROADMAP = List.of(
            new Competency(JAVA, 40, false, null),
            new Competency(DESIGN, 40, true, 4),
            new Competency(DATABASE, 20, false, null));

    @Test
    void calculatesTheRoadmapExampleAndReportsTheThresholdApart() {
        Map<Long, Integer> scores = Map.of(JAVA, 4, DESIGN, 3, DATABASE, 5);

        assertThat(EvaluationScoring.overallScore(ROADMAP, scores)).isEqualByComparingTo("3.80");
        Results results = EvaluationScoring.combine(ROADMAP, List.of(new Submitted(10L, scores)));

        assertThat(results.overallScore()).isEqualTo(new BigDecimal("3.80"));
        assertThat(results.mandatoryThresholdsMet()).isFalse();
        assertThat(result(results, DESIGN).thresholdMet()).isFalse();
        assertThat(result(results, DESIGN).interviewersBelowMinimum()).containsExactly(10L);
        // Competencies without a threshold report none
        assertThat(result(results, JAVA).thresholdMet()).isNull();
    }

    @Test
    void combinesTheMeansOfTheSubmittedScoresAndKeepsEachInterviewersScore() {
        Results results = EvaluationScoring.combine(ROADMAP, List.of(
                new Submitted(10L, Map.of(JAVA, 4, DESIGN, 4, DATABASE, 5)),
                new Submitted(20L, Map.of(JAVA, 3, DESIGN, 5, DATABASE, 4)),
                new Submitted(30L, Map.of(JAVA, 3, DESIGN, 4, DATABASE, 4))));

        assertThat(result(results, JAVA).scores()).containsExactly(
                new InterviewerScore(10L, 4), new InterviewerScore(20L, 3), new InterviewerScore(30L, 3));
        // 10/3 = 3.333..., 13/3 = 4.333..., 13/3 = 4.333...
        assertThat(result(results, JAVA).combinedScore()).isEqualTo(new BigDecimal("3.33"));
        assertThat(result(results, DESIGN).combinedScore()).isEqualTo(new BigDecimal("4.33"));
        // (10/3 × 40 + 13/3 × 40 + 13/3 × 20) / 100 = 1180/300 = 3.933...
        assertThat(results.overallScore()).isEqualTo(new BigDecimal("3.93"));
        assertThat(result(results, DESIGN).thresholdMet()).isTrue();
        assertThat(results.mandatoryThresholdsMet()).isTrue();
    }

    @ParameterizedTest
    @CsvSource({
            // Two interviewers: (a + b) / 2 has at most one decimal
            "3, 4, 3.50",
            "1, 5, 3.00"
    })
    void roundsTheMeanOfACompetency(int first, int second, String expected) {
        Results results = EvaluationScoring.combine(List.of(new Competency(JAVA, 100, false, null)), List.of(
                new Submitted(10L, Map.of(JAVA, first)), new Submitted(20L, Map.of(JAVA, second))));

        assertThat(result(results, JAVA).combinedScore()).isEqualTo(new BigDecimal(expected));
    }

    @Test
    void roundsHalfUpFromTheExactValue() {
        // Weights 75 and 25 of 100 with means 3.5 and 3.2: exactly 3.425 → 3.43 (an approximation could give 3.42)
        List<Competency> competencies = List.of(new Competency(JAVA, 75, false, null),
                new Competency(DESIGN, 25, false, null));
        List<Submitted> evaluations = List.of(
                new Submitted(10L, Map.of(JAVA, 3, DESIGN, 3)),
                new Submitted(20L, Map.of(JAVA, 4, DESIGN, 3)),
                new Submitted(30L, Map.of(JAVA, 4, DESIGN, 3)),
                new Submitted(40L, Map.of(JAVA, 3, DESIGN, 4)),
                new Submitted(50L, Map.of(JAVA, 3, DESIGN, 3)),
                new Submitted(60L, Map.of(JAVA, 4, DESIGN, 3)),
                new Submitted(70L, Map.of(JAVA, 4, DESIGN, 4)),
                new Submitted(80L, Map.of(JAVA, 3, DESIGN, 3)),
                new Submitted(90L, Map.of(JAVA, 4, DESIGN, 3)),
                new Submitted(100L, Map.of(JAVA, 3, DESIGN, 3)));

        Results results = EvaluationScoring.combine(competencies, evaluations);

        assertThat(result(results, JAVA).combinedScore()).isEqualTo(new BigDecimal("3.50"));
        assertThat(result(results, DESIGN).combinedScore()).isEqualTo(new BigDecimal("3.20"));
        assertThat(results.overallScore()).isEqualTo(new BigDecimal("3.43"));
        // One interviewer, weights 1 and 7: (3 × 1 + 4 × 7) / 8 = 3.875 → 3.88
        assertThat(EvaluationScoring.overallScore(List.of(new Competency(JAVA, 1, false, null),
                new Competency(DESIGN, 7, false, null)), Map.of(JAVA, 3, DESIGN, 4)))
                .isEqualTo(new BigDecimal("3.88"));
    }

    @Test
    void doesNotRoundTheMeansBeforeTheOverallScore() {
        List<Competency> competencies = List.of(new Competency(JAVA, 50, false, null),
                new Competency(DESIGN, 50, false, null));
        Results results = EvaluationScoring.combine(competencies, List.of(
                new Submitted(10L, Map.of(JAVA, 1, DESIGN, 1)),
                new Submitted(20L, Map.of(JAVA, 1, DESIGN, 1)),
                new Submitted(30L, Map.of(JAVA, 1, DESIGN, 3))));

        assertThat(result(results, JAVA).combinedScore()).isEqualTo(new BigDecimal("1.00"));
        assertThat(result(results, DESIGN).combinedScore()).isEqualTo(new BigDecimal("1.67"));
        // Exactly (1 + 5/3) / 2 = 4/3 → 1.33; from the rounded means (1.00 + 1.67) / 2 = 1.335 → 1.34
        assertThat(results.overallScore()).isEqualTo(new BigDecimal("1.33"));
    }

    @ParameterizedTest
    @CsvSource({
            "3, 4, false",
            "3, 5, true",
            "1, 5, true",
            "4, 4, false"
    })
    void flagsInterviewersWhoAreTwoOrMorePointsApart(int first, int second, boolean disagree) {
        Results results = EvaluationScoring.combine(List.of(new Competency(JAVA, 100, false, null)), List.of(
                new Submitted(10L, Map.of(JAVA, first)), new Submitted(20L, Map.of(JAVA, second))));

        assertThat(result(results, JAVA).interviewersDisagree()).isEqualTo(disagree);
    }

    @Test
    void listsAnInterviewerBelowTheMinimumWhenTheMeanMeetsIt() {
        Results results = EvaluationScoring.combine(List.of(new Competency(DESIGN, 100, true, 3)), List.of(
                new Submitted(10L, Map.of(DESIGN, 2)), new Submitted(20L, Map.of(DESIGN, 4))));

        assertThat(result(results, DESIGN).combinedScore()).isEqualTo(new BigDecimal("3.00"));
        assertThat(result(results, DESIGN).thresholdMet()).isTrue();
        assertThat(result(results, DESIGN).interviewersBelowMinimum()).containsExactly(10L);
        assertThat(results.mandatoryThresholdsMet()).isTrue();
    }

    @Test
    void checksNoThresholdForAMandatoryCompetencyWithoutAMinimum() {
        Results results = EvaluationScoring.combine(List.of(new Competency(DESIGN, 100, true, null)), List.of(
                new Submitted(10L, Map.of(DESIGN, 1))));

        assertThat(result(results, DESIGN).thresholdMet()).isNull();
        assertThat(result(results, DESIGN).interviewersBelowMinimum()).isEmpty();
        assertThat(results.mandatoryThresholdsMet()).isTrue();
    }

    @Test
    void reportsNoResultsWithoutSubmittedEvaluations() {
        Results results = EvaluationScoring.combine(ROADMAP, List.of());

        assertThat(results.overallScore()).isNull();
        assertThat(results.mandatoryThresholdsMet()).isNull();
        assertThat(results.competencies()).extracting(CompetencyResult::competencyId)
                .containsExactly(JAVA, DESIGN, DATABASE);
        assertThat(results.competencies()).allSatisfy(result -> {
            assertThat(result.combinedScore()).isNull();
            assertThat(result.scores()).isEmpty();
            assertThat(result.thresholdMet()).isNull();
            assertThat(result.interviewersDisagree()).isFalse();
        });
    }

    @Test
    void dividesByTheWeightsThatAreThereWhenTheyDoNotTotal100() {
        List<Competency> competencies = List.of(new Competency(JAVA, 30, false, null),
                new Competency(DESIGN, 10, false, null));

        // (5 × 30 + 1 × 10) / 40 = 4.00
        assertThat(EvaluationScoring.overallScore(competencies, Map.of(JAVA, 5, DESIGN, 1)))
                .isEqualTo(new BigDecimal("4.00"));
    }

    @Test
    void meetsAThresholdExactlyAtTheMinimumAndMissesItJustBelow() {
        List<Competency> competencies = List.of(new Competency(DESIGN, 100, true, 3));

        // (3 + 3 + 3) / 3 = 3: met
        assertThat(result(EvaluationScoring.combine(competencies, List.of(
                new Submitted(10L, Map.of(DESIGN, 3)), new Submitted(20L, Map.of(DESIGN, 3)),
                new Submitted(30L, Map.of(DESIGN, 3)))), DESIGN).thresholdMet()).isTrue();
        // (3 + 3 + 2) / 3 = 2.67: not met
        assertThat(result(EvaluationScoring.combine(competencies, List.of(
                new Submitted(10L, Map.of(DESIGN, 3)), new Submitted(20L, Map.of(DESIGN, 3)),
                new Submitted(30L, Map.of(DESIGN, 2)))), DESIGN).thresholdMet()).isFalse();
    }

    @Test
    void checksTheThresholdOnTheExactMeanNotTheRoundedOne() {
        // 299 interviewers with 3 and one with 2: the mean 899/300 = 2.9966... shows as 3.00 but is under 3
        List<Submitted> evaluations = new ArrayList<>();
        for (long interviewer = 1; interviewer < 300; interviewer++) {
            evaluations.add(new Submitted(interviewer, Map.of(DESIGN, 3)));
        }
        evaluations.add(new Submitted(300L, Map.of(DESIGN, 2)));

        CompetencyResult result = result(EvaluationScoring.combine(
                List.of(new Competency(DESIGN, 100, true, 3)), evaluations), DESIGN);

        assertThat(result.combinedScore()).isEqualTo(new BigDecimal("3.00"));
        assertThat(result.thresholdMet()).isFalse();
    }

    @Test
    void hasNoOverallScoreWithoutCompetencies() {
        assertThat(EvaluationScoring.overallScore(List.of(), Map.of())).isNull();
        Results results = EvaluationScoring.combine(List.of(), List.of(new Submitted(10L, Map.of())));
        assertThat(results.overallScore()).isNull();
        assertThat(results.competencies()).isEmpty();
    }

    private static CompetencyResult result(Results results, Long competency) {
        return results.competencies().stream().filter(result -> result.competencyId().equals(competency))
                .findFirst().orElseThrow();
    }
}
