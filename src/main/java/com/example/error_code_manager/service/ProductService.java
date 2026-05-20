package com.example.error_code_manager.service;

import com.example.error_code_manager.entity.Product;
import com.example.error_code_manager.exception.ResourceNotFoundException;
import com.example.error_code_manager.repository.ProductRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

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

    @Transactional
    public Product createProduct(Product product) {
        if (productRepository.existsByNameIgnoreCase(product.getName())) {
            throw new IllegalArgumentException(
                    "A product named '" + product.getName() + "' already exists.");
        }
        return productRepository.save(product);
    }

    @Transactional
    public Product updateProduct(Integer productId, Product updatedProduct) {
        Product existing = getProductByIDOrThrow(productId);
        existing.setName(updatedProduct.getName());
        return productRepository.save(existing);
    }

    @Transactional
    public void deleteProduct(Integer productId) {
        if (!productRepository.existsById(productId)) {
            throw new ResourceNotFoundException("Product", "productId", productId);
        }
        productRepository.deleteById(productId);
    }
}
