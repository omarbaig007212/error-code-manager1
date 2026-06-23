package com.example.error_code_manager.dto;

import com.example.error_code_manager.entity.ErrorCode;
import lombok.AllArgsConstructor;
import lombok.Data;

import java.util.List;

/**
 * Wrapper for search results returned from GET /api/errorCodes/search.
 *
 * The metadata fields let the caller understand exactly what the query did:
 *   - query       : the raw search term that was submitted
 *   - field       : which field was searched, or null if all fields (universal)
 *   - totalResults: how many records matched (before any limit was applied)
 *   - limitApplied: always false — all matching results are returned with no cap
 *   - results     : the actual matching ErrorCode records
 */
@Data
@AllArgsConstructor
public class SearchResponseDTO {

    private String query;
    private String field;        // null → universal search
    private int    totalResults;
    /** Always false — no limit is applied; all results are returned. */
    private boolean limitApplied;
    private List<ErrorCode> results;
}
