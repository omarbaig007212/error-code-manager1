package com.example.error_code_manager.controller;

import com.example.error_code_manager.dto.VersionDTO;
import com.example.error_code_manager.entity.ErrorCode;
import com.example.error_code_manager.entity.Product;
import com.example.error_code_manager.entity.Version;
import com.example.error_code_manager.service.ErrorCodeService;
import com.example.error_code_manager.service.ProductService;
import com.example.error_code_manager.service.VersionService;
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
 *  - Added @Valid on all @RequestBody parameters.
 *  - updateVersion no longer calls createVersion() for saves — uses saveVersion().
 *  - addErrorCodeToVersion / removeErrorCodeFromVersion now use *OrThrow helpers,
 *    returning proper 404 JSON when either entity is missing instead of a silent 404.
 *  - deleteVersion returns 404 JSON when version doesn't exist.
 *  - Removed Optional boilerplate — replaced with OrThrow service calls.
 */
@RestController
@RequestMapping("/api/versions")
@Tag(name = "Version", description = "Version management APIs")
@RequiredArgsConstructor
public class VersionController {

    private final VersionService versionService;
    private final ProductService productService;
    private final ErrorCodeService errorCodeService;

    @GetMapping
    @Operation(summary = "Get all versions")
    @ApiResponses(@ApiResponse(responseCode = "200", description = "Successfully retrieved versions"))
    public ResponseEntity<List<Version>> getAllVersions() {
        return ResponseEntity.ok(versionService.getAllVersions());
    }

    @GetMapping("/{versionId}")
    @Operation(summary = "Get version by ID")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Version found"),
        @ApiResponse(responseCode = "404", description = "Version not found")
    })
    public ResponseEntity<Version> getVersionById(@PathVariable Integer versionId) {
        return ResponseEntity.ok(versionService.getVersionByIdOrThrow(versionId));
    }

    @GetMapping("/product/{productId}")
    @Operation(summary = "Get versions by product ID")
    @ApiResponses(@ApiResponse(responseCode = "200", description = "Successfully retrieved versions"))
    public ResponseEntity<List<Version>> getVersionsByProductId(@PathVariable Integer productId) {
        // Validate that the product exists first
        productService.getProductByIDOrThrow(productId);
        return ResponseEntity.ok(versionService.getVersionsByProductId(productId));
    }

    @PostMapping
    @Operation(summary = "Create a new version")
    @ApiResponses({
        @ApiResponse(responseCode = "201", description = "Version created"),
        @ApiResponse(responseCode = "404", description = "Product not found"),
        @ApiResponse(responseCode = "400", description = "Validation error")
    })
    public ResponseEntity<Version> createVersion(@Valid @RequestBody VersionDTO versionDTO) {
        Product product = productService.getProductByIDOrThrow(versionDTO.getProductId());
        Version version = new Version();
        version.setVersionNumber(versionDTO.getVersionNumber());
        version.setProduct(product);
        return ResponseEntity.status(HttpStatus.CREATED).body(versionService.createVersion(version));
    }

    @PutMapping("/{versionId}")
    @Operation(summary = "Update a version")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Version updated"),
        @ApiResponse(responseCode = "404", description = "Version or Product not found"),
        @ApiResponse(responseCode = "400", description = "Validation error")
    })
    public ResponseEntity<Version> updateVersion(
            @PathVariable Integer versionId,
            @Valid @RequestBody VersionDTO versionDTO) {

        Version existing = versionService.getVersionByIdOrThrow(versionId);
        existing.setVersionNumber(versionDTO.getVersionNumber());

        if (versionDTO.getProductId() != null) {
            Product product = productService.getProductByIDOrThrow(versionDTO.getProductId());
            existing.setProduct(product);
        }

        return ResponseEntity.ok(versionService.saveVersion(existing));
    }

    @PostMapping("/{versionId}/errorCodes/{errorCodeId}")
    @Operation(summary = "Associate an error code with a version")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Error code associated"),
        @ApiResponse(responseCode = "404", description = "Version or ErrorCode not found")
    })
    public ResponseEntity<Version> addErrorCodeToVersion(
            @PathVariable Integer versionId,
            @PathVariable String errorCodeId) {

        Version version = versionService.getVersionByIdOrThrow(versionId);
        ErrorCode errorCode = errorCodeService.getErrorCodeByIdOrThrow(errorCodeId);
        version.addErrorCode(errorCode);
        return ResponseEntity.ok(versionService.saveVersion(version));
    }

    @DeleteMapping("/{versionId}/errorCodes/{errorCodeId}")
    @Operation(summary = "Remove an error code from a version")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Error code removed"),
        @ApiResponse(responseCode = "404", description = "Version or ErrorCode not found")
    })
    public ResponseEntity<Version> removeErrorCodeFromVersion(
            @PathVariable Integer versionId,
            @PathVariable String errorCodeId) {

        Version version = versionService.getVersionByIdOrThrow(versionId);
        ErrorCode errorCode = errorCodeService.getErrorCodeByIdOrThrow(errorCodeId);
        version.removeErrorCode(errorCode);
        return ResponseEntity.ok(versionService.saveVersion(version));
    }

    @DeleteMapping("/{versionId}")
    @Operation(summary = "Delete a version")
    @ApiResponses({
        @ApiResponse(responseCode = "204", description = "Version deleted"),
        @ApiResponse(responseCode = "404", description = "Version not found")
    })
    public ResponseEntity<Void> deleteVersion(@PathVariable Integer versionId) {
        versionService.deleteVersion(versionId);   // throws 404 if not found
        return ResponseEntity.noContent().build();
    }
}
