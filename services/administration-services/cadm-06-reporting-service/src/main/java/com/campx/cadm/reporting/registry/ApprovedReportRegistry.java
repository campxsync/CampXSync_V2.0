package com.campx.cadm.reporting.registry;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Code-level approved report definition registry (US-008, D-02).
 * Ships EMPTY in V1. No API or UI can create, edit, version, or approve definitions.
 */
public final class ApprovedReportRegistry {

    private final Map<String, ReportDefinition> definitions = new LinkedHashMap<String, ReportDefinition>();

    public ApprovedReportRegistry() {
        // Real registry ships EMPTY by design (D-02, CO-02).
    }

    public static void validate(ReportDefinition def) {
        if (def == null) {
            throw new IllegalArgumentException("CADM06_INVALID_DEFINITION: Definition cannot be null.");
        }
        requireNonBlank(def.code, "code");
        requireNonBlank(def.title, "title");
        requireNonBlank(def.purpose, "purpose");
        if (def.audienceRoles == null || def.audienceRoles.isEmpty()) {
            throw new IllegalArgumentException("CADM06_INVALID_DEFINITION: audienceRoles is required.");
        }
        requireNonBlank(def.sourceOwner, "sourceOwner");
        requireNonBlank(def.publishedSourceContract, "publishedSourceContract");
        if (def.approvedFields == null || def.approvedFields.isEmpty()) {
            throw new IllegalArgumentException("CADM06_INVALID_DEFINITION: approvedFields is required.");
        }
        requireNonBlank(def.calculationRules, "calculationRules");
        requireNonBlank(def.scope, "scope");
        if (!"COLLEGE".equals(def.scope) && !"DEPARTMENT".equals(def.scope)) {
            throw new IllegalArgumentException("CADM06_INVALID_DEFINITION: scope must be COLLEGE or DEPARTMENT.");
        }
        requireNonBlank(def.classification, "classification");
        if (def.executionTimeoutMs <= 0) {
            throw new IllegalArgumentException("CADM06_INVALID_DEFINITION: executionTimeoutMs must be positive.");
        }
        if (def.maxResultSize <= 0) {
            throw new IllegalArgumentException("CADM06_INVALID_DEFINITION: maxResultSize must be positive.");
        }
    }

    public void registerForTest(ReportDefinition def) {
        validate(def);
        definitions.put(def.code, def);
    }

    public List<ReportDefinition> listAll() {
        return Collections.unmodifiableList(new ArrayList<ReportDefinition>(definitions.values()));
    }

    public ReportDefinition findByCode(String code) {
        if (code == null) return null;
        return definitions.get(code.trim());
    }

    public boolean isEmpty() {
        return definitions.isEmpty();
    }

    private static void requireNonBlank(String value, String field) {
        if (value == null || value.trim().isEmpty()) {
            throw new IllegalArgumentException("CADM06_INVALID_DEFINITION: " + field + " is required.");
        }
    }
}
