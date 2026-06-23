package com.example.error_code_manager.dto;

import com.example.error_code_manager.entity.ErrorCode;
import com.example.error_code_manager.entity.Product;
import com.example.error_code_manager.entity.Version;
import lombok.AllArgsConstructor;
import lombok.Data;

import java.util.List;

/**
 * Response body for GET /api/search.
 *
 * Results are grouped by entity type so the caller can render each section
 * independently. The {@code breakdown} object shows how many records matched
 * in total (before any per-type limit was applied), so the UI can show
 * "14 error codes, 0 products, 2 versions (limit applied)" even when the
 * results list is truncated.
 */
@Data
@AllArgsConstructor
public class UniversalSearchResultDTO {

    /** The raw search term that was submitted. */
    private String query;

    /** Which matching strategy was used (CONTAINS, REGEX, etc.). */
    private String mode;

    /**
     * Which entity type was searched, or {@code null} if all types were searched.
     * Values: "errorCode", "product", "version".
     */
    private String type;

    /**
     * Which field was searched, or {@code null} if all fields within the type(s)
     * were searched.
     */
    private String field;

    /** Counts of matched records per type (before limit is applied). */
    private Breakdown breakdown;

    /**
     * True if any entity-type result list was truncated to the requested limit.
     * If true, narrow the query or increase the limit to see all matches.
     */
    private boolean limitApplied;

    private List<ErrorCode> errorCodes;
    private List<Product>   products;
    private List<Version>   versions;

    // ── Nested summary ────────────────────────────────────────────────────────

    @Data
    @AllArgsConstructor
    public static class Breakdown {
        private int errorCodes;
        private int products;
        private int versions;
        private int total;
    }
}
