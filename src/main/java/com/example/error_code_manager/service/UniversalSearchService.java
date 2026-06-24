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
import jakarta.persistence.criteria.Predicate;
import lombok.RequiredArgsConstructor;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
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

    public static final List<String> ERROR_CODE_FIELDS = List.of(
        "errorCodeId", "conditionId", "eventCode",
        "component", "severity", "callhome", "eventSource", "alertType",
        "obsoleteEvent", "defaultEvent",
        "resendTimeout", "thresholdCount", "thresholdInterval",
        "alertName", "description", "internalDescription", "formatString", "arguments",
        "rca", "internalRca", "correctiveAction", "internalRemedy"
    );

    public static final List<String> PRODUCT_FIELDS = List.of("name");
    public static final List<String> VERSION_FIELDS = List.of("versionNumber");

    private static final Map<String, List<String>> FIELD_TO_TYPES = buildFieldToTypes();

    private static Map<String, List<String>> buildFieldToTypes() {
        var map = new java.util.HashMap<String, List<String>>();
        for (String f : ERROR_CODE_FIELDS) map.computeIfAbsent(f, k -> new java.util.ArrayList<>()).add("errorCode");
        for (String f : PRODUCT_FIELDS)    map.computeIfAbsent(f, k -> new java.util.ArrayList<>()).add("product");
        for (String f : VERSION_FIELDS)    map.computeIfAbsent(f, k -> new java.util.ArrayList<>()).add("version");
        return Map.copyOf(map);
    }

    public static final Set<String> VALID_TYPES = Set.of("errorCode", "product", "version");

    // ── Main search entry point ───────────────────────────────────────────────

    /**
     * Runs a search across the requested entity type(s) and returns a grouped result.
     *
     * @param query       the search term
     * @param mode        matching strategy
     * @param type        entity type to search, or {@code null} for all types
     * @param field       specific field to search, or {@code null} for all fields
     * @param enumFilters map of field → list of allowed values (IN filter, applied after text search)
     */
    @Transactional(readOnly = true)
    public UniversalSearchResultDTO search(String query, SearchMode mode,
                                           String type, String field,
                                           Map<String, List<String>> enumFilters) {

        validateRegex(query, mode);

        boolean doErrorCode = (type == null || "errorCode".equals(type));
        boolean doProduct   = (type == null || "product".equals(type));
        boolean doVersion   = (type == null || "version".equals(type));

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

        List<String> ecFields = doErrorCode ? resolveFields(field, ERROR_CODE_FIELDS, "errorCode") : List.of();
        List<String> pFields  = doProduct   ? resolveFields(field, PRODUCT_FIELDS,    "product")   : List.of();
        List<String> vFields  = doVersion   ? resolveFields(field, VERSION_FIELDS,    "version")   : List.of();

        // Build combined spec: text search AND enum filters (for ErrorCode)
        List<ErrorCode> allEc = List.of();
        if (doErrorCode && !ecFields.isEmpty()) {
            Specification<ErrorCode> spec = SearchSpecification.build(query, ecFields, mode);
            if (enumFilters != null && !enumFilters.isEmpty()) {
                spec = spec.and(buildEnumFilterSpec(enumFilters));
            }
            allEc = errorCodeRepository.findAll(spec);
        }

        List<Product> allP = doProduct && !pFields.isEmpty()
            ? productRepository.findAll(SearchSpecification.build(query, pFields, mode))
            : List.of();
        List<Version> allV = doVersion && !vFields.isEmpty()
            ? versionRepository.findAll(SearchSpecification.build(query, vFields, mode))
            : List.of();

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
            false,
            allEc, allP, allV
        );
    }

    // ── Enum filter spec builder ──────────────────────────────────────────────

    /**
     * Builds a JPA Specification that ANDs together IN-predicates for each
     * enum filter field.  Each field's values are OR-ed (IN clause).
     * Fields with an empty value list are ignored (= match all).
     */
    private <T> Specification<T> buildEnumFilterSpec(Map<String, List<String>> enumFilters) {
        return (root, cq, cb) -> {
            List<Predicate> andPredicates = new ArrayList<>();
            for (Map.Entry<String, List<String>> entry : enumFilters.entrySet()) {
                String fieldName = entry.getKey();
                List<String> allowedValues = entry.getValue();
                if (allowedValues == null || allowedValues.isEmpty()) continue;
                try {
                    // Case-insensitive IN: LOWER(field) IN (lower(v1), lower(v2), ...)
                    List<String> lowerValues = allowedValues.stream()
                        .map(String::toLowerCase)
                        .toList();
                    Predicate inPredicate = cb.lower(root.get(fieldName)).in(lowerValues);
                    andPredicates.add(inPredicate);
                } catch (IllegalArgumentException ignored) {
                    // Field doesn't exist on entity — skip silently
                }
            }
            if (andPredicates.isEmpty()) return cb.conjunction();
            return cb.and(andPredicates.toArray(new Predicate[0]));
        };
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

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
