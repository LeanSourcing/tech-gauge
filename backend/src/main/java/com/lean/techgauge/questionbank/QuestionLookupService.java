package com.lean.techgauge.questionbank;

import java.util.Collection;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
class QuestionLookupService implements QuestionLookup {

    private final QuestionRepository questions;
    private final QuestionVersionRepository versions;

    QuestionLookupService(QuestionRepository questions, QuestionVersionRepository versions) {
        this.questions = questions;
        this.versions = versions;
    }

    @Override
    public Map<Long, QuestionReference> findAll(Collection<Long> ids) {
        if (ids.isEmpty()) {
            return Map.of();
        }
        Set<Long> unique = Set.copyOf(ids);
        Map<Long, QuestionVersion> current = versions.findCurrentByQuestionIds(unique).stream()
                .collect(Collectors.toMap(QuestionVersion::getQuestionId, Function.identity()));
        return questions.findAllById(unique).stream()
                .collect(Collectors.toUnmodifiableMap(Question::getId,
                        question -> QuestionReference.from(question, currentVersion(question, current))));
    }

    /** Every question is created with version 1, so a missing current version means the data is damaged. */
    private static QuestionVersion currentVersion(Question question, Map<Long, QuestionVersion> current) {
        QuestionVersion version = current.get(question.getId());
        if (version == null) {
            throw new IllegalStateException("Question %d has no version %d"
                    .formatted(question.getId(), question.getCurrentVersionNumber()));
        }
        return version;
    }

    @Override
    public Map<Long, QuestionVersionReference> findVersions(Collection<Long> versionIds) {
        if (versionIds.isEmpty()) {
            return Map.of();
        }
        return versions.findAllById(Set.copyOf(versionIds)).stream()
                .collect(Collectors.toUnmodifiableMap(QuestionVersion::getId, QuestionVersionReference::from));
    }
}
