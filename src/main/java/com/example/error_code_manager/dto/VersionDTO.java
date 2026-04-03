package com.example.error_code_manager.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * DTO for creating / updating a Version.
 * Added: @NotBlank and @NotNull validation.
 */
@Data
public class VersionDTO {

    private Integer versionId;

    @NotBlank(message = "Version number must not be blank")
    @Size(max = 100, message = "Version number must not exceed 100 characters")
    private String versionNumber;

    @NotNull(message = "Product ID must not be null")
    private Integer productId;
}
