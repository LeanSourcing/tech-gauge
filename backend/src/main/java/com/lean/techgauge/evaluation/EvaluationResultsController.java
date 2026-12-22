package com.lean.techgauge.evaluation;

import com.lean.techgauge.common.HrOnly;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * An interview's evaluations and their results, for HR. Interviewers use {@link EvaluationController} and never see
 * each other's evaluations; hiring managers get access with reporting.
 */
@RestController
@RequestMapping("/api/v1/interviews")
@HrOnly
class EvaluationResultsController {

    private final EvaluationResultsService service;

    EvaluationResultsController(EvaluationResultsService service) {
        this.service = service;
    }

    /** Every assigned interviewer's progress, the submitted evaluations and the calculated results. */
    @GetMapping("/{interviewId}/evaluations")
    public EvaluationResultsResponse evaluations(@PathVariable Long interviewId) {
        return service.results(interviewId);
    }
}
