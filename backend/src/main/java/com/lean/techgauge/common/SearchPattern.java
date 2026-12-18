package com.lean.techgauge.common;

/** Builds LIKE patterns in which user input is matched literally. Queries must declare {@code escape '!'}. */
public final class SearchPattern {

    /** The query parameter that carries the search term in every collection endpoint. */
    static final String PARAMETER = "search";

    private SearchPattern() {
    }

    public static String contains(String search) {
        if (search == null) {
            return "%";
        }
        if (TextRules.containsInvalidSearchCharacter(search)) {
            throw new InvalidFieldException(PARAMETER, "must not contain control or invalid characters");
        }
        String escaped = search.strip().replace("!", "!!").replace("%", "!%").replace("_", "!_");
        return "%" + escaped + "%";
    }
}
