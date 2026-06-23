package com.example.error_code_manager.service;

import com.example.error_code_manager.dto.UniversalSearchResultDTO;
import com.example.error_code_manager.entity.ErrorCode;
import com.example.error_code_manager.entity.Product;
import com.example.error_code_manager.entity.Version;
import com.example.error_code_manager.exception.BadRequestException;
import com.example.error_code_manager.repository.ErrorCodeRepository;
import com.example.error_code_manager.repository.ProductRepository;
import com.example.error_code_manager.repository.VersionRepository;
import com.example.error_code_manager.search.SearchMode;
import com.example.error_code_manager.search.SearchSpecification;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.PatternSyntaxException;

@Service
@RequiredArgsConstructor
public class UniversalSearchService {

    private final ErrorCodeRepository errorCodeRepository;
    private final ProductRepository   productRepository;
    private final VersionRepository   versionRepository;

    // ── Field metadata ────────────────────────────────────────────────────────

    /** All text fields on ErrorCode that can be searched. */
    public static final List<String> ERROR_CODE_FIELDS = List.of(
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

    /** All text fields on Product that can be searched. */
    public static final List<String> PRODUCT_FIELDS = List.of("name");

    /** All text fields on Version that can be searched. */
    public static final List<String> VERSION_FIELDS = List.of("versionNumber");

    /** Reverse-lookup: which entity types have a given field name. */
    private static final Map<String, List<String>> FIELD_TO_TYPES = buildFieldToTypes();

    private static Map<String, List<String>> buildFieldToTypes() {
        var map = new java.util.HashMap<String, List<String>>();
        for (String f : ERROR_CODE_FIELDS) map.computeIfAbsent(f, k -> new java.util.ArrayList<>()).add("errorCode");
        for (String f : PRODUCT_FIELDS)    map.computeIfAbsent(f, k -> new java.util.ArrayList<>()).add("product");
        for (String f : VERSION_FIELDS)    map.computeIfAbsent(f, k -> new java.util.ArrayList<>()).add("version");
        return Map.copyOf(map);
    }

    /** All valid type strings accepted by the endpoint. */
    public static final Set<String> VALID_TYPES = Set.of("errorCode", "product", "version");

    // ── Main search entry point ───────────────────────────────────────────────

    /**
     * Runs a search across the requested entity type(s) and returns a grouped result.
     *
     * @param query  the search term (caller guarantees non-blank)
     * @param mode   matching strategy
     * @param type   entity type to search, or {@code null} for all types
     * @param field  specific field to search, or {@code null} for all fields in the type
     */
    @Transactional(readOnly = true)
    public UniversalSearchResultDTO search(String query, SearchMode mode,
                                           String type, String field) {

        validateRegex(query, mode);   // fail fast on bad regex before hitting DB

        // Which entity types to search, and which fields within each type
        boolean doErrorCode = (type == null || "errorCode".equals(type));
        boolean doProduct   = (type == null || "product".equals(type));
        boolean doVersion   = (type == null || "version".equals(type));

        // If a specific field is requested without a type, narrow to types that have it
        if (field != null && type == null) {
            List<String> typesWithField = FIELD_TO_TYPES.get(field);
            if (typesWithField == null || typesWithField.isEmpty()) {
                throw new BadRequestException(
                    "Field '" + field + "' does not exist on any searchable entity. " +
                    "ErrorCode fields: " + ERROR_CODE_FIELDS + ". " +
                    "Product fields: " + PRODUCT_FIELDS + ". " +
                    "Version fields: " + VERSION_FIELDS + "."
                );
            }
            doErrorCode = typesWithField.contains("errorCode");
            doProduct   = typesWithField.contains("product");
            doVersion   = typesWithField.contains("version");
        }

        // Resolve fields per type (all fields, or the specified one if it exists)
        List<String> ecFields  = doErrorCode ? resolveFields(field, ERROR_CODE_FIELDS, "errorCode") : List.of();
        List<String> pFields   = doProduct   ? resolveFields(field, PRODUCT_FIELDS,    "product")   : List.of();
        List<String> vFields   = doVersion   ? resolveFields(field, VERSION_FIELDS,    "version")   : List.of();

        // Execute queries
        List<ErrorCode> allEc = doErrorCode && !ecFields.isEmpty()
            ? errorCodeRepository.findAll(SearchSpecification.build(query, ecFields, mode))
            : List.of();
        List<Product>  allP  = doProduct && !pFields.isEmpty()
            ? productRepository.findAll(SearchSpecification.build(query, pFields, mode))
            : List.of();
        List<Version>  allV  = doVersion && !vFields.isEmpty()
            ? versionRepository.findAll(SearchSpecification.build(query, vFields, mode))
            : List.of();

        // No limit — return all matching results
        boolean limitApplied  = false;
        List<ErrorCode> ecOut = allEc;
        List<Product>  pOut   = allP;
        List<Version>  vOut   = allV;

        var breakdown = new UniversalSearchResultDTO.Breakdown(
            allEc.size(), allP.size(), allV.size(),
            allEc.size() + allP.size() + allV.size()
        );

        return new UniversalSearchResultDTO(
            query,
            mode.name(),
            type,
            field,
            breakdown,
            limitApplied,
            ecOut, pOut, vOut
        );
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    /**
     * If {@code field} is specified and valid for this entity type, returns a
     * single-element list.  If field is null, returns all fields.  Throws if
     * field is specified but doesn't belong to this type.
     */
    private List<String> resolveFields(String field, List<String> allFields, String typeName) {
        if (field == null || field.isBlank()) return allFields;
        if (!allFields.contains(field)) {
            throw new BadRequestException(
                "Field '" + field + "' is not searchable on entity type '" + typeName + "'. " +
                "Valid fields: " + allFields
            );
        }
        return List.of(field);
    }

    /**
     * For REGEX mode, validate the pattern syntax before sending it to the DB.
     * An invalid Java regex would surface as an opaque DB error otherwise.
     */
    private void validateRegex(String query, SearchMode mode) {
        if (mode == SearchMode.REGEX) {
            try {
                java.util.regex.Pattern.compile(query);
            } catch (PatternSyntaxException e) {
                throw new BadRequestException(
                    "Invalid regex pattern: " + e.getDescription() +
                    " at index " + e.getIndex() + ". " +
                    "Tip: prepend (?i) for case-insensitive matching."
                );
            }
        }
    }
}
