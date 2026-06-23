package com.example.error_code_manager.search;

import jakarta.persistence.criteria.*;
import org.springframework.data.jpa.domain.Specification;

import java.util.ArrayList;
import java.util.List;

/**
 * Builds a JPA {@link Specification} that matches a search query against one or
 * more string fields of any entity type, using the requested {@link SearchMode}.
 *
 * <h3>Escape strategy</h3>
 * For LIKE-based modes we use {@code '!'} as the ESCAPE character so that
 * {@code %}, {@code _}, and {@code !} typed by the user are treated as literal
 * characters rather than SQL wildcards:
 * <pre>
 *   !%  →  literal %
 *   !_  →  literal _
 *   !!  →  literal !
 * </pre>
 * Spring Data's {@code ContainingIgnoreCase} handles escaping internally for the
 * individual field methods in the existing {@code /api/errorCodes/search} endpoint;
 * this class handles it explicitly for the generic Criteria path.
 *
 * <h3>Null fields</h3>
 * When a database column is NULL, {@code LOWER(null) LIKE '%term%'} evaluates to
 * NULL (false in SQL). Null fields are therefore silently skipped — they never
 * match and never cause errors.
 *
 * <h3>REGEX mode</h3>
 * Uses H2's {@code REGEXP_LIKE(column, pattern)} function, which accepts full
 * Java regex syntax. The match is case-sensitive; prepend {@code (?i)} for
 * case-insensitive matching (e.g. {@code (?i)director.*port}).
 * Validate the pattern with {@link java.util.regex.Pattern#compile} before
 * calling this — an invalid pattern propagates as a DB error.
 */
public class SearchSpecification {

    private SearchSpecification() {}

    /**
     * Returns a Specification that ORs predicates across all given fields.
     *
     * @param query      the raw search term supplied by the caller
     * @param fields     which entity fields to search
     * @param mode       the matching strategy
     */
    public static <T> Specification<T> build(String query,
                                             List<String> fields,
                                             SearchMode mode) {
        return (root, cq, cb) -> {
            cq.distinct(true);   // guard against ManyToMany join duplicates

            List<Predicate> predicates = new ArrayList<>();
            for (String field : fields) {
                Predicate p = buildPredicate(root, cb, field, query, mode);
                if (p != null) predicates.add(p);
            }

            if (predicates.isEmpty()) return cb.disjunction();  // matches nothing
            return cb.or(predicates.toArray(new Predicate[0]));
        };
    }

    // ── Per-field predicate ───────────────────────────────────────────────────

    private static <T> Predicate buildPredicate(Root<T> root, CriteriaBuilder cb,
                                                 String field, String query,
                                                 SearchMode mode) {
        try {
            return switch (mode) {

                case CONTAINS -> {
                    String p = "%" + escapeLike(query.toLowerCase()) + "%";
                    yield cb.like(cb.lower(root.get(field)), p, '!');
                }
                case STARTS_WITH -> {
                    String p = escapeLike(query.toLowerCase()) + "%";
                    yield cb.like(cb.lower(root.get(field)), p, '!');
                }
                case ENDS_WITH -> {
                    String p = "%" + escapeLike(query.toLowerCase());
                    yield cb.like(cb.lower(root.get(field)), p, '!');
                }
                case EXACT -> cb.equal(cb.lower(root.get(field)), query.toLowerCase());

                case WILDCARD -> {
                    // * → any chars (%),  ? → one char (_).
                    // Literal %, _, ! are escaped first.
                    String p = wildcardToLike(query.toLowerCase());
                    yield cb.like(cb.lower(root.get(field)), p, '!');
                }
                case REGEX ->
                    // H2 REGEXP_LIKE uses Java regex syntax.
                    // We do NOT lowercase here — the user controls case via (?i).
                    cb.equal(
                        cb.function("REGEXP_LIKE", Boolean.class,
                            root.get(field),
                            cb.literal(query)),
                        Boolean.TRUE
                    );
            };
        } catch (IllegalArgumentException ignored) {
            // root.get(field) throws if field name doesn't exist on the entity —
            // shouldn't happen because the service validates fields, but be safe.
            return null;
        }
    }

    // ── LIKE pattern builders ─────────────────────────────────────────────────

    /**
     * Escapes SQL LIKE special characters using {@code !} as the escape char.
     * The result is safe to embed inside a LIKE pattern as a literal string.
     */
    static String escapeLike(String raw) {
        return raw
            .replace("!", "!!")   // escape char first
            .replace("%", "!%")
            .replace("_", "!_");
    }

    /**
     * Converts a user-facing wildcard pattern into a SQL LIKE pattern.
     *
     * <pre>
     *  user  *  →  SQL  %   (any sequence of characters)
     *  user  ?  →  SQL  _   (exactly one character)
     *  user  %  →  SQL  !%  (treated as a literal percent sign)
     *  user  _  →  SQL  !_  (treated as a literal underscore)
     *  user  !  →  SQL  !!  (treated as a literal exclamation mark)
     * </pre>
     */
    static String wildcardToLike(String raw) {
        StringBuilder sb = new StringBuilder(raw.length() + 8);
        for (char c : raw.toCharArray()) {
            switch (c) {
                case '!' -> sb.append("!!");   // escape char — must come first
                case '%' -> sb.append("!%");   // literal percent from user input
                case '_' -> sb.append("!_");   // literal underscore from user input
                case '*' -> sb.append('%');    // user wildcard → SQL any-chars
                case '?' -> sb.append('_');    // user wildcard → SQL one-char
                default  -> sb.append(c);
            }
        }
        return sb.toString();
    }
}
