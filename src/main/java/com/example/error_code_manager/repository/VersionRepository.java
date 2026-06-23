package com.example.error_code_manager.repository;

import com.example.error_code_manager.entity.Product;
import com.example.error_code_manager.entity.Version;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface VersionRepository extends JpaRepository<Version, Integer>,
        JpaSpecificationExecutor<Version> {

    List<Version> findByProduct(Product product);

    // Eagerly fetch the lazy errorCodes collection in one query to avoid N+1
    // selects when this list is serialized.
    @EntityGraph(attributePaths = {"errorCodes"})
    List<Version> findByProductProductId(Integer productId);
}
