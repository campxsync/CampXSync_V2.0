package com.campx.cadm.directory.tier;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * Server-side field-visibility tier filter (CADM-04-US-005, US-023, US-024, US-025).
 * Enforces T1 (basic) and T2 (operational contact) only.
 * T3 (restricted personal / guardian) and T4 (highly restricted) are NEVER returned in V1.
 * Unknown/unclassified fields are NEVER returned and are read-only.
 */
public final class FieldTierFilter {

    public enum Tier { T1_BASIC, T2_CONTACT, T3_RESTRICTED_PERSONAL, T4_HIGHLY_RESTRICTED }

    private static final Set<String> STUDENT_T1_FIELDS = Collections.unmodifiableSet(new HashSet<String>(Arrays.asList(
            "id", "studentNo", "enrollmentNo", "admissionNo", "displayName", "firstName", "lastName",
            "status", "collegeId", "sourceLabel", "lastRefreshedAt", "linkStatus", "personAccountLinkRef"
    )));

    private static final Set<String> STUDENT_T2_FIELDS = Collections.unmodifiableSet(new HashSet<String>(Arrays.asList(
            "programId", "programName", "programCode", "batchId", "batchName", "batchCode",
            "departmentId", "departmentName", "rollNo", "institutionalEmail", "institutionalPhone"
    )));

    private static final Set<String> FACULTY_T1_FIELDS = Collections.unmodifiableSet(new HashSet<String>(Arrays.asList(
            "id", "employeeNo", "displayName", "firstName", "lastName",
            "employmentStatus", "collegeId", "sourceLabel", "lastRefreshedAt", "linkStatus", "personAccountLinkRef"
    )));

    private static final Set<String> FACULTY_T2_FIELDS = Collections.unmodifiableSet(new HashSet<String>(Arrays.asList(
            "designation", "departmentId", "departmentName", "institutionalEmail", "institutionalPhone"
    )));

    private FieldTierFilter() {
    }

    public static boolean canViewT2Contact(String roleCode, boolean detailView) {
        if ("R04".equals(roleCode) || "R05".equals(roleCode) || "R31".equals(roleCode) || "R08".equals(roleCode)) {
            return true;
        }
        // R10 Faculty gets limited institutional contact only when permitted; masked on list
        return "R10".equals(roleCode) && detailView;
    }

    public static Map<String, Object> filterStudent(Map<String, Object> raw, String roleCode, boolean detailView) {
        return filterFields(raw, STUDENT_T1_FIELDS, STUDENT_T2_FIELDS, roleCode, detailView);
    }

    public static Map<String, Object> filterFaculty(Map<String, Object> raw, String roleCode, boolean detailView) {
        return filterFields(raw, FACULTY_T1_FIELDS, FACULTY_T2_FIELDS, roleCode, detailView);
    }

    private static Map<String, Object> filterFields(
            Map<String, Object> raw,
            Set<String> t1,
            Set<String> t2,
            String roleCode,
            boolean detailView) {
        Map<String, Object> out = new LinkedHashMap<String, Object>();
        if (raw == null) return out;
        boolean showT2 = canViewT2Contact(roleCode, detailView);
        for (Map.Entry<String, Object> entry : raw.entrySet()) {
            String key = entry.getKey();
            if (t1.contains(key)) {
                out.put(key, entry.getValue());
            } else if (t2.contains(key)) {
                if (showT2) {
                    out.put(key, entry.getValue());
                } else if ("institutionalEmail".equals(key)) {
                    out.put(key, maskEmail(entry.getValue()));
                } else if ("institutionalPhone".equals(key)) {
                    out.put(key, maskPhone(entry.getValue()));
                }
            }
            // T3, T4, guardian*, dateOfBirth, homeAddress, governmentId, unknown fields are dropped silently.
        }
        return out;
    }

    public static String maskEmail(Object value) {
        if (value == null) return null;
        String s = String.valueOf(value).trim();
        int at = s.indexOf('@');
        if (at <= 1) return "***";
        return s.charAt(0) + "***" + s.substring(at);
    }

    public static String maskPhone(Object value) {
        if (value == null) return null;
        String s = String.valueOf(value).trim();
        if (s.length() <= 4) return "****";
        return "******" + s.substring(s.length() - 4);
    }

    public static boolean isEditableField(String fieldName) {
        // US-032: No CADM-04-owned attributes are approved in V1.1 tables; unknown = read-only.
        return false;
    }
}
