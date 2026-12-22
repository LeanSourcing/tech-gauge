package com.lean.techgauge.interview;

import com.lean.techgauge.common.CurrentUser;
import com.lean.techgauge.common.InterviewerOnly;
import com.lean.techgauge.common.PageQuery;
import com.lean.techgauge.common.PageResponse;
import jakarta.validation.Valid;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * The interviewer workspace: the caller's assigned interviews, with the copied questions' full content. INTERVIEWER
 * only, and only for interviews the caller is assigned to; HR's views are in {@link InterviewController}.
 */
@RestController
@RequestMapping(InterviewController.PATH)
@InterviewerOnly
class InterviewerWorkspaceController {

    private final InterviewerWorkspaceService service;

    InterviewerWorkspaceController(InterviewerWorkspaceService service) {
        this.service = service;
    }

    /**
     * The caller's scheduled, in-progress and completed interviews; {@code status} narrows them to one of these.
     * Sorted by time (default, soonest first) or {@code updatedAt}.
     */
    @GetMapping("/assigned-to-me")
    public PageResponse<AssignedInterviewResponse> assignedToMe(
            @RequestParam(required = false) InterviewStatus status,
            @Valid @ParameterObject PageQuery pageQuery,
            Authentication caller) {
        return service.assignedTo(CurrentUser.id(caller), status, pageQuery);
    }

    /** Not found unless the caller is assigned to the interview and it is scheduled, in progress or completed. */
    @GetMapping("/{id}/workspace")
    public InterviewWorkspaceResponse workspace(@PathVariable Long id, Authentication caller) {
        return service.workspace(CurrentUser.id(caller), id);
    }
}
