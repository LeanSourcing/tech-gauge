package com.lean.techgauge.template;

import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
class InterviewTemplateLookupService implements InterviewTemplateLookup {

    private final InterviewTemplateRepository repository;

    InterviewTemplateLookupService(InterviewTemplateRepository repository) {
        this.repository = repository;
    }

    @Override
    public List<InterviewTemplateReference> findActiveByRole(Long engineeringRoleId) {
        return repository.findByEngineeringRoleIdAndStatusOrderByNameAscIdAsc(engineeringRoleId, TemplateStatus.ACTIVE)
                .stream()
                .map(InterviewTemplateReference::from)
                .toList();
    }

    @Override
    @Transactional
    public Optional<InterviewTemplateContent> lockForInterview(Long id) {
        return repository.findForShareById(id).map(InterviewTemplateContent::from);
    }
}
