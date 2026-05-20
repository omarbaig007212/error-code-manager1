package com.example.error_code_manager.repository;

import com.example.error_code_manager.entity.ErrorCode;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ErrorCodeRepository extends JpaRepository<ErrorCode, Integer> {

    // Used for fallback lookup when id is not numeric
    Optional<ErrorCode> findFirstByErrorCodeId(String errorCodeId);

    // Returns all records with this business ID (duplicates across versions are expected)
    List<ErrorCode> findAllByErrorCodeId(String errorCodeId);

    List<ErrorCode> findByConditionId(String conditionId);

    List<ErrorCode> findByComponent(String component);

    // Queries through the ManyToMany join table
    List<ErrorCode> findByVersionsVersionId(Integer versionId);
}
