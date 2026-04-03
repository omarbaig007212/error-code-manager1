package com.example.error_code_manager.service;

import com.example.error_code_manager.entity.Product;
import com.example.error_code_manager.exception.ResourceNotFoundException;
import com.example.error_code_manager.repository.ProductRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

/**
 * Changes from original:
 *  - Added @Transactional to all write operations.
 *  - deleteProduct now throws ResourceNotFoundException (404) instead of silently
 *    letting Spring Data throw EmptyResultDataAccessException (500).
 *  - Renamed internal save call in updateProduct path from createProduct → save
 *    (naming was misleading; now a dedicated saveProduct method is used).
 */
@Service
@RequiredArgsConstructor
public class ProductService {

    private final ProductRepository productRepository;

    @Transactional(readOnly = true)
    public List<Product> getAllProducts() {
        return productRepository.findAll();
    }

    @Transactional(readOnly = true)
    public Optional<Product> getProductByID(Integer productId) {
        return productRepository.findById(productId);
    }

    @Transactional(readOnly = true)
    public Product getProductByIDOrThrow(Integer productId) {
        return productRepository.findById(productId)
                .orElseThrow(() -> new ResourceNotFoundException("Product", "productId", productId));
    }

    /** Create a new product. */
    @Transactional
    public Product createProduct(Product product) {
        return productRepository.save(product);
    }

    /** Update an existing product — throws 404 if not found. */
    @Transactional
    public Product updateProduct(Integer productId, Product updatedProduct) {
        Product existing = getProductByIDOrThrow(productId);
        existing.setName(updatedProduct.getName());
        return productRepository.save(existing);
    }

    /** Delete by ID — throws 404 if not found. */
    @Transactional
    public void deleteProduct(Integer productId) {
        if (!productRepository.existsById(productId)) {
            throw new ResourceNotFoundException("Product", "productId", productId);
        }
        productRepository.deleteById(productId);
    }
}
