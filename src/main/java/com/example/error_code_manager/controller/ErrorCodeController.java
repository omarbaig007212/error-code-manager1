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

@RestController
@RequestMapping("/api/errorCodes")
@Tag(name = "Error Code", description = "Error code management APIs")
@RequiredArgsConstructor
public class ErrorCodeController {

    private final ErrorCodeService errorCodeService;

    @GetMapping
    @Operation(summary = "Get all error codes")
    public ResponseEntity<List<ErrorCode>> getAllErrorCodes() {
        return ResponseEntity.ok(errorCodeService.getAllErrorCodes());
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get error code by internal ID or errorCodeId")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Error code found"),
        @ApiResponse(responseCode = "404", description = "Error code not found")
    })
    public ResponseEntity<ErrorCode> getErrorCodeById(@PathVariable String id) {
        return ResponseEntity.ok(errorCodeService.getErrorCodeByIdOrThrow(id));
    }

    @GetMapping("/findByErrorCodeId/{errorCodeId}")
    @Operation(summary = "Get all error codes matching a business errorCodeId")
    public ResponseEntity<List<ErrorCode>> getErrorCodesByErrorCodeId(@PathVariable String errorCodeId) {
        return ResponseEntity.ok(errorCodeService.getAllByErrorCodeId(errorCodeId));
    }

    @GetMapping("/byConditionId")
    @Operation(summary = "Get error codes by condition ID")
    public ResponseEntity<List<ErrorCode>> getErrorCodesByConditionId(@RequestParam String conditionId) {
        return ResponseEntity.ok(errorCodeService.getErrorCodesByConditionId(conditionId));
    }

    @GetMapping("/byComponent")
    @Operation(summary = "Get error codes by component")
    public ResponseEntity<List<ErrorCode>> getErrorCodesByComponent(@RequestParam String component) {
        return ResponseEntity.ok(errorCodeService.getErrorCodesByComponent(component));
    }

    @GetMapping("/byVersionId/{versionId}")
    @Operation(summary = "Get error codes by version ID")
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
        return ResponseEntity.status(HttpStatus.CREATED).body(errorCodeService.createErrorCode(dto));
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
        return ResponseEntity.ok(errorCodeService.updateErrorCode(errorCodeId, dto));
    }

    @DeleteMapping("/{errorCodeId}")
    @Operation(summary = "Delete an error code")
    @ApiResponses({
        @ApiResponse(responseCode = "204", description = "Error code deleted"),
        @ApiResponse(responseCode = "404", description = "Error code not found")
    })
    public ResponseEntity<Void> deleteErrorCode(@PathVariable String errorCodeId) {
        errorCodeService.deleteErrorCode(errorCodeId);
        return ResponseEntity.noContent().build();
    }
}
