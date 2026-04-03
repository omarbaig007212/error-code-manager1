package com.example.error_code_manager.controller;

import com.example.error_code_manager.dto.ErrorCodeDTO;
import com.example.error_code_manager.entity.ErrorCode;
import com.example.error_code_manager.service.ErrorCodeService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * Changes from original:
 *  - Removed local @ExceptionHandler(IllegalArgumentException.class) — now handled globally.
 *  - Added @Valid on all @RequestBody parameters.
 *  - updateErrorCode now calls errorCodeService.saveErrorCode() instead of createErrorCode()
 *    (which was confusing naming for an update path).
 *  - updateErrorCode and deleteErrorCode return proper 404 JSON via OrThrow service helpers.
 *  - Removed manual Optional boilerplate from getErrorCodeById.
 */
@RestController
@RequestMapping("/api/errorCodes")
@Tag(name = "Error Code", description = "Error code management APIs")
@RequiredArgsConstructor
public class ErrorCodeController {

    private final ErrorCodeService errorCodeService;

    @GetMapping
    @Operation(summary = "Get all error codes")
    @ApiResponses(@ApiResponse(responseCode = "200", description = "Successfully retrieved error codes"))
    public ResponseEntity<List<ErrorCode>> getAllErrorCodes() {
        return ResponseEntity.ok(errorCodeService.getAllErrorCodes());
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get error code by ID or errorCodeId")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Error code found"),
        @ApiResponse(responseCode = "404", description = "Error code not found")
    })
    public ResponseEntity<ErrorCode> getErrorCodeById(@PathVariable String id) {
        return ResponseEntity.ok(errorCodeService.getErrorCodeByIdOrThrow(id));
    }

    @GetMapping("/findByErrorCodeId/{errorCodeId}")
    @Operation(summary = "Get all error codes by errorCodeId")
    @ApiResponses(@ApiResponse(responseCode = "200", description = "Successfully retrieved error codes"))
    public ResponseEntity<List<ErrorCode>> getErrorCodesByErrorCodeId(@PathVariable String errorCodeId) {
        return ResponseEntity.ok(errorCodeService.getAllByErrorCodeId(errorCodeId));
    }

    @GetMapping("/byConditionId")
    @Operation(summary = "Get error codes by condition ID")
    @ApiResponses(@ApiResponse(responseCode = "200", description = "Successfully retrieved error codes"))
    public ResponseEntity<List<ErrorCode>> getErrorCodesByConditionId(@RequestParam String conditionId) {
        return ResponseEntity.ok(errorCodeService.getErrorCodesByConditionId(conditionId));
    }

    @GetMapping("/byComponent")
    @Operation(summary = "Get error codes by component")
    @ApiResponses(@ApiResponse(responseCode = "200", description = "Successfully retrieved error codes"))
    public ResponseEntity<List<ErrorCode>> getErrorCodesByComponent(@RequestParam String component) {
        return ResponseEntity.ok(errorCodeService.getErrorCodesByComponent(component));
    }

    @GetMapping("/byVersionId/{versionId}")
    @Operation(summary = "Get error codes by version ID")
    @ApiResponses(@ApiResponse(responseCode = "200", description = "Successfully retrieved error codes"))
    public ResponseEntity<List<ErrorCode>> getErrorCodesByVersionId(@PathVariable Integer versionId) {
        return ResponseEntity.ok(errorCodeService.getErrorCodesByVersionId(versionId));
    }

    @PostMapping
    @Operation(summary = "Create a new error code")
    @ApiResponses({
        @ApiResponse(responseCode = "201", description = "Error code created"),
        @ApiResponse(responseCode = "400", description = "Validation error")
    })
    public ResponseEntity<ErrorCode> createErrorCode(@Valid @RequestBody ErrorCodeDTO dto) {
        ErrorCode errorCode = mapDtoToEntity(new ErrorCode(), dto);
        return ResponseEntity.status(HttpStatus.CREATED).body(errorCodeService.createErrorCode(errorCode));
    }

    @PutMapping("/{errorCodeId}")
    @Operation(summary = "Update an error code")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Error code updated"),
        @ApiResponse(responseCode = "404", description = "Error code not found"),
        @ApiResponse(responseCode = "400", description = "Validation error")
    })
    public ResponseEntity<ErrorCode> updateErrorCode(
            @PathVariable String errorCodeId,
            @Valid @RequestBody ErrorCodeDTO dto) {

        // Fetch existing — throws 404 if absent
        ErrorCode existing = errorCodeService.getErrorCodeByIdOrThrow(errorCodeId);
        mapDtoToEntity(existing, dto);
        // Use saveErrorCode (not createErrorCode) to make the intent clear
        return ResponseEntity.ok(errorCodeService.saveErrorCode(existing));
    }

    @DeleteMapping("/{errorCodeId}")
    @Operation(summary = "Delete an error code")
    @ApiResponses({
        @ApiResponse(responseCode = "204", description = "Error code deleted"),
        @ApiResponse(responseCode = "404", description = "Error code not found")
    })
    public ResponseEntity<Void> deleteErrorCode(@PathVariable String errorCodeId) {
        errorCodeService.deleteErrorCode(errorCodeId);   // throws 404 if not found
        return ResponseEntity.noContent().build();
    }

    // -------------------------------------------------------------------------
    // Private helpers
    // -------------------------------------------------------------------------

    /** Maps all fields from DTO → entity (used for both create and update). */
    private ErrorCode mapDtoToEntity(ErrorCode target, ErrorCodeDTO dto) {
        target.setErrorCodeId(dto.getErrorCodeId());
        target.setConditionId(dto.getConditionId());
        target.setComponent(dto.getComponent());
        target.setSeverity(dto.getSeverity());
        target.setCallhome(dto.getCallhome());
        target.setAlertName(dto.getAlertName());
        target.setDescription(dto.getDescription());
        target.setRca(dto.getRca());
        target.setCorrectiveAction(dto.getCorrectiveAction());
        target.setEventSource(dto.getEventSource());
        target.setAlertType(dto.getAlertType());
        return target;
    }
}
