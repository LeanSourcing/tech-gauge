package com.lean.techgauge.evaluation;

import com.lean.techgauge.common.ConflictException;
import com.lean.techgauge.common.InvalidFieldException;
import com.lean.techgauge.common.InvalidFieldException.Violation;
import com.lean.techgauge.common.ResourceNotFoundException;
import com.lean.techgauge.interview.AssignedInterviewReference;
import com.lean.techgauge.interview.InterviewLookup;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Interviewers' own evaluations.
 *
 * <p>Rules: only an interviewer assigned to the interview evaluates it, once, and sees only their own evaluation.
 * Evaluations are started, changed and submitted while the interview is in progress or completed; an interview the
 * interviewer may not see (a draft, a cancelled one, one they are not assigned to) is reported as not found, with its
 * evaluation. A draft may be incomplete. Submitting needs a score for every competency of the interview, a
 * recommendation and general feedback, and makes the evaluation final: it can no longer be changed. Every change
 * checks and increments the evaluation's version. The interview is locked while an evaluation changes, so that it is
 * not cancelled in between. Submitting never changes the interview's status.
 */
@Service
@Transactional(readOnly = true)
class EvaluationService {

    private static final Logger log = LoggerFactory.getLogger(EvaluationService.class);

    private final EvaluationRepository repository;
    private final InterviewLookup interviews;

    EvaluationService(EvaluationRepository repository, InterviewLookup interviews) {
        this.repository = repository;
        this.interviews = interviews;
    }

    @Transactional
    public EvaluationResponse start(Long userId, Long interviewId) {
        AssignedInterviewReference interview = interviews.lockAssigned(interviewId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Interview", interviewId));
        if (!interview.started()) {
            throw new ConflictException("An evaluation can be started once the interview is in progress.");
        }
        if (repository.existsByInterviewIdAndInterviewerUserId(interviewId, userId)) {
            throw new ConflictException("You have already started an evaluation of this interview.");
        }
        Evaluation saved = repository.saveAndFlush(new Evaluation(interviewId, userId));
        log.info("Evaluation {} of interview {} started by {}", saved.getId(), interviewId, userId);
        return toResponse(saved, interview);
    }

    /** The caller's evaluation of the interview; empty when not started. */
    public Optional<EvaluationResponse> findMine(Long userId, Long interviewId) {
        AssignedInterviewReference interview = interviews.findAssigned(interviewId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Interview", interviewId));
        return repository.findByInterviewIdAndInterviewerUserId(interviewId, userId)
                .map(evaluation -> toResponse(evaluation, interview));
    }

    public EvaluationResponse get(Long userId, Long id) {
        Evaluation evaluation = findOwn(userId, id);
        AssignedInterviewReference interview = interviews.findAssigned(evaluation.getInterviewId(), userId)
                .orElseThrow(() -> notFound(id));
        return toResponse(evaluation, interview);
    }

    @Transactional
    public EvaluationResponse update(Long userId, Long id, UpdateEvaluationRequest request) {
        Evaluation evaluation = findOwn(userId, id);
        AssignedInterviewReference interview = lockChangeable(evaluation, userId, request.version());
        List<EvaluationScoreRequest> items = request.scores() == null ? List.of() : request.scores();
        List<QuestionAssessmentRequest> marks = request.questions() == null ? List.of() : request.questions();
        validate(interview, items, marks);
        List<EvaluationScore> scores = items.stream()
                .map(item -> new EvaluationScore(interview.id(), item.competencyId(), item.score(),
                        normalize(item.evidence())))
                .filter(EvaluationScore::hasContent)
                .toList();
        List<QuestionAssessment> questions = marks.stream()
                .map(item -> new QuestionAssessment(interview.id(), item.questionId(), item.score(),
                        item.isNotAsked(), normalize(item.note())))
                .filter(QuestionAssessment::hasContent)
                .toList();
        boolean changed = evaluation.update(request.recommendation(), normalize(request.generalFeedback()),
                normalize(request.strengths()), normalize(request.weaknesses()), scores, questions);
        // Saving the same content again keeps the version, as for other records
        return toResponse(changed ? repository.saveAndFlush(evaluation) : evaluation, interview);
    }

    @Transactional
    public EvaluationResponse submit(Long userId, Long id, SubmitEvaluationRequest request) {
        Evaluation evaluation = findOwn(userId, id);
        AssignedInterviewReference interview = lockChangeable(evaluation, userId, request.version());
        requireComplete(evaluation, interview);
        evaluation.submit(Instant.now());
        Evaluation saved = repository.saveAndFlush(evaluation);
        log.info("Evaluation {} of interview {} submitted by {}", id, saved.getInterviewId(), userId);
        return toResponse(saved, interview);
    }

    private Evaluation findOwn(Long userId, Long id) {
        return repository.findByIdAndInterviewerUserId(id, userId).orElseThrow(() -> notFound(id));
    }

    /** Locks the interview and checks that the evaluation can still change. */
    private AssignedInterviewReference lockChangeable(Evaluation evaluation, Long userId, Long expectedVersion) {
        AssignedInterviewReference interview = interviews.lockAssigned(evaluation.getInterviewId(), userId)
                .orElseThrow(() -> notFound(evaluation.getId()));
        if (!evaluation.getVersion().equals(expectedVersion)) {
            throw ConflictException.staleVersion();
        }
        if (evaluation.getStatus() == EvaluationStatus.SUBMITTED) {
            throw new ConflictException("A submitted evaluation cannot be changed.");
        }
        if (!interview.started()) {
            throw new ConflictException("An evaluation can be changed only while the interview is in progress or "
                    + "completed.");
        }
        return interview;
    }

    private static void validate(AssignedInterviewReference interview, List<EvaluationScoreRequest> items,
            List<QuestionAssessmentRequest> marks) {
        Set<Long> competencies = Set.copyOf(interview.competencyIds());
        Set<Long> seen = new HashSet<>();
        List<Violation> violations = new ArrayList<>();
        for (int index = 0; index < items.size(); index++) {
            Long competencyId = items.get(index).competencyId();
            String field = "scores[%d].competencyId".formatted(index);
            if (!seen.add(competencyId)) {
                violations.add(new Violation(field, "is listed more than once"));
            } else if (!competencies.contains(competencyId)) {
                violations.add(new Violation(field, "does not refer to a competency of the interview"));
            }
        }
        Set<Long> questions = Set.copyOf(interview.questionIds());
        Set<Long> marked = new HashSet<>();
        for (int index = 0; index < marks.size(); index++) {
            QuestionAssessmentRequest mark = marks.get(index);
            String field = "questions[%d].questionId".formatted(index);
            if (!marked.add(mark.questionId())) {
                violations.add(new Violation(field, "is listed more than once"));
            } else if (!questions.contains(mark.questionId())) {
                violations.add(new Violation(field, "does not refer to a question of the interview"));
            }
            if (mark.isNotAsked() && mark.score() != null) {
                violations.add(new Violation("questions[%d].score".formatted(index),
                        "must be empty for a question that was not asked"));
            }
        }
        if (!violations.isEmpty()) {
            throw new InvalidFieldException(violations);
        }
    }

    private static void requireComplete(Evaluation evaluation, AssignedInterviewReference interview) {
        Set<Long> scored = evaluation.getScores().stream()
                .filter(score -> score.getScore() != null)
                .map(EvaluationScore::getCompetencyId)
                .collect(Collectors.toSet());
        long unscored = interview.competencyIds().stream().filter(id -> !scored.contains(id)).count();
        List<String> missing = new ArrayList<>();
        if (unscored > 0) {
            missing.add("a score for every competency (%d missing)".formatted(unscored));
        }
        if (evaluation.getRecommendation() == null) {
            missing.add("a recommendation");
        }
        if (evaluation.getGeneralFeedback() == null) {
            missing.add("general feedback");
        }
        if (!missing.isEmpty()) {
            throw new ConflictException("Before it can be submitted, the evaluation needs "
                    + String.join(", ", missing) + ". Save them first.");
        }
    }

    private static String normalize(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }

    private static ResourceNotFoundException notFound(Long id) {
        return new ResourceNotFoundException("Evaluation", id);
    }

    private static EvaluationResponse toResponse(Evaluation evaluation, AssignedInterviewReference interview) {
        Map<Long, EvaluationScore> scores = evaluation.getScores().stream()
                .collect(Collectors.toMap(EvaluationScore::getCompetencyId, Function.identity()));
        return new EvaluationResponse(evaluation.getId(), evaluation.getInterviewId(), evaluation.getStatus(),
                evaluation.getRecommendation(), evaluation.getGeneralFeedback(), evaluation.getStrengths(),
                evaluation.getWeaknesses(),
                interview.competencyIds().stream()
                        .map(competencyId -> {
                            EvaluationScore score = scores.get(competencyId);
                            return score == null
                                    ? new EvaluationScoreResponse(competencyId, null, null)
                                    : new EvaluationScoreResponse(competencyId, score.getScore(),
                                            score.getEvidence());
                        })
                        .toList(),
                QuestionAssessmentResponse.listOf(evaluation, interview.questionIds()),
                evaluation.getSubmittedAt(), evaluation.getVersion(), evaluation.getCreatedAt(),
                evaluation.getUpdatedAt());
    }
}
