package com.lean.techgauge.evaluation;

import com.lean.techgauge.common.ResourceNotFoundException;
import com.lean.techgauge.evaluation.CompetencyResultResponse.InterviewerScoreResponse;
import com.lean.techgauge.interview.InterviewLookup;
import com.lean.techgauge.interview.ScoredInterviewReference;
import com.lean.techgauge.user.UserAccountLookup;
import com.lean.techgauge.user.UserAccountReference;
import java.math.BigDecimal;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * An interview's evaluations and results, for HR (E4, E7, S1-S4).
 *
 * <p>Rules: any interview, in any status; a cancelled interview shows what was submitted before. Drafts count only
 * as IN_PROGRESS: their content is never shown and never scored. The results are calculated on every read from the
 * submitted evaluations, against the interview's copied weights and thresholds; nothing is stored. Recommendations
 * stay with each evaluation and are never combined.
 */
@Service
@Transactional(readOnly = true)
class EvaluationResultsService implements EvaluationResultsLookup {

    private static final Comparator<UserAccountReference> BY_NAME = Comparator
            .comparing(UserAccountReference::lastName, String.CASE_INSENSITIVE_ORDER)
            .thenComparing(UserAccountReference::firstName, String.CASE_INSENSITIVE_ORDER)
            .thenComparing(UserAccountReference::id);

    private final EvaluationRepository repository;
    private final InterviewLookup interviews;
    private final UserAccountLookup users;

    EvaluationResultsService(EvaluationRepository repository, InterviewLookup interviews, UserAccountLookup users) {
        this.repository = repository;
        this.interviews = interviews;
        this.users = users;
    }

    @Override
    public Map<Long, Integer> submittedCounts(Collection<Long> interviewIds) {
        if (interviewIds.isEmpty()) {
            return Map.of();
        }
        Map<Long, Integer> counts = repository.countByInterview(interviewIds, EvaluationStatus.SUBMITTED).stream()
                .collect(Collectors.toMap(InterviewEvaluationCount::interviewId,
                        count -> Math.toIntExact(count.count())));
        return interviewIds.stream().distinct()
                .collect(Collectors.toMap(Function.identity(), id -> counts.getOrDefault(id, 0)));
    }

    @Override
    public EvaluationResultsResponse resultsWithoutNotes(Long interviewId) {
        EvaluationResultsResponse full = results(interviewId);
        return new EvaluationResultsResponse(full.interviewId(), full.complete(), full.interviewers(),
                full.evaluations().stream().map(SubmittedEvaluationResponse::withoutNotes).toList(),
                full.competencies(), full.overallScore(), full.mandatoryThresholdsMet());
    }

    /** HR's view, with the question notes. */
    EvaluationResultsResponse results(Long interviewId) {
        ScoredInterviewReference interview = interviews.find(interviewId)
                .orElseThrow(() -> new ResourceNotFoundException("Interview", interviewId));
        Map<Long, Evaluation> byInterviewer = repository.findByInterviewId(interviewId).stream()
                .collect(Collectors.toMap(Evaluation::getInterviewerUserId, Function.identity()));
        Map<Long, UserAccountReference> found = users.findAll(interview.interviewerIds());
        List<UserAccountReference> interviewers = interview.interviewerIds().stream()
                .map(id -> Objects.requireNonNull(found.get(id)))
                .sorted(BY_NAME)
                .toList();
        List<EvaluationScoring.Competency> competencies = interview.competencies().stream()
                .map(competency -> new EvaluationScoring.Competency(competency.id(), competency.weight(),
                        competency.mandatory(), competency.minimumScore()))
                .toList();
        // The submitted evaluations, in the interviewers' order
        List<Evaluation> submitted = interviewers.stream()
                .map(user -> byInterviewer.get(user.id()))
                .filter(evaluation -> evaluation != null && evaluation.getStatus() == EvaluationStatus.SUBMITTED)
                .toList();
        List<EvaluationScoring.Submitted> scored = submitted.stream()
                .map(evaluation -> new EvaluationScoring.Submitted(evaluation.getInterviewerUserId(),
                        scores(evaluation)))
                .toList();
        EvaluationScoring.Results results = EvaluationScoring.combine(competencies, scored);

        return new EvaluationResultsResponse(interviewId,
                !interviewers.isEmpty() && submitted.size() == interviewers.size(),
                interviewers.stream().map(user -> progress(user, byInterviewer.get(user.id()))).toList(),
                IntStream.range(0, submitted.size())
                        .mapToObj(index -> toResponse(submitted.get(index),
                                found.get(submitted.get(index).getInterviewerUserId()), interview,
                                EvaluationScoring.overallScore(competencies, scored.get(index).scores())))
                        .toList(),
                interview.competencies().stream()
                        .map(competency -> toResponse(competency, results))
                        .toList(),
                results.overallScore(), results.mandatoryThresholdsMet());
    }

    private static InterviewerProgressResponse progress(UserAccountReference user, Evaluation evaluation) {
        EvaluationProgress progress = evaluation == null ? EvaluationProgress.NOT_STARTED
                : evaluation.getStatus() == EvaluationStatus.SUBMITTED ? EvaluationProgress.SUBMITTED
                : EvaluationProgress.IN_PROGRESS;
        return new InterviewerProgressResponse(user.id(), user.firstName(), user.lastName(), progress,
                progress == EvaluationProgress.SUBMITTED ? evaluation.getSubmittedAt() : null);
    }

    private static Map<Long, BigDecimal> scores(Evaluation evaluation) {
        return evaluation.getScores().stream()
                .collect(Collectors.toMap(EvaluationScore::getCompetencyId, EvaluationScore::getScore));
    }

    private static SubmittedEvaluationResponse toResponse(Evaluation evaluation, UserAccountReference user,
            ScoredInterviewReference interview, BigDecimal overallScore) {
        Map<Long, EvaluationScore> scores = evaluation.getScores().stream()
                .collect(Collectors.toMap(EvaluationScore::getCompetencyId, Function.identity()));
        return new SubmittedEvaluationResponse(evaluation.getId(),
                new EvaluatorResponse(user.id(), user.firstName(), user.lastName()),
                evaluation.getRecommendation(), evaluation.getGeneralFeedback(), evaluation.getStrengths(),
                evaluation.getWeaknesses(),
                interview.competencies().stream()
                        .map(competency -> {
                            EvaluationScore score = scores.get(competency.id());
                            return new EvaluationScoreResponse(competency.id(), score.getScore(),
                                    score.getEvidence());
                        })
                        .toList(),
                QuestionAssessmentResponse.listOf(evaluation, interview.questionIds()),
                overallScore, evaluation.getSubmittedAt());
    }

    private static CompetencyResultResponse toResponse(ScoredInterviewReference.Competency competency,
            EvaluationScoring.Results results) {
        EvaluationScoring.CompetencyResult result = results.competencies().stream()
                .filter(item -> item.competencyId().equals(competency.id()))
                .findFirst()
                .orElseThrow();
        return new CompetencyResultResponse(competency.id(), competency.name(), competency.weight(),
                competency.mandatory(), competency.minimumScore(),
                result.scores().stream()
                        .map(score -> new InterviewerScoreResponse(score.interviewerId(), score.score()))
                        .toList(),
                result.combinedScore(), result.interviewersDisagree(), result.thresholdMet(),
                result.interviewersBelowMinimum());
    }
}
