package com.example.error_code_manager.controller;

import com.example.error_code_manager.dto.ErrorCodeDTO;
import com.example.error_code_manager.dto.SearchResponseDTO;
import com.example.error_code_manager.exception.BadRequestException;
import com.example.error_code_manager.entity.ErrorCode;
import com.example.error_code_manager.service.ErrorCodeService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/errorCodes")
@Tag(name = "Error Code", description = "Error code management APIs")
@RequiredArgsConstructor
public class ErrorCodeController {

    private final ErrorCodeService errorCodeService;


    // ── Existing endpoints ────────────────────────────────────────────────────

    @GetMapping
    @Operation(summary = "Get all error codes")
    public ResponseEntity<List<ErrorCode>> getAllErrorCodes() {
        return ResponseEntity.ok(errorCodeService.getAllErrorCodes());
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get error code by internal ID or errorCodeId")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Found"),
        @ApiResponse(responseCode = "404", description = "Not found")
    })
    public ResponseEntity<ErrorCode> getErrorCodeById(@PathVariable String id) {
        return ResponseEntity.ok(errorCodeService.getErrorCodeByIdOrThrow(id));
    }

    @GetMapping("/findByErrorCodeId/{errorCodeId}")
    @Operation(summary = "Get all records matching a business errorCodeId (exact match)")
    public ResponseEntity<List<ErrorCode>> getErrorCodesByErrorCodeId(@PathVariable String errorCodeId) {
        return ResponseEntity.ok(errorCodeService.getAllByErrorCodeId(errorCodeId));
    }

    @GetMapping("/byConditionId")
    @Operation(summary = "Get error codes by condition ID (exact match)")
    public ResponseEntity<List<ErrorCode>> getErrorCodesByConditionId(@RequestParam String conditionId) {
        return ResponseEntity.ok(errorCodeService.getErrorCodesByConditionId(conditionId));
    }

    @GetMapping("/byComponent")
    @Operation(summary = "Get error codes by component (exact match)")
    public ResponseEntity<List<ErrorCode>> getErrorCodesByComponent(@RequestParam String component) {
        return ResponseEntity.ok(errorCodeService.getErrorCodesByComponent(component));
    }

    @GetMapping("/byVersionId/{versionId}")
    @Operation(summary = "Get error codes by version ID")
    public ResponseEntity<List<ErrorCode>> getErrorCodesByVersionId(@PathVariable Integer versionId) {
        return ResponseEntity.ok(errorCodeService.getErrorCodesByVersionId(versionId));
    }

    // ── Search ────────────────────────────────────────────────────────────────

    @GetMapping("/search")
    @Operation(
        summary = "Universal or field-scoped case-insensitive substring search",
        description = """
            Searches across all 22 text fields (universal) or a single field (scoped).

            **Universal** — omit `field` or leave it empty:
              Matches any error code where ANY of the text fields contain the query term.
              Example: GET /api/errorCodes/search?q=memory

            **Field-scoped** — provide `field`:
              Restricts the search to that field only.
              Example: GET /api/errorCodes/search?q=critical&field=severity

            **Searchable fields**: errorCodeId · conditionId · component · severity ·
            callhome · alertName · description · rca · correctiveAction · eventSource · alertType

            **Rules**:
            - Case-insensitive: 'critical', 'CRITICAL', 'Critical' all match.
            - Partial match: 'mem' matches 'Memory usage exceeded'.
            - Special chars `%`, `_`, `!` in the query are treated as literals,
              not as SQL wildcards.
            - All matching results are returned.

            **Known limitations**:
            - Some records contain OCR artefacts (e.g. 'DIRECTO R' instead of
              'DIRECTOR'). Searching 'DIRECTOR' will NOT find 'DIRECTO R' —
              this is a data-quality issue, not a search bug.
            - Search covers ErrorCode's own fields only. There is no free-text
              search on version numbers or product names; use the version/product
              endpoints for those lookups.
            - Unicode edge cases: LOWER() is ASCII-aware in H2. Characters like
              the Turkish dotted-I ('İ') may not fold correctly.
            """
    )
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Search completed (may return empty results)"),
        @ApiResponse(responseCode = "400", description = "Blank query, query too long, or unknown field name")
    })
    public ResponseEntity<SearchResponseDTO> search(

        @Parameter(description = "Search term (1–500 characters)", required = true)
        @RequestParam String q,

        @Parameter(description = "Field to search; omit for universal search across all fields. " +
                   "Valid values: errorCodeId, conditionId, component, severity, callhome, " +
                   "alertName, description, rca, correctiveAction, eventSource, alertType")
        @RequestParam(required = false) String field

    ) {
        // ── Validate q ──
        if (q == null || q.isBlank()) {
            throw new BadRequestException("Search query 'q' must not be blank.");
        }
        if (q.length() > 500) {
            throw new BadRequestException(
                    "Search query exceeds 500 characters. Please be more specific.");
        }

        // ── Validate field ──
        if (field != null && !field.isBlank() && !errorCodeService.isValidField(field)) {
            throw new BadRequestException(
                    "Unknown field '" + field + "'. Valid fields: " +
                    String.join(", ", ErrorCodeService.SEARCHABLE_FIELDS.stream().sorted().toList()));
        }

        return ResponseEntity.ok(errorCodeService.search(q.trim(), field));
    }

    // ── Write operations ──────────────────────────────────────────────────────

    @PostMapping
    @Operation(summary = "Create a new error code")
    @ApiResponses({
        @ApiResponse(responseCode = "201", description = "Created"),
        @ApiResponse(responseCode = "400", description = "Validation error")
    })
    public ResponseEntity<ErrorCode> createErrorCode(@Valid @RequestBody ErrorCodeDTO dto) {
        return ResponseEntity.status(HttpStatus.CREATED).body(errorCodeService.createErrorCode(dto));
    }

    @PutMapping("/{errorCodeId}")
    @Operation(summary = "Update an error code")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Updated"),
        @ApiResponse(responseCode = "404", description = "Not found"),
        @ApiResponse(responseCode = "400", description = "Validation error")
    })
    public ResponseEntity<ErrorCode> updateErrorCode(
            @PathVariable String errorCodeId,
            @Valid @RequestBody ErrorCodeDTO dto) {
        return ResponseEntity.ok(errorCodeService.updateErrorCode(errorCodeId, dto));
    }

    @DeleteMapping("/{errorCodeId}")
    @Operation(summary = "Delete an error code")
    @ApiResponses({
        @ApiResponse(responseCode = "204", description = "Deleted"),
        @ApiResponse(responseCode = "404", description = "Not found")
    })
    public ResponseEntity<Void> deleteErrorCode(@PathVariable String errorCodeId) {
        errorCodeService.deleteErrorCode(errorCodeId);
        return ResponseEntity.noContent().build();
    }
}
