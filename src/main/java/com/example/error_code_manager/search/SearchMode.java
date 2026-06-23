package com.example.error_code_manager.search;

/**
 * Controls how the search query is matched against field values.
 *
 *  CONTAINS    (default) – field contains the term anywhere: %term%
 *  STARTS_WITH           – field begins with the term:         term%
 *  ENDS_WITH             – field ends with the term:           %term
 *  EXACT                 – field equals the term exactly       (case-insensitive)
 *  WILDCARD              – term uses * (any chars) and ? (one char) as wildcards;
 *                          literal % and _ are treated as plain characters
 *  REGEX                 – full Java regex (H2's REGEXP_LIKE); case-sensitive by
 *                          default — prepend (?i) for case-insensitive matching
 */
public enum SearchMode {
    CONTAINS,
    STARTS_WITH,
    ENDS_WITH,
    EXACT,
    WILDCARD,
    REGEX
}
