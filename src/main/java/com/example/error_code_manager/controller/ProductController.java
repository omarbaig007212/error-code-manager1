package com.example.error_code_manager.controller;

import com.example.error_code_manager.dto.ProductDTO;
import com.example.error_code_manager.entity.Product;
import com.example.error_code_manager.exception.ResourceNotFoundException;
import com.example.error_code_manager.service.ProductService;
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
 *  - Removed local @ExceptionHandler — handled by GlobalExceptionHandler.
 *  - Added @Valid on @RequestBody so DTO validation constraints are enforced.
 *  - updateProduct now delegates to service.updateProduct() instead of calling createProduct().
 *  - deleteProduct returns 404 JSON error when product doesn't exist (via service throw).
 *  - Added @RequiredArgsConstructor (Lombok) to replace manual constructor.
 */
@RestController
@RequestMapping("/api/products")
@Tag(name = "Product", description = "Product management APIs")
@RequiredArgsConstructor
public class ProductController {

    private final ProductService productService;

    @GetMapping
    @Operation(summary = "Get all products")
    @ApiResponses(@ApiResponse(responseCode = "200", description = "Successfully retrieved products"))
    public ResponseEntity<List<Product>> getAllProducts() {
        return ResponseEntity.ok(productService.getAllProducts());
    }

    @GetMapping("/{productId}")
    @Operation(summary = "Get product by ID")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Product found"),
        @ApiResponse(responseCode = "404", description = "Product not found")
    })
    public ResponseEntity<Product> getProductById(@PathVariable Integer productId) {
        Product product = productService.getProductByIDOrThrow(productId);
        return ResponseEntity.ok(product);
    }

    @PostMapping
    @Operation(summary = "Create a new product")
    @ApiResponses({
        @ApiResponse(responseCode = "201", description = "Product created"),
        @ApiResponse(responseCode = "400", description = "Validation error")
    })
    public ResponseEntity<Product> createProduct(@Valid @RequestBody ProductDTO productDTO) {
        Product product = new Product();
        product.setName(productDTO.getName());
        return ResponseEntity.status(HttpStatus.CREATED).body(productService.createProduct(product));
    }

    @PutMapping("/{productId}")
    @Operation(summary = "Update a product")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Product updated"),
        @ApiResponse(responseCode = "404", description = "Product not found"),
        @ApiResponse(responseCode = "400", description = "Validation error")
    })
    public ResponseEntity<Product> updateProduct(
            @PathVariable Integer productId,
            @Valid @RequestBody ProductDTO productDTO) {
        Product template = new Product();
        template.setName(productDTO.getName());
        // Delegates to service which fetches, updates, and saves — throws 404 if absent
        return ResponseEntity.ok(productService.updateProduct(productId, template));
    }

    @DeleteMapping("/{productId}")
    @Operation(summary = "Delete a product")
    @ApiResponses({
        @ApiResponse(responseCode = "204", description = "Product deleted"),
        @ApiResponse(responseCode = "404", description = "Product not found")
    })
    public ResponseEntity<Void> deleteProduct(@PathVariable Integer productId) {
        productService.deleteProduct(productId);   // throws 404 if not found
        return ResponseEntity.noContent().build();
    }
}
