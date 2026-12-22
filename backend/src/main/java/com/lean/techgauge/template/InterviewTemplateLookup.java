package com.lean.techgauge.template;

import java.util.List;
import java.util.Optional;

/** Read access to templates for interviews. */
public interface InterviewTemplateLookup {

    /** The active templates of the engineering role, by name. */
    List<InterviewTemplateReference> findActiveByRole(Long engineeringRoleId);

    /**
     * The template with its competencies and questions, kept from changing until the transaction ends, so that an
     * interview copies one consistent version of it. Empty for an unknown template. Needs a read-write transaction.
     */
    Optional<InterviewTemplateContent> lockForInterview(Long id);
}
