package com.campx.cadm.reporting.registry;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Immutable owner-approved report definition metadata (US-008, D-02).
 */
public final class ReportDefinition {

    public static final class ParameterSpec {
        public final String name;
        public final String type; // STRING, UUID, DATE, INTEGER
        public final boolean required;
        public final Integer minInt;
        public final Integer maxInt;

        public ParameterSpec(String name, String type, boolean required, Integer minInt, Integer maxInt) {
            this.name = name;
            this.type = type;
            this.required = required;
            this.minInt = minInt;
            this.maxInt = maxInt;
        }
    }

    public final String code;
    public final String title;
    public final String version;
    public final String purpose;
    public final Set<String> audienceRoles;
    public final String sourceOwner;
    public final String publishedSourceContract;
    public final List<String> approvedFields;
    public final String calculationRules;
    public final String scope; // COLLEGE or DEPARTMENT
    public final boolean supportsDepartmentScope;
    public final String classification;
    public final long executionTimeoutMs;
    public final int maxResultSize;
    public final boolean published;
    public final boolean ownerDisabled;
    public final Map<String, ParameterSpec> parameters;

    public ReportDefinition(
            String code,
            String title,
            String version,
            String purpose,
            Set<String> audienceRoles,
            String sourceOwner,
            String publishedSourceContract,
            List<String> approvedFields,
            String calculationRules,
            String scope,
            boolean supportsDepartmentScope,
            String classification,
            long executionTimeoutMs,
            int maxResultSize,
            boolean published,
            boolean ownerDisabled,
            Map<String, ParameterSpec> parameters) {
        this.code = code;
        this.title = title;
        this.version = version == null || version.trim().isEmpty() ? "1.0" : version;
        this.purpose = purpose;
        this.audienceRoles = audienceRoles == null ? Collections.<String>emptySet() : Collections.unmodifiableSet(audienceRoles);
        this.sourceOwner = sourceOwner;
        this.publishedSourceContract = publishedSourceContract;
        this.approvedFields = approvedFields == null ? Collections.<String>emptyList() : Collections.unmodifiableList(approvedFields);
        this.calculationRules = calculationRules;
        this.scope = scope;
        this.supportsDepartmentScope = supportsDepartmentScope;
        this.classification = classification;
        this.executionTimeoutMs = executionTimeoutMs;
        this.maxResultSize = maxResultSize;
        this.published = published;
        this.ownerDisabled = ownerDisabled;
        this.parameters = parameters == null ? Collections.<String, ParameterSpec>emptyMap()
                : Collections.unmodifiableMap(new LinkedHashMap<String, ParameterSpec>(parameters));
    }

    public Map<String, Object> toMetadataMap() {
        Map<String, Object> m = new LinkedHashMap<String, Object>();
        m.put("code", code);
        m.put("title", title);
        m.put("version", version);
        m.put("purpose", purpose);
        m.put("audienceRoles", audienceRoles);
        m.put("sourceOwner", sourceOwner);
        m.put("publishedSourceContract", publishedSourceContract);
        m.put("approvedFields", approvedFields);
        m.put("calculationRules", calculationRules);
        m.put("scope", scope);
        m.put("supportsDepartmentScope", Boolean.valueOf(supportsDepartmentScope));
        m.put("classification", classification);
        m.put("executionTimeoutMs", Long.valueOf(executionTimeoutMs));
        m.put("maxResultSize", Integer.valueOf(maxResultSize));
        m.put("published", Boolean.valueOf(published));
        m.put("ownerDisabled", Boolean.valueOf(ownerDisabled));
        return m;
    }
}
