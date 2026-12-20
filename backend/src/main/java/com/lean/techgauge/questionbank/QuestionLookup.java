package com.lean.techgauge.questionbank;

import java.util.Collection;
import java.util.Map;

/**
 * Read access to questions for other modules. It gives the metadata and version identities only, never the content
 * (expected answers and rubrics).
 */
public interface QuestionLookup {

    /** Returns the questions that exist, by ID, with their current version, in two queries. Unknown IDs are left out. */
    Map<Long, QuestionReference> findAll(Collection<Long> ids);

    /** Returns the question versions that exist, by version ID, in one query. Unknown IDs are left out. */
    Map<Long, QuestionVersionReference> findVersions(Collection<Long> versionIds);
}
