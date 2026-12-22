package com.lean.techgauge.evaluation;

import com.lean.techgauge.common.CurrentUser;
import com.lean.techgauge.common.InterviewerOnly;
import jakarta.validation.Valid;
import java.net.URI;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * The caller's own evaluations, for assigned interviewers. Another interviewer's evaluation is reported as not found.
 * HR's view of the submitted evaluations and their results is {@link EvaluationResultsController}.
 */
@RestController
@RequestMapping("/api/v1")
@InterviewerOnly
class EvaluationController {

    static final String PATH = "/api/v1/evaluations";

    private final EvaluationService service;

    EvaluationController(EvaluationService service) {
        this.service = service;
    }

    /** Starts the caller's evaluation of the interview as an empty draft; only once per interview. */
    @PostMapping("/interviews/{interviewId}/evaluations")
    public ResponseEntity<EvaluationResponse> start(@PathVariable Long interviewId, Authentication caller) {
        EvaluationResponse started = service.start(CurrentUser.id(caller), interviewId);
        return ResponseEntity.created(URI.create(PATH + "/" + started.id())).body(started);
    }

    /** The caller's evaluation of the interview, or 204 No Content when it is not started. */
    @GetMapping("/interviews/{interviewId}/evaluations/mine")
    public ResponseEntity<EvaluationResponse> mine(@PathVariable Long interviewId, Authentication caller) {
        return service.findMine(CurrentUser.id(caller), interviewId)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.noContent().build());
    }

    @GetMapping("/evaluations/{id}")
    public EvaluationResponse get(@PathVariable Long id, Authentication caller) {
        return service.get(CurrentUser.id(caller), id);
    }

    /** Saves a draft; a submitted evaluation cannot be changed. */
    @PutMapping("/evaluations/{id}")
    public EvaluationResponse update(@PathVariable Long id, @Valid @RequestBody UpdateEvaluationRequest request,
            Authentication caller) {
        return service.update(CurrentUser.id(caller), id, request);
    }

    /** Submits the evaluation as last saved, which makes it final. */
    @PostMapping("/evaluations/{id}/submit")
    public EvaluationResponse submit(@PathVariable Long id, @Valid @RequestBody SubmitEvaluationRequest request,
            Authentication caller) {
        return service.submit(CurrentUser.id(caller), id, request);
    }
}
