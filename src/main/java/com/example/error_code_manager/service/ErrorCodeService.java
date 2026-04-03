package com.example.error_code_manager.service;

import com.example.error_code_manager.entity.ErrorCode;
import com.example.error_code_manager.exception.ResourceNotFoundException;
import com.example.error_code_manager.repository.ErrorCodeRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

/**
 * Changes from original:
 *  - Added @Transactional annotations on all write operations.
 *  - getErrorCodeByIdOrThrow added so controllers don't need to inline Optional checks.
 *  - deleteErrorCode now throws ResourceNotFoundException (404) when the ID is unknown
 *    instead of silently doing nothing or crashing with a DB-level exception.
 *  - createErrorCode / saveErrorCode now clearly separated (create vs. persist after update).
 */
@Service
@RequiredArgsConstructor
public class ErrorCodeService {

    private final ErrorCodeRepository errorCodeRepository;

    @Transactional(readOnly = true)
    public List<ErrorCode> getAllErrorCodes() {
        return errorCodeRepository.findAll();
    }

    /**
     * Looks up by internal integer PK first (for direct ID access),
     * then falls back to the business errorCodeId string.
     */
    @Transactional(readOnly = true)
    public Optional<ErrorCode> getErrorCodeById(String id) {
        try {
            Integer intId = Integer.parseInt(id);
            Optional<ErrorCode> byPk = errorCodeRepository.findById(intId);
            if (byPk.isPresent()) {
                return byPk;
            }
        } catch (NumberFormatException ignored) {
            // Not a numeric PK — fall through to business-ID lookup
        }
        return errorCodeRepository.findByErrorCodeId(id);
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

    /** Create a new ErrorCode record. */
    @Transactional
    public ErrorCode createErrorCode(ErrorCode errorCode) {
        return errorCodeRepository.save(errorCode);
    }

    /** Persist an already-loaded ErrorCode (used during updates). */
    @Transactional
    public ErrorCode saveErrorCode(ErrorCode errorCode) {
        return errorCodeRepository.save(errorCode);
    }

    /**
     * Delete by ID string (numeric PK or business errorCodeId).
     * Throws ResourceNotFoundException (404) if no matching record exists.
     */
    @Transactional
    public void deleteErrorCode(String id) {
        try {
            Integer intId = Integer.parseInt(id);
            if (!errorCodeRepository.existsById(intId)) {
                throw new ResourceNotFoundException("ErrorCode", "id", id);
            }
            errorCodeRepository.deleteById(intId);
            return;
        } catch (NumberFormatException ignored) {
            // Not a numeric PK
        }
        ErrorCode errorCode = errorCodeRepository.findByErrorCodeId(id)
                .orElseThrow(() -> new ResourceNotFoundException("ErrorCode", "errorCodeId", id));
        errorCodeRepository.deleteById(errorCode.getId());
    }
}
