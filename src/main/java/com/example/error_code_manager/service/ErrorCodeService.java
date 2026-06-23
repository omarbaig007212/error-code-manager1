package com.example.error_code_manager.service;

import com.example.error_code_manager.dto.ErrorCodeDTO;
import com.example.error_code_manager.dto.SearchResponseDTO;
import com.example.error_code_manager.entity.ErrorCode;
import com.example.error_code_manager.entity.Version;
import com.example.error_code_manager.exception.ResourceNotFoundException;
import com.example.error_code_manager.repository.ErrorCodeRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class ErrorCodeService {

    private final ErrorCodeRepository errorCodeRepository;

    public static final Set<String> SEARCHABLE_FIELDS = Set.of(
        // Core
        "errorCodeId", "conditionId", "eventCode",
        // Classification
        "component", "severity", "callhome", "eventSource", "alertType",
        "obsoleteEvent", "defaultEvent",
        // Timing
        "resendTimeout", "thresholdCount", "thresholdInterval",
        // Content
        "alertName", "description", "internalDescription", "formatString", "arguments",
        // Resolution
        "rca", "internalRca", "correctiveAction", "internalRemedy"
    );

    // ── Read ──────────────────────────────────────────────────────────────────

    @Transactional(readOnly = true)
    public List<ErrorCode> getAllErrorCodes() {
        return errorCodeRepository.findAll();
    }

    @Transactional(readOnly = true)
    public Optional<ErrorCode> getErrorCodeById(String id) {
        try {
            Optional<ErrorCode> byPk = errorCodeRepository.findById(Integer.parseInt(id));
            if (byPk.isPresent()) return byPk;
        } catch (NumberFormatException ignored) {}
        return errorCodeRepository.findFirstByErrorCodeId(id);
    }

    @Transactional(readOnly = true)
    public ErrorCode getErrorCodeByIdOrThrow(String id) {
        return getErrorCodeById(id)
                .orElseThrow(() -> new ResourceNotFoundException("ErrorCode", "id", id));
    }

    @Transactional(readOnly = true)
    public List<ErrorCode> getAllByErrorCodeId(String errorCodeId) {
        return errorCodeRepository.findAllByErrorCodeId(errorCodeId);
    }

    @Transactional(readOnly = true)
    public List<ErrorCode> getErrorCodesByConditionId(String conditionId) {
        return errorCodeRepository.findByConditionId(conditionId);
    }

    @Transactional(readOnly = true)
    public List<ErrorCode> getErrorCodesByComponent(String component) {
        return errorCodeRepository.findByComponent(component);
    }

    @Transactional(readOnly = true)
    public List<ErrorCode> getErrorCodesByVersionId(Integer versionId) {
        return errorCodeRepository.findByVersionsVersionId(versionId);
    }

    // ── Search ────────────────────────────────────────────────────────────────

    @Transactional(readOnly = true)
    public SearchResponseDTO search(String query, String field) {
        List<ErrorCode> matches = (field == null || field.isBlank())
                ? errorCodeRepository.searchAllFields(buildPattern(query))
                : searchByField(field, query);

        // No limit — return all matching results
        return new SearchResponseDTO(
                query,
                (field == null || field.isBlank()) ? null : field,
                matches.size(),
                false,
                matches
        );
    }

    public boolean isValidField(String field) {
        return SEARCHABLE_FIELDS.contains(field);
    }

    // ── Write ─────────────────────────────────────────────────────────────────

    @Transactional
    public ErrorCode createErrorCode(ErrorCodeDTO dto) {
        ErrorCode ec = new ErrorCode();
        mapDtoToEntity(dto, ec);
        return errorCodeRepository.save(ec);
    }

    @Transactional
    public ErrorCode updateErrorCode(String id, ErrorCodeDTO dto) {
        ErrorCode existing = getErrorCodeByIdOrThrow(id);
        mapDtoToEntity(dto, existing);
        return errorCodeRepository.save(existing);
    }

    @Transactional
    public void deleteErrorCode(String id) {
        ErrorCode ec = getErrorCodeByIdOrThrow(id);
        for (Version v : new ArrayList<>(ec.getVersions())) {
            v.getErrorCodes().remove(ec);
        }
        ec.getVersions().clear();
        errorCodeRepository.delete(ec);
    }

    // ── Private helpers ───────────────────────────────────────────────────────

    private static String buildPattern(String query) {
        String escaped = query.toLowerCase()
                .replace("!", "!!").replace("%", "!%").replace("_", "!_");
        return "%" + escaped + "%";
    }

    private List<ErrorCode> searchByField(String field, String query) {
        return switch (field) {
            case "errorCodeId"          -> errorCodeRepository.findByErrorCodeIdContainingIgnoreCase(query);
            case "conditionId"          -> errorCodeRepository.findByConditionIdContainingIgnoreCase(query);
            case "eventCode"            -> errorCodeRepository.findByEventCodeContainingIgnoreCase(query);
            case "component"            -> errorCodeRepository.findByComponentContainingIgnoreCase(query);
            case "severity"             -> errorCodeRepository.findBySeverityContainingIgnoreCase(query);
            case "callhome"             -> errorCodeRepository.findByCallhomeContainingIgnoreCase(query);
            case "eventSource"          -> errorCodeRepository.findByEventSourceContainingIgnoreCase(query);
            case "alertType"            -> errorCodeRepository.findByAlertTypeContainingIgnoreCase(query);
            case "obsoleteEvent"        -> errorCodeRepository.findByObsoleteEventContainingIgnoreCase(query);
            case "defaultEvent"         -> errorCodeRepository.findByDefaultEventContainingIgnoreCase(query);
            case "resendTimeout"        -> errorCodeRepository.findByResendTimeoutContainingIgnoreCase(query);
            case "thresholdCount"       -> errorCodeRepository.findByThresholdCountContainingIgnoreCase(query);
            case "thresholdInterval"    -> errorCodeRepository.findByThresholdIntervalContainingIgnoreCase(query);
            case "alertName"            -> errorCodeRepository.findByAlertNameContainingIgnoreCase(query);
            case "description"          -> errorCodeRepository.findByDescriptionContainingIgnoreCase(query);
            case "internalDescription"  -> errorCodeRepository.findByInternalDescriptionContainingIgnoreCase(query);
            case "formatString"         -> errorCodeRepository.findByFormatStringContainingIgnoreCase(query);
            case "arguments"            -> errorCodeRepository.findByArgumentsContainingIgnoreCase(query);
            case "rca"                  -> errorCodeRepository.findByRcaContainingIgnoreCase(query);
            case "internalRca"          -> errorCodeRepository.findByInternalRcaContainingIgnoreCase(query);
            case "correctiveAction"     -> errorCodeRepository.findByCorrectiveActionContainingIgnoreCase(query);
            case "internalRemedy"       -> errorCodeRepository.findByInternalRemedyContainingIgnoreCase(query);
            default -> throw new IllegalArgumentException("Unknown search field: " + field);
        };
    }

    private void mapDtoToEntity(ErrorCodeDTO dto, ErrorCode target) {
        target.setErrorCodeId(dto.getErrorCodeId());
        target.setConditionId(dto.getConditionId());
        target.setEventCode(dto.getEventCode());
        target.setComponent(dto.getComponent());
        target.setSeverity(dto.getSeverity());
        target.setCallhome(dto.getCallhome());
        target.setEventSource(dto.getEventSource());
        target.setAlertType(dto.getAlertType());
        target.setObsoleteEvent(dto.getObsoleteEvent());
        target.setDefaultEvent(dto.getDefaultEvent());
        target.setResendTimeout(dto.getResendTimeout());
        target.setThresholdCount(dto.getThresholdCount());
        target.setThresholdInterval(dto.getThresholdInterval());
        target.setAlertName(dto.getAlertName());
        target.setDescription(dto.getDescription());
        target.setInternalDescription(dto.getInternalDescription());
        target.setFormatString(dto.getFormatString());
        target.setArguments(dto.getArguments());
        target.setRca(dto.getRca());
        target.setInternalRca(dto.getInternalRca());
        target.setCorrectiveAction(dto.getCorrectiveAction());
        target.setInternalRemedy(dto.getInternalRemedy());
    }
}
