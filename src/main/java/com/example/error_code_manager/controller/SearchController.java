package com.example.error_code_manager.controller;

import com.example.error_code_manager.dto.UniversalSearchResultDTO;
import com.example.error_code_manager.exception.BadRequestException;
import com.example.error_code_manager.search.SearchMode;
import com.example.error_code_manager.service.UniversalSearchService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/search")
@Tag(name = "Universal Search", description = "Search across all entity types with multiple matching modes")
@RequiredArgsConstructor
public class SearchController {

    private final UniversalSearchService searchService;


    @GetMapping
    @Operation(
        summary = "Universal search across all entities and all fields",
        description = """
            Searches ErrorCodes, Products, and Versions with six matching modes.

            **Modes**
            | mode        | behaviour |
            |-------------|-----------|
            | `CONTAINS`  | term appears anywhere in the field (default) |
            | `STARTS_WITH` | field begins with the term |
            | `ENDS_WITH` | field ends with the term |
            | `EXACT`     | field equals the term exactly (case-insensitive) |
            | `WILDCARD`  | `*` = any chars, `?` = one char; `%` and `_` are literals |
            | `REGEX`     | full Java regex; case-sensitive unless you add `(?i)` |

            **Type filter** (`type`) — omit to search all entity types:
            - `errorCode` — 11 text fields
            - `product` — name
            - `version` — versionNumber

            **Field filter** (`field`) — omit to search all fields within the type(s).
            When used without `type`, only entity types that have that field are searched.

            **All modes are case-insensitive except REGEX.**
            For case-insensitive regex, prepend `(?i)`: `(?i)director.*port`

            **Wildcard examples**
            - `v7*` — any code starting with v7
            - `v7?.0*` — v70.0…, v71.0…, etc.
            - `*memory*` — same as CONTAINS "memory"
            - `director?` — exactly one char after "director"

            **Regex examples**
            - `v7[01]-\\\\d+` — matches v70-NNN or v71-NNN (case-sensitive)
            - `(?i)crit(ical)?` — matches CRITICAL, Critical, CRIT, Crit, etc.
            - `^DIRECTOR$` — exact match for DIRECTOR only

            **Known limitations**
            - Some records contain OCR artefacts (`DIRECTO R` instead of `DIRECTOR`).
              These are data quality issues; the search cannot bridge broken words.
            - REGEX uses H2's `REGEXP_LIKE`, which uses Java regex syntax.
            - Search is on entity's own text fields only — version number of an error
              code's associated version is not searched (use `type=version` for that).
            - Unicode case folding is ASCII-only in H2; non-ASCII chars may not
              fold correctly in case-insensitive modes.
            """
    )
    public ResponseEntity<UniversalSearchResultDTO> search(

        @Parameter(description = "Search term (1–1000 characters). For REGEX mode: Java regex syntax.", required = true)
        @RequestParam String q,

        @Parameter(description = "Matching mode. Default: CONTAINS. Values: CONTAINS, STARTS_WITH, ENDS_WITH, EXACT, WILDCARD, REGEX")
        @RequestParam(required = false, defaultValue = "CONTAINS") String mode,

        @Parameter(description = "Entity type to search. Omit for all. Values: errorCode, product, version")
        @RequestParam(required = false) String type,

        @Parameter(description = "Field to search within the type(s). Omit to search all fields. " +
                   "ErrorCode: errorCodeId, conditionId, component, severity, callhome, alertName, " +
                   "description, rca, correctiveAction, eventSource, alertType. " +
                   "Product: name. Version: versionNumber.")
        @RequestParam(required = false) String field

    ) {
        // ── Validate q ──
        if (q == null || q.isBlank()) {
            throw new BadRequestException("Search term 'q' must not be blank.");
        }
        if (q.length() > 1000) {
            throw new BadRequestException("Search term exceeds 1000 characters.");
        }

        // ── Validate mode ──
        SearchMode searchMode;
        try {
            searchMode = SearchMode.valueOf(mode.toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new BadRequestException(
                "Unknown mode '" + mode + "'. Valid values: " +
                java.util.Arrays.toString(SearchMode.values()));
        }

        // ── Validate type ──
        if (type != null && !type.isBlank()
                && !UniversalSearchService.VALID_TYPES.contains(type)) {
            throw new BadRequestException(
                "Unknown type '" + type + "'. Valid values: " +
                UniversalSearchService.VALID_TYPES);
        }

        // ── Normalise empties ──
        String effectiveType  = (type  != null && type.isBlank())  ? null : type;
        String effectiveField = (field != null && field.isBlank()) ? null : field;

        return ResponseEntity.ok(
            searchService.search(q.trim(), searchMode, effectiveType, effectiveField)
        );
    }
}
