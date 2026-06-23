package com.example.error_code_manager.repository;

import com.example.error_code_manager.entity.ErrorCode;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ErrorCodeRepository extends JpaRepository<ErrorCode, Integer>,
        JpaSpecificationExecutor<ErrorCode> {

    // ── Exact / existing lookups ──────────────────────────────────────────────
    Optional<ErrorCode> findFirstByErrorCodeId(String errorCodeId);
    List<ErrorCode> findAllByErrorCodeId(String errorCodeId);
    List<ErrorCode> findByConditionId(String conditionId);
    List<ErrorCode> findByComponent(String component);
    List<ErrorCode> findByVersionsVersionId(Integer versionId);

    // ── Universal search (all fields, LIKE with ESCAPE '!') ──────────────────
    @Query("SELECT DISTINCT e FROM ErrorCode e WHERE " +
           "LOWER(e.errorCodeId)           LIKE :pattern ESCAPE '!' OR " +
           "LOWER(e.conditionId)           LIKE :pattern ESCAPE '!' OR " +
           "LOWER(e.eventCode)             LIKE :pattern ESCAPE '!' OR " +
           "LOWER(e.component)             LIKE :pattern ESCAPE '!' OR " +
           "LOWER(e.severity)              LIKE :pattern ESCAPE '!' OR " +
           "LOWER(e.callhome)              LIKE :pattern ESCAPE '!' OR " +
           "LOWER(e.eventSource)           LIKE :pattern ESCAPE '!' OR " +
           "LOWER(e.alertType)             LIKE :pattern ESCAPE '!' OR " +
           "LOWER(e.obsoleteEvent)         LIKE :pattern ESCAPE '!' OR " +
           "LOWER(e.defaultEvent)          LIKE :pattern ESCAPE '!' OR " +
           "LOWER(e.resendTimeout)         LIKE :pattern ESCAPE '!' OR " +
           "LOWER(e.thresholdCount)        LIKE :pattern ESCAPE '!' OR " +
           "LOWER(e.thresholdInterval)     LIKE :pattern ESCAPE '!' OR " +
           "LOWER(e.alertName)             LIKE :pattern ESCAPE '!' OR " +
           "LOWER(e.description)           LIKE :pattern ESCAPE '!' OR " +
           "LOWER(e.internalDescription)   LIKE :pattern ESCAPE '!' OR " +
           "LOWER(e.formatString)          LIKE :pattern ESCAPE '!' OR " +
           "LOWER(e.arguments)             LIKE :pattern ESCAPE '!' OR " +
           "LOWER(e.rca)                   LIKE :pattern ESCAPE '!' OR " +
           "LOWER(e.internalRca)           LIKE :pattern ESCAPE '!' OR " +
           "LOWER(e.correctiveAction)      LIKE :pattern ESCAPE '!' OR " +
           "LOWER(e.internalRemedy)        LIKE :pattern ESCAPE '!'")
    List<ErrorCode> searchAllFields(@Param("pattern") String pattern);

    // ── Field-scoped search (Spring Data derives LOWER/LIKE automatically) ────
    // Core
    List<ErrorCode> findByErrorCodeIdContainingIgnoreCase(String q);
    List<ErrorCode> findByConditionIdContainingIgnoreCase(String q);
    List<ErrorCode> findByEventCodeContainingIgnoreCase(String q);
    // Classification
    List<ErrorCode> findByComponentContainingIgnoreCase(String q);
    List<ErrorCode> findBySeverityContainingIgnoreCase(String q);
    List<ErrorCode> findByCallhomeContainingIgnoreCase(String q);
    List<ErrorCode> findByEventSourceContainingIgnoreCase(String q);
    List<ErrorCode> findByAlertTypeContainingIgnoreCase(String q);
    List<ErrorCode> findByObsoleteEventContainingIgnoreCase(String q);
    List<ErrorCode> findByDefaultEventContainingIgnoreCase(String q);
    // Timing
    List<ErrorCode> findByResendTimeoutContainingIgnoreCase(String q);
    List<ErrorCode> findByThresholdCountContainingIgnoreCase(String q);
    List<ErrorCode> findByThresholdIntervalContainingIgnoreCase(String q);
    // Content
    List<ErrorCode> findByAlertNameContainingIgnoreCase(String q);
    List<ErrorCode> findByDescriptionContainingIgnoreCase(String q);
    List<ErrorCode> findByInternalDescriptionContainingIgnoreCase(String q);
    List<ErrorCode> findByFormatStringContainingIgnoreCase(String q);
    List<ErrorCode> findByArgumentsContainingIgnoreCase(String q);
    // Resolution
    List<ErrorCode> findByRcaContainingIgnoreCase(String q);
    List<ErrorCode> findByInternalRcaContainingIgnoreCase(String q);
    List<ErrorCode> findByCorrectiveActionContainingIgnoreCase(String q);
    List<ErrorCode> findByInternalRemedyContainingIgnoreCase(String q);
}
