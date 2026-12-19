package com.campx.hrm.analytics.domain;

import com.campx.hrm.analytics.security.Hrm08SecurityContext;
import com.campx.hrm.analytics.util.ProblemJson;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Role-based sensitivity tier (A1-A4) DTO response projection & field masker (US-017).
 * Enforces Blueprint V1.1.1 §5.1, §5.3, §5.4 and D-RBAC-M12 / OD-07 / OD-08 / OD-10 / OD-16.
 */
public final class TierProjectionMasker {

    public static final Set<String> FORBIDDEN_RESPONSE_FIELDS = Collections.unmodifiableSet(new HashSet<String>(Arrays.asList(
            "pan", "panNumber", "aadhaar", "aadhaarNumber", "uan", "bankAccount", "ifsc",
            "netSalary", "grossSalary", "basicPay", "individualSalary",
            "exitInterviewText", "e3Narrative", "appraisalComment", "appraisalComments", "commentText"
    )));

    private TierProjectionMasker() {}

    /**
     * Returns the maximum sensitivity tier permitted for the caller's role.
     *  - R17 / R18 / R05 -> A4
     *  - R08 (HOD) / R29 (REPORT_USER) -> A2
     *  - R04 (COLLEGE_ADMIN) -> A1
     *  - R28 (AUDITOR) -> AUDIT_ONLY (zero analytics export)
     *  - Employee/Faculty (Self) -> SELF
     */
    public static String maxAllowedTier(Hrm08SecurityContext ctx) {
        if (ctx.isHrStaff() || ctx.isPrincipal()) return "A4";
        if (ctx.isHod() || ctx.isReportUser()) return "A2";
        if (ctx.isCollegeAdmin()) return "A1";
        if (ctx.isAuditor()) return "AUDIT_ONLY";
        if (ctx.isServiceClient()) return "A1";
        return "SELF";
    }

    public static boolean isSelfOnlyRole(Hrm08SecurityContext ctx) {
        return "SELF".equals(maxAllowedTier(ctx));
    }

    public static int tierRank(String tier) {
        if (tier == null) return 99;
        String t = tier.trim().toUpperCase(Locale.ROOT);
        if ("A1".equals(t)) return 1;
        if ("A2".equals(t)) return 2;
        if ("A3".equals(t)) return 3;
        if ("A4".equals(t)) return 4;
        return 99;
    }

    public static boolean isAppraisalMetric(String kpiCode) {
        if (kpiCode == null) return false;
        String u = kpiCode.trim().toUpperCase(Locale.ROOT);
        return u.startsWith("APPRAISAL");
    }

    public static boolean isCompensationMetric(String kpiCode) {
        if (kpiCode == null) return false;
        String u = kpiCode.trim().toUpperCase(Locale.ROOT);
        return u.startsWith("COMPENSATION") || u.startsWith("SALARY") || u.startsWith("PAYROLL");
    }

    public static boolean isExitReasonMetric(String kpiCode) {
        if (kpiCode == null) return false;
        String u = kpiCode.trim().toUpperCase(Locale.ROOT);
        return u.startsWith("EXIT_REASON");
    }

    public static boolean isAttritionMetric(String kpiCode) {
        if (kpiCode == null) return false;
        String u = kpiCode.trim().toUpperCase(Locale.ROOT);
        return u.startsWith("ATTRITION");
    }

    /**
     * Validates that the caller may query a given metric at the requested scope level.
     * Throws exact RFC 7807 semantic error codes:
     *  - D_RBAC_M12_VIOLATION for R04/R08 salary or prohibited appraisal drill-downs
     *  - TIER_VIOLATION for R29 appraisal/A3/A4, R04/R08 dept attrition/exit reasons, or Self/R28 out-of-tier
     */
    public static void assertMetricAccess(Hrm08SecurityContext ctx, String kpiCode, String scopeLevel, String groupBy) {
        String code = kpiCode == null ? "" : kpiCode.trim().toUpperCase(Locale.ROOT);
        String scope = scopeLevel == null ? "" : scopeLevel.trim().toUpperCase(Locale.ROOT);
        String grp = groupBy == null ? "" : groupBy.trim();

        if (isSelfOnlyRole(ctx)) {
            throw ProblemJson.tierViolation("Self-scoped employee role is denied aggregate metric access.");
        }
        if (ctx.isAuditor()) {
            throw ProblemJson.tierViolation("Auditor (R28) has read-only compliance/audit access and cannot query aggregate dashboards.");
        }

        // Compensation metrics (A3 ONLY)
        if (isCompensationMetric(code)) {
            if (ctx.isHrStaff() || ctx.isPrincipal()) return;
            if (ctx.isCollegeAdmin() || ctx.isHod()) {
                throw ProblemJson.rbacM12Violation(ctx.getRoleCode() + " is blocked from HRM-05 compensation drill-downs (D-RBAC-M12).");
            }
            throw ProblemJson.tierViolation(ctx.getRoleCode() + " is denied tier A3 compensation metric " + code + ".");
        }

        // Appraisal metrics (R04 denied D_RBAC_M12; R29 denied TIER_VIOLATION at ANY level; R08 own-dept ONLY per OD-07)
        if (isAppraisalMetric(code)) {
            if (ctx.isHrStaff() || ctx.isPrincipal()) return;
            if (ctx.isCollegeAdmin()) {
                throw ProblemJson.rbacM12Violation("College Admin (R04) is blocked from HRM-04 appraisal drill-downs (D-RBAC-M12).");
            }
            if (ctx.isReportUser()) {
                throw ProblemJson.tierViolation("Reporting / Analytics User (R29) is explicitly excluded from appraisal metrics at any level (HRM08-OD-08).");
            }
            if (ctx.isHod()) {
                if ("DEPARTMENT".equals(scope)) {
                    return; // Own-department appraisal allowed per HRM08-OD-07 DECIDED
                }
                throw ProblemJson.rbacM12Violation("HOD (R08) is blocked from institution/college-wide HRM-04 appraisal comparisons (D-RBAC-M12).");
            }
            throw ProblemJson.tierViolation(ctx.getRoleCode() + " is denied appraisal metric " + code + ".");
        }

        // Exit reason distribution (A3 ONLY)
        if (isExitReasonMetric(code)) {
            if (ctx.isHrStaff() || ctx.isPrincipal()) return;
            throw ProblemJson.tierViolation(ctx.getRoleCode() + " is denied tier A3 exit-reason distribution.");
        }

        // Attrition rate: overall inst/college = A1 (OD-16); department-level = A3
        if (isAttritionMetric(code)) {
            boolean isDeptLevel = "DEPARTMENT".equals(scope) || "departmentId".equalsIgnoreCase(grp);
            if (isDeptLevel) {
                if (ctx.isHrStaff() || ctx.isPrincipal()) return;
                throw ProblemJson.tierViolation(ctx.getRoleCode() + " is denied tier A3 department-level attrition (HRM08-OD-16).");
            }
            // Overall inst/college attrition (A1): allowed for R17/R18/R05/R04/R29; blocked for R08
            if (ctx.isHod()) {
                throw ProblemJson.tierViolation("HOD (R08) is denied department and institutional attrition metrics (tier A3/A1 out-of-scope).");
            }
            return;
        }
    }

    /**
     * Filters and projects a list of aggregate rows strictly to what the caller's role & tier may see.
     * Strips any forbidden PII keys and enforces null metricValue/cohortSize on suppressed rows.
     */
    public static List<Map<String, Object>> projectAggregateRows(Hrm08SecurityContext ctx,
                                                                 List<Map<String, Object>> rawRows) {
        List<Map<String, Object>> projected = new ArrayList<Map<String, Object>>();
        if (rawRows == null) return projected;
        int callerMaxRank = tierRank(maxAllowedTier(ctx));

        for (Map<String, Object> row : rawRows) {
            if (row == null) continue;
            String kpiCode = row.get("kpiCode") == null ? "" : String.valueOf(row.get("kpiCode"));
            String tier = row.get("sensitivityTier") == null ? "A3" : String.valueOf(row.get("sensitivityTier"));
            String scopeLevel = row.get("scopeLevel") == null ? "" : String.valueOf(row.get("scopeLevel"));

            if (tierRank(tier) > callerMaxRank) {
                continue;
            }
            if (ctx.isReportUser() && isAppraisalMetric(kpiCode)) {
                continue;
            }
            if (ctx.isCollegeAdmin() && (isAppraisalMetric(kpiCode) || isCompensationMetric(kpiCode)
                    || isExitReasonMetric(kpiCode) || (isAttritionMetric(kpiCode) && "DEPARTMENT".equalsIgnoreCase(scopeLevel)))) {
                continue;
            }
            if (ctx.isHod() && (isCompensationMetric(kpiCode) || isExitReasonMetric(kpiCode)
                    || isAttritionMetric(kpiCode)
                    || (isAppraisalMetric(kpiCode) && !"DEPARTMENT".equalsIgnoreCase(scopeLevel)))) {
                continue;
            }

            Map<String, Object> clean = stripForbiddenFields(row);
            String supp = clean.get("suppressionStatus") == null ? "VISIBLE" : String.valueOf(clean.get("suppressionStatus"));
            if (!"VISIBLE".equals(supp)) {
                clean.put("cohortSize", null);
                clean.put("metricValue", null);
            }
            projected.add(clean);
        }
        return projected;
    }

    /**
     * Strips any forbidden raw PII / qualitative comment keys recursively from a DTO map.
     */
    @SuppressWarnings("unchecked")
    public static Map<String, Object> stripForbiddenFields(Map<String, Object> input) {
        Map<String, Object> out = new LinkedHashMap<String, Object>();
        if (input == null) return out;
        for (Map.Entry<String, Object> e : input.entrySet()) {
            String key = e.getKey();
            if (key == null || FORBIDDEN_RESPONSE_FIELDS.contains(key)) {
                continue;
            }
            Object val = e.getValue();
            if (val instanceof Map) {
                out.put(key, stripForbiddenFields((Map<String, Object>) val));
            } else if (val instanceof List) {
                List<Object> cleanedList = new ArrayList<Object>();
                for (Object item : (List<Object>) val) {
                    if (item instanceof Map) {
                        cleanedList.add(stripForbiddenFields((Map<String, Object>) item));
                    } else {
                        cleanedList.add(item);
                    }
                }
                out.put(key, cleanedList);
            } else {
                out.put(key, val);
            }
        }
        return out;
    }
}
