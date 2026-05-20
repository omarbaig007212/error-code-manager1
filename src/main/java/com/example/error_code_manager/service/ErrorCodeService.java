package com.example.error_code_manager.service;

import com.example.error_code_manager.dto.ErrorCodeDTO;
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

@Service
@RequiredArgsConstructor
public class ErrorCodeService {

    private final ErrorCodeRepository errorCodeRepository;

    @Transactional(readOnly = true)
    public List<ErrorCode> getAllErrorCodes() {
        return errorCodeRepository.findAll();
    }

    /**
     * Numeric PK first; if that yields nothing (or the id isn't numeric),
     * fall back to the business errorCodeId. Mirrors the original lookup semantics.
     */
    @Transactional(readOnly = true)
    public Optional<ErrorCode> getErrorCodeById(String id) {
        try {
            Optional<ErrorCode> byPk = errorCodeRepository.findById(Integer.parseInt(id));
            if (byPk.isPresent()) {
                return byPk;
            }
        } catch (NumberFormatException ignored) {
            // not a numeric PK — fall through
        }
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

    /**
     * Delete by numeric PK or business errorCodeId.
     *
     * THE FIX for "delete doesn't actually remove the row": before deleting the
     * ErrorCode we unlink it from every Version using the OWNING side
     * (Version.errorCodes). That clears the version_error_code join-table rows,
     * so the subsequent DELETE no longer hits a foreign-key constraint and the
     * row is genuinely removed. (Done here in the service rather than in a
     * @PreRemove callback, which the JPA spec discourages for cross-entity edits.)
     */
    @Transactional
    public void deleteErrorCode(String id) {
        ErrorCode errorCode = getErrorCodeByIdOrThrow(id);   // PK then errorCodeId, 404 if absent

        for (Version v : new ArrayList<>(errorCode.getVersions())) {
            v.getErrorCodes().remove(errorCode);   // owning side -> removes join rows on flush
        }
        errorCode.getVersions().clear();

        errorCodeRepository.delete(errorCode);
    }

    // -------------------------------------------------------------------------
    private void mapDtoToEntity(ErrorCodeDTO dto, ErrorCode target) {
        target.setErrorCodeId(dto.getErrorCodeId());
        target.setConditionId(dto.getConditionId());
        target.setComponent(dto.getComponent());
        target.setSeverity(dto.getSeverity());
        target.setCallhome(dto.getCallhome());
        target.setAlertName(dto.getAlertName());
        target.setDescription(dto.getDescription());
        target.setRca(dto.getRca());
        target.setCorrectiveAction(dto.getCorrectiveAction());
        target.setEventSource(dto.getEventSource());
        target.setAlertType(dto.getAlertType());
    }
}
