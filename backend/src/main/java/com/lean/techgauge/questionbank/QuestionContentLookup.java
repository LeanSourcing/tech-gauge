package com.lean.techgauge.questionbank;

import java.util.Collection;
import java.util.Map;

/**
 * The full content of question versions, expected answers and rubrics included, for interviews to copy. Separate
 * from {@link QuestionLookup}, which never gives the content, so that only the modules that must copy it use it.
 */
public interface QuestionContentLookup {

    /** Returns the versions that exist, by version ID, in two queries. Unknown IDs are left out. */
    Map<Long, QuestionVersionContent> findContents(Collection<Long> versionIds);
}
