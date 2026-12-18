package com.lean.techgauge.common;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.util.Set;
import java.util.TreeSet;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

/** Pagination and sorting query parameters shared by collection endpoints. */
public record PageQuery(
        @Min(0) @Max(100_000) Integer page,
        @Min(1) @Max(100) Integer size,
        String sort,
        Sort.Direction direction) {

    private static final int DEFAULT_SIZE = 20;

    public PageQuery {
        page = page == null ? 0 : page;
        size = size == null ? DEFAULT_SIZE : size;
        direction = direction == null ? Sort.Direction.ASC : direction;
    }

    /** Sorts only by the given fields, with the ID as a tie-breaker so that pages are stable. */
    public Pageable toPageable(Set<String> sortableFields, String defaultSort) {
        String field = sort == null ? defaultSort : sort;
        if (!sortableFields.contains(field)) {
            throw new InvalidFieldException("sort", "must be one of " + new TreeSet<>(sortableFields));
        }
        return PageRequest.of(page, size, Sort.by(direction, field).and(Sort.by("id")));
    }
}
