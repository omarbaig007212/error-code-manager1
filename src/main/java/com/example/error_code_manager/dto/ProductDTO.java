package com.example.error_code_manager.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * DTO for creating / updating a Product.
 * Added: @NotBlank validation so blank names are rejected with HTTP 400.
 */
@Data
public class ProductDTO {

    private Integer productId;

    @NotBlank(message = "Product name must not be blank")
    @Size(max = 255, message = "Product name must not exceed 255 characters")
    private String name;
}
