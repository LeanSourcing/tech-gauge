package com.lean.techgauge.common;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;

class PageQueryTests {

    private static final Set<String> SORTABLE = Set.of("name", "code");

    @Test
    void appliesDefaults() {
        assertThat(new PageQuery(null, null, null, null).toPageable(SORTABLE, "name"))
                .isEqualTo(PageRequest.of(0, 20, Sort.by("name").and(Sort.by("id"))));
    }

    @Test
    void usesRequestedValues() {
        assertThat(new PageQuery(2, 5, "code", Sort.Direction.DESC).toPageable(SORTABLE, "name"))
                .isEqualTo(PageRequest.of(2, 5, Sort.by(Sort.Direction.DESC, "code").and(Sort.by("id"))));
    }

    @Test
    void rejectsUnknownSortFields() {
        assertThatThrownBy(() -> new PageQuery(0, 20, "version", null).toPageable(SORTABLE, "name"))
                .isInstanceOf(InvalidFieldException.class)
                .hasMessage("must be one of [code, name]");
    }
}
