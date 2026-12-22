package com.lean.techgauge.evaluation;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * The scoring of submitted evaluations (E4, S3): plain calculations, without the database.
 *
 * <p>Scores are rounded to two decimals, half up, once: every value is calculated exactly as a fraction of whole
 * numbers first, so that a result such as 3.675 is never rounded from an approximation. The overall scores use the
 * interview's copied weights: Σ(score × weight) ÷ Σ weights. The combined overall score uses the unrounded means of
 * the competencies. Thresholds are checked apart from the overall score, and nothing here decides anything.
 */
final class EvaluationScoring {

    /** Scores this far apart, or further, mean that the interviewers disagree. */
    static final int DISAGREEMENT_GAP = 2;

    private static final int SCALE = 2;

    private EvaluationScoring() {
    }

    /** A competency of the interview as scored: the copied weight and threshold. */
    record Competency(Long id, int weight, boolean mandatory, Integer minimumScore) {
    }

    /** One submitted evaluation: a score for every competency of the interview. */
    record Submitted(Long interviewerId, Map<Long, Integer> scores) {
    }

    /**
     * @param scores the submitted scores, in the order of the evaluations given
     * @param combinedScore the mean of the submitted scores; null without any
     * @param thresholdMet null when there is no threshold (not mandatory, or no minimum) or no submitted score
     * @param interviewersBelowMinimum who scored under the minimum, even when the combined score meets it
     */
    record CompetencyResult(Long competencyId, List<InterviewerScore> scores, BigDecimal combinedScore,
            boolean interviewersDisagree, Boolean thresholdMet, List<Long> interviewersBelowMinimum) {
    }

    record InterviewerScore(Long interviewerId, int score) {
    }

    /**
     * @param overallScore null without any submitted evaluation
     * @param mandatoryThresholdsMet false when any threshold is not met; null without any submitted evaluation
     */
    record Results(List<CompetencyResult> competencies, BigDecimal overallScore, Boolean mandatoryThresholdsMet) {
    }

    /**
     * One interviewer's overall score. Every competency has a score, as submitting requires; null for an interview
     * without competencies, which an active template never gives.
     */
    static BigDecimal overallScore(List<Competency> competencies, Map<Long, Integer> scores) {
        long weighted = 0;
        long weights = 0;
        for (Competency competency : competencies) {
            weighted += (long) scores.get(competency.id()) * competency.weight();
            weights += competency.weight();
        }
        return weights == 0 ? null : divide(BigInteger.valueOf(weighted), BigInteger.valueOf(weights));
    }

    static Results combine(List<Competency> competencies, List<Submitted> evaluations) {
        List<CompetencyResult> results = new ArrayList<>();
        // The combined overall score as the fraction numerator ÷ denominator, built from exact means
        BigInteger numerator = BigInteger.ZERO;
        BigInteger denominator = BigInteger.ONE;
        long weights = 0;
        boolean thresholdsMet = true;
        for (Competency competency : competencies) {
            List<InterviewerScore> scores = evaluations.stream()
                    .map(evaluation -> new InterviewerScore(evaluation.interviewerId(),
                            evaluation.scores().get(competency.id())))
                    .toList();
            if (scores.isEmpty()) {
                results.add(new CompetencyResult(competency.id(), scores, null, false, null, List.of()));
                continue;
            }
            long sum = scores.stream().mapToLong(InterviewerScore::score).sum();
            int count = scores.size();
            int highest = scores.stream().mapToInt(InterviewerScore::score).max().orElseThrow();
            int lowest = scores.stream().mapToInt(InterviewerScore::score).min().orElseThrow();
            Boolean thresholdMet = null;
            List<Long> below = List.of();
            if (competency.mandatory() && competency.minimumScore() != null) {
                int minimum = competency.minimumScore();
                thresholdMet = sum >= (long) minimum * count;
                thresholdsMet &= thresholdMet;
                below = scores.stream().filter(score -> score.score() < minimum)
                        .map(InterviewerScore::interviewerId).toList();
            }
            results.add(new CompetencyResult(competency.id(), scores,
                    divide(BigInteger.valueOf(sum), BigInteger.valueOf(count)),
                    highest - lowest >= DISAGREEMENT_GAP, thresholdMet, below));
            // numerator/denominator + (sum × weight)/count
            BigInteger term = BigInteger.valueOf(sum * competency.weight());
            BigInteger termDenominator = BigInteger.valueOf(count);
            numerator = numerator.multiply(termDenominator).add(term.multiply(denominator));
            denominator = denominator.multiply(termDenominator);
            weights += competency.weight();
        }
        if (evaluations.isEmpty() || weights == 0) {
            return new Results(results, null, null);
        }
        return new Results(results, divide(numerator, denominator.multiply(BigInteger.valueOf(weights))),
                thresholdsMet);
    }

    private static BigDecimal divide(BigInteger numerator, BigInteger denominator) {
        return new BigDecimal(numerator).divide(new BigDecimal(denominator), SCALE, RoundingMode.HALF_UP);
    }
}
