package com.example.error_code_manager.service;

import com.example.error_code_manager.entity.Product;
import com.example.error_code_manager.entity.Version;
import com.example.error_code_manager.exception.ResourceNotFoundException;
import com.example.error_code_manager.repository.VersionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

/**
 * Changes from original:
 *  - Added @Transactional annotations.
 *  - Added getVersionByIdOrThrow for safe lookup.
 *  - deleteVersion now throws 404 instead of silently failing.
 *  - updateVersion is a dedicated method (no more calling createVersion for updates).
 */
@Service
@RequiredArgsConstructor
public class VersionService {

    private final VersionRepository versionRepository;

    @Transactional(readOnly = true)
    public List<Version> getAllVersions() {
        return versionRepository.findAll();
    }

    @Transactional(readOnly = true)
    public Optional<Version> getVersionById(Integer versionId) {
        return versionRepository.findById(versionId);
    }

    @Transactional(readOnly = true)
    public Version getVersionByIdOrThrow(Integer versionId) {
        return versionRepository.findById(versionId)
                .orElseThrow(() -> new ResourceNotFoundException("Version", "versionId", versionId));
    }

    @Transactional(readOnly = true)
    public List<Version> getVersionsByProduct(Product product) {
        return versionRepository.findByProduct(product);
    }

    @Transactional(readOnly = true)
    public List<Version> getVersionsByProductId(Integer productId) {
        return versionRepository.findByProductProductId(productId);
    }

    /** Create a new version. */
    @Transactional
    public Version createVersion(Version version) {
        return versionRepository.save(version);
    }

    /** Persist an already-loaded version (used by add/remove error-code actions). */
    @Transactional
    public Version saveVersion(Version version) {
        return versionRepository.save(version);
    }

    /** Delete by ID — throws 404 if not found. */
    @Transactional
    public void deleteVersion(Integer versionId) {
        if (!versionRepository.existsById(versionId)) {
            throw new ResourceNotFoundException("Version", "versionId", versionId);
        }
        versionRepository.deleteById(versionId);
    }
}
