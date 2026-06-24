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

import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/search")
@Tag(name = "Universal Search", description = "Search across all entity types with multiple matching modes")
@RequiredArgsConstructor
public class SearchController {

    private final UniversalSearchService searchService;

    /** Enum-filter fields that can be passed as comma-separated values */
    private static final List<String> ENUM_FILTER_FIELDS = List.of(
        "severity", "callhome", "obsoleteEvent", "defaultEvent", "eventSource", "alertType"
    );

    @GetMapping
    @Operation(
        summary = "Universal search across all entities and all fields",
        description = """
            Searches ErrorCodes, Products, and Versions with six matching modes.

            **Enum filters** — pass comma-separated values to narrow by field:
            - `severity`     — CRITICAL, ERROR, WARNING, INFO
            - `callhome`     — YES, NO
            - `obsoleteEvent`— YES, NO
            - `defaultEvent` — TRUE, FALSE
            - `eventSource`  — CLUSTER, DIRECTOR, SYSTEM
            - `alertType`    — Operational, Alarm

            **Modes**
            | mode        | behaviour |
            |-------------|-----------|
            | `CONTAINS`  | term appears anywhere in the field (default) |
            | `STARTS_WITH` | field begins with the term |
            | `ENDS_WITH` | field ends with the term |
            | `EXACT`     | field equals the term exactly (case-insensitive) |
            | `WILDCARD`  | `*` = any chars, `?` = one char; `%` and `_` are literals |
            | `REGEX`     | full Java regex; case-sensitive unless you add `(?i)` |
            """
    )
    public ResponseEntity<UniversalSearchResultDTO> search(

        @Parameter(description = "Search term (1–1000 characters). For REGEX mode: Java regex syntax.", required = true)
        @RequestParam String q,

        @Parameter(description = "Matching mode. Default: CONTAINS. Values: CONTAINS, STARTS_WITH, ENDS_WITH, EXACT, WILDCARD, REGEX")
        @RequestParam(required = false, defaultValue = "CONTAINS") String mode,

        @Parameter(description = "Entity type to search. Omit for all. Values: errorCode, product, version")
        @RequestParam(required = false) String type,

        @Parameter(description = "Field to search within the type(s). Omit to search all fields.")
        @RequestParam(required = false) String field,

        // Enum filters — each accepts one or more comma-separated values
        @Parameter(description = "Filter by severity: CRITICAL, ERROR, WARNING, INFO (comma-separated)")
        @RequestParam(required = false) String severity,

        @Parameter(description = "Filter by callhome: YES, NO (comma-separated)")
        @RequestParam(required = false) String callhome,

        @Parameter(description = "Filter by obsoleteEvent: YES, NO (comma-separated)")
        @RequestParam(required = false) String obsoleteEvent,

        @Parameter(description = "Filter by defaultEvent: TRUE, FALSE (comma-separated)")
        @RequestParam(required = false) String defaultEvent,

        @Parameter(description = "Filter by eventSource: CLUSTER, DIRECTOR, SYSTEM (comma-separated)")
        @RequestParam(required = false) String eventSource,

        @Parameter(description = "Filter by alertType: Operational, Alarm (comma-separated)")
        @RequestParam(required = false) String alertType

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

        // ── Build enum filter map ──
        Map<String, List<String>> enumFilters = new HashMap<>();
        addEnumFilter(enumFilters, "severity",      severity);
        addEnumFilter(enumFilters, "callhome",       callhome);
        addEnumFilter(enumFilters, "obsoleteEvent",  obsoleteEvent);
        addEnumFilter(enumFilters, "defaultEvent",   defaultEvent);
        addEnumFilter(enumFilters, "eventSource",    eventSource);
        addEnumFilter(enumFilters, "alertType",      alertType);

        // ── Normalise empties ──
        String effectiveType  = (type  != null && type.isBlank())  ? null : type;
        String effectiveField = (field != null && field.isBlank()) ? null : field;

        return ResponseEntity.ok(
            searchService.search(q.trim(), searchMode, effectiveType, effectiveField, enumFilters)
        );
    }

    private void addEnumFilter(Map<String, List<String>> map, String key, String value) {
        if (value != null && !value.isBlank()) {
            List<String> vals = Arrays.stream(value.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .toList();
            if (!vals.isEmpty()) map.put(key, vals);
        }
    }
}
