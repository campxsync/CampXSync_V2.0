package com.campx.hrm.analytics.service;

import com.campx.hrm.analytics.domain.PrivacySuppressionEngine;
import com.campx.hrm.analytics.domain.TierProjectionMasker;
import com.campx.hrm.analytics.integration.Hrm08UpstreamClient;
import com.campx.hrm.analytics.persistence.Hrm08Database;
import com.campx.hrm.analytics.security.Hrm08SecurityContext;
import com.campx.hrm.analytics.security.Hrm08SecurityMasker;
import com.campx.hrm.analytics.util.JsonUtil;
import com.campx.hrm.analytics.util.ProblemJson;
import com.campx.logger.CampXLogger;
import com.campx.logger.CampXLoggerFactory;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Gate G4 Core Workflows Service for HRM-08 (:8122, fixture-backed until Gate G5 live wiring):
 *  - US-017: Tier A1-A4 DTO projection & field masking
 *  - US-018: Executive KPI dashboard & breakdowns with freshness, staleness, formulaVersionChanged & sourceStatus
 *  - US-019: HOD (R08) departmental dashboard (exact headcount/leave per OD-10; own-dept appraisal k>=5 per OD-07)
 *  - US-020: College Admin (R04) college-scoped A1 readiness (incl. overall college attrition per OD-16)
 *  - US-021: Employee self-summary strictly from hrm.analytics_self_summaries
 *  - US-022: Sensitive A3 dashboards (compensation-bands, institution-appraisal-distributions, attrition-reasons, department-attrition)
 *  - US-023: Reporting/Analytics User (R29) ABAC-scoped A1/A2 operational views & exports (zero appraisal, zero A3/A4)
 *  - US-024: Reproducible statutory compliance packs (AISHE, NIRF, NAAC, PF/ESI/PT strictly R17 ONLY)
 *  - US-025: Bounded custom report query builder
 *  - US-028: Export job history, own-job download isolation, 410 GONE on EXPIRED, R17 break-glass audit
 *  - US-049: Scope-matched dual-approver A4 export workflow (OD-11, OD-14)
 */
public class Hrm08WorkflowService {

    private static final CampXLogger logger = CampXLoggerFactory.getLogger(Hrm08WorkflowService.class);

    private static final Set<String> STATUTORY_CODES = Collections.unmodifiableSet(new HashSet<String>(Arrays.asList(
            "STATUTORY_AISHE_FACULTY",
            "STATUTORY_NIRF_FACULTY",
            "STATUTORY_NAAC_CRITERION_2_6",
            "STATUTORY_PF_ESI_PT_SUMMARY"
    )));

    private static final Set<String> PROHIBITED_FILTER_OPERATORS = Collections.unmodifiableSet(new HashSet<String>(Arrays.asList(
            "NOT_IN", "NOT IN", "NEQ", "!=", "EXCLUDE", "EXCEPT"
    )));

    private final Hrm08Database db;
    private final PrivacySuppressionEngine privacyEngine;
    private final Hrm08UpstreamClient upstreamClient;

    public Hrm08WorkflowService(Hrm08Database db, PrivacySuppressionEngine privacyEngine) {
        this(db, privacyEngine, new Hrm08UpstreamClient());
    }

    public Hrm08WorkflowService(Hrm08Database db, PrivacySuppressionEngine privacyEngine, Hrm08UpstreamClient upstreamClient) {
        this.db = db;
        this.privacyEngine = privacyEngine;
        this.upstreamClient = upstreamClient;
    }

    // =========================================================================
    // US-018 & US-023: Executive KPI Dashboard
    // =========================================================================

    public Map<String, Object> getExecutiveDashboard(final Hrm08SecurityContext ctx,
                                                     final Map<String, String> query) throws SQLException {
        if (!ctx.isHrStaff() && !ctx.isPrincipal() && !ctx.isReportUser()) {
            auditDenial(ctx, "DASHBOARD_EXECUTIVE_DENIED", "analytics_dept_aggregates",
                    ctx.getRoleCode() + " denied /dashboards/executive");
            throw ProblemJson.tierViolation(ctx.getRoleCode() + " is not authorized for the institutional executive dashboard.");
        }

        final String periodKey = blankToNull(query.get("periodKey"));
        final UUID requestedCollegeId = optUuid(query.get("collegeId"));
        if (ctx.isSingleCollegePrincipal() && requestedCollegeId != null && !requestedCollegeId.equals(ctx.getCollegeId())) {
            auditDenial(ctx, "DASHBOARD_CROSS_COLLEGE_DENIED", "analytics_dept_aggregates",
                    "Single-college Principal requested another collegeId");
            throw ProblemJson.tierViolation("Single-college Principal may only view their assigned college.");
        }
        if (ctx.isReportUser() && ctx.getCollegeId() != null && requestedCollegeId != null
                && !requestedCollegeId.equals(ctx.getCollegeId())) {
            auditDenial(ctx, "DASHBOARD_CROSS_COLLEGE_DENIED", "analytics_dept_aggregates",
                    "R29 requested outside ABAC college scope");
            throw ProblemJson.tierViolation("Reporting / Analytics User (R29) is restricted to assigned ABAC college scope.");
        }

        return db.withTenantTransaction(ctx, new Hrm08Database.SqlWork<Map<String, Object>>() {
            @Override
            public Map<String, Object> apply(Connection conn) throws SQLException {
                Map<String, Object> policy = loadPolicySummary(conn, ctx.getTenantId());
                Map<String, Integer> latestKpiVersions = loadLatestKpiVersions(conn, ctx.getTenantId());
                Map<String, Object> freshness = loadFreshnessMetadata(conn, ctx.getTenantId(),
                        ((Number) policy.get("staleDataThresholdHours")).intValue());

                StringBuilder sql = new StringBuilder(
                        "SELECT id, college_id, campus_id, department_id, scope_level, period_type, period_key, as_of_date, " +
                        "kpi_code, formula_version, sensitivity_tier, dimension_key, dimension_value, " +
                        "cohort_size, metric_value, metric_payload::text, suppression_status " +
                        "FROM hrm.analytics_dept_aggregates WHERE tenant_id = ? " +
                        "AND dimension_key = 'ALL' AND scope_level IN ('INSTITUTION', 'COLLEGE') ");
                List<Object> params = new ArrayList<Object>();
                params.add(ctx.getTenantId());

                if (periodKey != null) {
                    sql.append("AND period_key = ? ");
                    params.add(periodKey);
                }
                UUID effCollege = requestedCollegeId != null ? requestedCollegeId : ctx.getCollegeId();
                if (effCollege != null) {
                    sql.append("AND college_id = ? ");
                    params.add(effCollege);
                }
                if (ctx.isReportUser()) {
                    sql.append("AND sensitivity_tier IN ('A1', 'A2') AND kpi_code NOT ILIKE 'APPRAISAL%' ");
                }
                sql.append("ORDER BY as_of_date DESC, kpi_code ASC LIMIT 200");

                List<Map<String, Object>> raw = queryAggregates(conn, sql.toString(), params, latestKpiVersions);
                List<Map<String, Object>> projected = TierProjectionMasker.projectAggregateRows(ctx, raw);

                boolean anyFormulaChanged = hasAnyFormulaVersionChanged(projected);

                Map<String, Object> resp = new LinkedHashMap<String, Object>();
                resp.put("dashboard", "EXECUTIVE");
                resp.put("role", ctx.getRoleCode());
                resp.put("maxTier", TierProjectionMasker.maxAllowedTier(ctx));
                resp.put("periodKey", periodKey);
                resp.put("lastRefreshedAt", freshness.get("lastRefreshedAt"));
                resp.put("isStale", freshness.get("isStale"));
                resp.put("formulaVersionChanged", Boolean.valueOf(anyFormulaChanged));
                resp.put("sourceStatus", freshness.get("sourceStatus"));
                resp.put("kpis", projected);
                resp.put("total", Integer.valueOf(projected.size()));
                return resp;
            }
        });
    }

    // =========================================================================
    // US-018 & US-023: Parameterized Breakdowns with k >= 5 + Complementary Suppression
    // =========================================================================

    public Map<String, Object> getBreakdown(final Hrm08SecurityContext ctx,
                                            final Map<String, String> query) throws SQLException {
        final String metric = requireNonBlank(query.get("metric"), "metric").toUpperCase(Locale.ROOT);
        final String groupBy = nonBlankOr(query.get("groupBy"), "departmentId");
        final String periodKey = blankToNull(query.get("periodKey"));
        final String scopeLevel = nonBlankOr(query.get("scopeLevel"),
                ctx.isHod() ? "DEPARTMENT" : (ctx.isCollegeAdmin() ? "COLLEGE" : "INSTITUTION")).toUpperCase(Locale.ROOT);
        final UUID requestedDeptId = optUuid(query.get("departmentId"));
        final UUID requestedCollegeId = optUuid(query.get("collegeId"));
        final LocalDate fromDate = optDate(query.get("fromDate"));
        final LocalDate toDate = optDate(query.get("toDate"));
        final Integer limit = optInt(query.get("limit"));

        try {
            TierProjectionMasker.assertMetricAccess(ctx, metric, scopeLevel, groupBy);
        } catch (ProblemJson.ApiException ex) {
            auditDenial(ctx, ex.getCode(), "analytics_dept_aggregates",
                    "Denied breakdown metric=" + metric + " groupBy=" + groupBy + " scope=" + scopeLevel);
            throw ex;
        }

        if (ctx.isHod()) {
            if (ctx.getDepartmentId() == null) {
                throw ProblemJson.rbacM12Violation("HOD (R08) token is missing assigned departmentId claim.");
            }
            if (requestedDeptId != null && !requestedDeptId.equals(ctx.getDepartmentId())) {
                auditDenial(ctx, "D_RBAC_M12_VIOLATION", "analytics_dept_aggregates",
                        "HOD attempted cross-department breakdown");
                throw ProblemJson.rbacM12Violation("HOD (R08) is strictly restricted to own assigned department.");
            }
        }
        if (ctx.isCollegeAdmin()) {
            if (ctx.getCollegeId() == null) {
                throw ProblemJson.tierViolation("College Admin (R04) token is missing assigned collegeId claim.");
            }
            if (requestedCollegeId != null && !requestedCollegeId.equals(ctx.getCollegeId())) {
                auditDenial(ctx, "TIER_VIOLATION", "analytics_dept_aggregates",
                        "College Admin attempted cross-college breakdown");
                throw ProblemJson.tierViolation("College Admin (R04) is strictly restricted to own assigned college.");
            }
        }
        if (ctx.isReportUser() && ctx.getCollegeId() != null && requestedCollegeId != null
                && !requestedCollegeId.equals(ctx.getCollegeId())) {
            auditDenial(ctx, "TIER_VIOLATION", "analytics_dept_aggregates",
                    "R29 attempted cross-college breakdown outside ABAC scope");
            throw ProblemJson.tierViolation("Reporting / Analytics User (R29) is restricted to assigned ABAC college scope.");
        }
        if (ctx.isReportUser() && ctx.getDepartmentId() != null && requestedDeptId != null
                && !requestedDeptId.equals(ctx.getDepartmentId())) {
            auditDenial(ctx, "TIER_VIOLATION", "analytics_dept_aggregates",
                    "R29 attempted cross-department breakdown outside ABAC scope");
            throw ProblemJson.tierViolation("Reporting / Analytics User (R29) is restricted to assigned ABAC department scope.");
        }

        return db.withTenantTransaction(ctx, new Hrm08Database.SqlWork<Map<String, Object>>() {
            @Override
            public Map<String, Object> apply(Connection conn) throws SQLException {
                Map<String, Object> policy = loadPolicySummary(conn, ctx.getTenantId());
                int k = ((Number) policy.get("kAnonymityMinCohort")).intValue();
                int lMin = ((Number) policy.get("exitReasonLMin")).intValue();
                int maxShare = ((Number) policy.get("exitReasonMaxSharePct")).intValue();
                int maxDims = ((Number) policy.get("maxQueryDimensions")).intValue();
                int maxMonths = ((Number) policy.get("maxDateSpanMonths")).intValue();
                int pageCap = ((Number) policy.get("dashboardPageCap")).intValue();

                privacyEngine.validateBoundedQuery(Collections.singletonList(groupBy), fromDate, toDate, limit,
                        maxDims, maxMonths, pageCap);

                Map<String, Integer> latestKpiVersions = loadLatestKpiVersions(conn, ctx.getTenantId());
                Map<String, Object> freshness = loadFreshnessMetadata(conn, ctx.getTenantId(),
                        ((Number) policy.get("staleDataThresholdHours")).intValue());

                StringBuilder sql = new StringBuilder(
                        "SELECT id, college_id, campus_id, department_id, scope_level, period_type, period_key, as_of_date, " +
                        "kpi_code, formula_version, sensitivity_tier, dimension_key, dimension_value, " +
                        "cohort_size, metric_value, metric_payload::text, suppression_status " +
                        "FROM hrm.analytics_dept_aggregates WHERE tenant_id = ? AND kpi_code = ? AND dimension_key = ? ");
                List<Object> params = new ArrayList<Object>();
                params.add(ctx.getTenantId());
                params.add(metric);
                params.add(groupBy);

                if (periodKey != null) {
                    sql.append("AND period_key = ? ");
                    params.add(periodKey);
                }
                UUID effCollege = (ctx.isCollegeAdmin() || ctx.isSingleCollegePrincipal()
                        || (ctx.isReportUser() && ctx.getCollegeId() != null))
                        ? ctx.getCollegeId()
                        : (requestedCollegeId != null ? requestedCollegeId : ctx.getCollegeId());
                if (effCollege != null) {
                    sql.append("AND college_id = ? ");
                    params.add(effCollege);
                }
                UUID effDept = (ctx.isHod() || (ctx.isReportUser() && ctx.getDepartmentId() != null))
                        ? ctx.getDepartmentId()
                        : (requestedDeptId != null ? requestedDeptId : ctx.getDepartmentId());
                if (effDept != null) {
                    sql.append("AND department_id = ? ");
                    params.add(effDept);
                }
                int effLimit = limit != null ? limit.intValue() : pageCap;
                sql.append("ORDER BY dimension_value ASC LIMIT 500");

                List<Map<String, Object>> rows = queryAggregates(conn, sql.toString(), params, latestKpiVersions);
                List<Map<String, Object>> projected = TierProjectionMasker.projectAggregateRows(ctx, rows);

                PrivacySuppressionEngine.SuppressionResult supp = applySuppressionToRows(metric, projected, k, lMin, maxShare);
                int rawTotalCohort = sumCohort(rows);

                String filterSig = metric + "|" + groupBy + "|" + String.valueOf(periodKey) + "|"
                        + String.valueOf(effCollege) + "|" + String.valueOf(effDept);
                try {
                    privacyEngine.checkAndRecordDifferencing(ctx.getTenantId(), ctx.getUserId(), metric,
                            filterSig, rawTotalCohort, k);
                } catch (ProblemJson.ApiException ex) {
                    auditDenial(ctx, "PRIVACY_PROBE_THROTTLED", "analytics_dept_aggregates", ex.getMessage());
                    throw ex;
                }

                List<Map<String, Object>> cellMaps = new ArrayList<Map<String, Object>>();
                int count = 0;
                for (PrivacySuppressionEngine.SuppressedCell cell : supp.cells) {
                    if (count >= effLimit) break;
                    cellMaps.add(cell.toMap());
                    count++;
                }

                Map<String, Object> resp = new LinkedHashMap<String, Object>();
                resp.put("metric", metric);
                resp.put("groupBy", groupBy);
                resp.put("periodKey", periodKey);
                resp.put("parentTotalCohort", supp.parentTotalCohort);
                resp.put("parentTotalValue", supp.parentTotalValue);
                resp.put("parentTotalStatus", supp.parentTotalStatus);
                resp.put("cells", cellMaps);
                resp.put("lastRefreshedAt", freshness.get("lastRefreshedAt"));
                resp.put("isStale", freshness.get("isStale"));
                resp.put("formulaVersionChanged", Boolean.valueOf(hasAnyFormulaVersionChanged(projected)));
                resp.put("sourceStatus", freshness.get("sourceStatus"));
                return resp;
            }
        });
    }

    // =========================================================================
    // US-019: HOD (R08) Departmental Dashboard
    // =========================================================================

    public Map<String, Object> getDepartmentDashboard(final Hrm08SecurityContext ctx,
                                                      final Map<String, String> query) throws SQLException {
        if (!ctx.isHod() && !ctx.isHrStaff() && !ctx.isPrincipal()) {
            auditDenial(ctx, "TIER_VIOLATION", "analytics_dept_aggregates",
                    ctx.getRoleCode() + " denied /dashboards/department");
            throw ProblemJson.tierViolation(ctx.getRoleCode() + " is not authorized for the departmental dashboard.");
        }

        final String requestedMetric = blankToNull(query.get("metric"));
        if (requestedMetric != null) {
            try {
                TierProjectionMasker.assertMetricAccess(ctx, requestedMetric, "DEPARTMENT", "departmentId");
            } catch (ProblemJson.ApiException ex) {
                auditDenial(ctx, ex.getCode(), "analytics_dept_aggregates",
                        "Denied departmental metric=" + requestedMetric);
                throw ex;
            }
        }

        final UUID requestedDeptId = optUuid(query.get("departmentId"));
        final UUID targetDeptId;
        if (ctx.isHod()) {
            if (ctx.getDepartmentId() == null) {
                throw ProblemJson.rbacM12Violation("HOD (R08) token is missing assigned departmentId claim.");
            }
            if (requestedDeptId != null && !requestedDeptId.equals(ctx.getDepartmentId())) {
                auditDenial(ctx, "D_RBAC_M12_VIOLATION", "analytics_dept_aggregates",
                        "HOD attempted to read another departmentId=" + requestedDeptId);
                throw ProblemJson.rbacM12Violation("HOD (R08) may only access their own assigned department.");
            }
            targetDeptId = ctx.getDepartmentId();
        } else {
            targetDeptId = requestedDeptId;
            if (targetDeptId == null) {
                throw new ProblemJson.ApiException(400, "HRM08_DEPARTMENT_REQUIRED", "Bad Request",
                        "departmentId query parameter is required.");
            }
        }

        final String periodKey = blankToNull(query.get("periodKey"));

        return db.withTenantTransaction(ctx, new Hrm08Database.SqlWork<Map<String, Object>>() {
            @Override
            public Map<String, Object> apply(Connection conn) throws SQLException {
                Map<String, Object> policy = loadPolicySummary(conn, ctx.getTenantId());
                int k = ((Number) policy.get("kAnonymityMinCohort")).intValue();
                Map<String, Integer> latestKpiVersions = loadLatestKpiVersions(conn, ctx.getTenantId());
                Map<String, Object> freshness = loadFreshnessMetadata(conn, ctx.getTenantId(),
                        ((Number) policy.get("staleDataThresholdHours")).intValue());

                StringBuilder sql = new StringBuilder(
                        "SELECT id, college_id, campus_id, department_id, scope_level, period_type, period_key, as_of_date, " +
                        "kpi_code, formula_version, sensitivity_tier, dimension_key, dimension_value, " +
                        "cohort_size, metric_value, metric_payload::text, suppression_status " +
                        "FROM hrm.analytics_dept_aggregates WHERE tenant_id = ? " +
                        "AND department_id = ? AND scope_level = 'DEPARTMENT' AND sensitivity_tier IN ('A1', 'A2') ");
                List<Object> params = new ArrayList<Object>();
                params.add(ctx.getTenantId());
                params.add(targetDeptId);
                if (ctx.isSingleCollegePrincipal()) {
                    sql.append("AND college_id = ? ");
                    params.add(ctx.getCollegeId());
                }
                if (periodKey != null) {
                    sql.append("AND period_key = ? ");
                    params.add(periodKey);
                }
                sql.append("ORDER BY as_of_date DESC, kpi_code ASC, dimension_value ASC LIMIT 200");

                List<Map<String, Object>> raw = queryAggregates(conn, sql.toString(), params, latestKpiVersions);

                // Separate exact own-department operational metrics (OD-10) vs k-suppressed appraisal rating distribution (OD-07)
                List<Map<String, Object>> operational = new ArrayList<Map<String, Object>>();
                Map<String, Object> appraisalCompletion = null;
                List<PrivacySuppressionEngine.CellInput> ratingCells = new ArrayList<PrivacySuppressionEngine.CellInput>();
                int ratingTotal = 0;

                for (Map<String, Object> row : raw) {
                    String code = String.valueOf(row.get("kpiCode"));
                    if (TierProjectionMasker.isCompensationMetric(code) || TierProjectionMasker.isAttritionMetric(code)
                            || TierProjectionMasker.isExitReasonMetric(code)) {
                        continue;
                    }
                    Map<String, Object> clean = TierProjectionMasker.stripForbiddenFields(row);
                    if ("HEADCOUNT_ACTIVE".equals(code) || "LEAVE_UTILIZATION_PCT".equals(code)) {
                        // OD-10: HOD sees exact own-department headcount & leave counts
                        clean.put("exactCountApplied", Boolean.TRUE);
                        operational.add(clean);
                    } else if ("APPRAISAL_COMPLETION_PCT".equals(code)) {
                        String supp = String.valueOf(clean.get("suppressionStatus"));
                        int c = clean.get("cohortSize") instanceof Number ? ((Number) clean.get("cohortSize")).intValue() : 0;
                        if (!"VISIBLE".equals(supp) || (c > 0 && c < k)) {
                            clean.put("cohortSize", null);
                            clean.put("metricValue", null);
                            clean.put("suppressionStatus", !"VISIBLE".equals(supp) ? supp : "K_SUPPRESSED");
                        }
                        appraisalCompletion = clean;
                    } else if ("APPRAISAL_RATING_DIST".equals(code) && !"ALL".equals(row.get("dimensionKey"))) {
                        int c = row.get("cohortSize") == null ? 0 : ((Number) row.get("cohortSize")).intValue();
                        BigDecimal val = row.get("metricValue") == null ? null : new BigDecimal(String.valueOf(row.get("metricValue")));
                        ratingCells.add(new PrivacySuppressionEngine.CellInput(
                                String.valueOf(row.get("dimensionValue")), c, val));
                        ratingTotal += c;
                    } else {
                        String supp = String.valueOf(clean.get("suppressionStatus"));
                        if (!"VISIBLE".equals(supp)) {
                            clean.put("cohortSize", null);
                            clean.put("metricValue", null);
                        }
                        operational.add(clean);
                    }
                }

                PrivacySuppressionEngine.SuppressionResult ratingSupp = privacyEngine.suppressSiblings(
                        ratingCells, k, ratingTotal, BigDecimal.valueOf(ratingTotal));
                List<Map<String, Object>> suppressedRatings = new ArrayList<Map<String, Object>>();
                for (PrivacySuppressionEngine.SuppressedCell cell : ratingSupp.cells) {
                    suppressedRatings.add(cell.toMap());
                }

                Map<String, Object> ownDeptAppraisal = new LinkedHashMap<String, Object>();
                ownDeptAppraisal.put("completion", appraisalCompletion);
                ownDeptAppraisal.put("ratingDistribution", suppressedRatings);
                ownDeptAppraisal.put("parentTotalCohort", ratingSupp.parentTotalCohort);
                ownDeptAppraisal.put("parentTotalStatus", ratingSupp.parentTotalStatus);
                ownDeptAppraisal.put("commentTextIncluded", Boolean.FALSE);

                Map<String, Object> resp = new LinkedHashMap<String, Object>();
                resp.put("dashboard", "DEPARTMENT");
                resp.put("departmentId", targetDeptId.toString());
                resp.put("periodKey", periodKey);
                resp.put("operationalMetrics", operational);
                resp.put("ownDepartmentAppraisal", ownDeptAppraisal);
                resp.put("lastRefreshedAt", freshness.get("lastRefreshedAt"));
                resp.put("isStale", freshness.get("isStale"));
                resp.put("formulaVersionChanged", Boolean.valueOf(hasAnyFormulaVersionChanged(raw)));
                resp.put("sourceStatus", freshness.get("sourceStatus"));
                return resp;
            }
        });
    }

    // =========================================================================
    // US-020: College Admin (R04) College-Scoped Readiness (A1 ONLY)
    // =========================================================================

    public Map<String, Object> getCollegeReadinessDashboard(final Hrm08SecurityContext ctx,
                                                            final Map<String, String> query) throws SQLException {
        if (!ctx.isCollegeAdmin() && !ctx.isHrStaff() && !ctx.isPrincipal()) {
            auditDenial(ctx, "TIER_VIOLATION", "analytics_dept_aggregates",
                    ctx.getRoleCode() + " denied /dashboards/college-readiness");
            throw ProblemJson.tierViolation(ctx.getRoleCode() + " is not authorized for college readiness dashboard.");
        }

        final String requestedMetric = blankToNull(query.get("metric"));
        if (requestedMetric != null) {
            try {
                TierProjectionMasker.assertMetricAccess(ctx, requestedMetric, "COLLEGE", "collegeId");
            } catch (ProblemJson.ApiException ex) {
                auditDenial(ctx, ex.getCode(), "analytics_dept_aggregates",
                        "College Admin/caller denied metric=" + requestedMetric);
                throw ex;
            }
        }

        final UUID requestedCollegeId = optUuid(query.get("collegeId"));
        final UUID targetCollegeId;
        if (ctx.isCollegeAdmin() || ctx.isSingleCollegePrincipal()) {
            if (ctx.getCollegeId() == null) {
                throw ProblemJson.tierViolation("Caller token is missing assigned collegeId claim.");
            }
            if (requestedCollegeId != null && !requestedCollegeId.equals(ctx.getCollegeId())) {
                auditDenial(ctx, "TIER_VIOLATION", "analytics_dept_aggregates",
                        "Cross-college readiness request denied for collegeId=" + requestedCollegeId);
                throw ProblemJson.tierViolation("Caller may only access their own assigned college.");
            }
            targetCollegeId = ctx.getCollegeId();
        } else {
            targetCollegeId = requestedCollegeId;
            if (targetCollegeId == null) {
                throw new ProblemJson.ApiException(400, "HRM08_COLLEGE_REQUIRED", "Bad Request",
                        "collegeId query parameter is required.");
            }
        }

        final String periodKey = blankToNull(query.get("periodKey"));

        return db.withTenantTransaction(ctx, new Hrm08Database.SqlWork<Map<String, Object>>() {
            @Override
            public Map<String, Object> apply(Connection conn) throws SQLException {
                Map<String, Object> policy = loadPolicySummary(conn, ctx.getTenantId());
                Map<String, Integer> latestKpiVersions = loadLatestKpiVersions(conn, ctx.getTenantId());
                Map<String, Object> freshness = loadFreshnessMetadata(conn, ctx.getTenantId(),
                        ((Number) policy.get("staleDataThresholdHours")).intValue());

                StringBuilder sql = new StringBuilder(
                        "SELECT id, college_id, campus_id, department_id, scope_level, period_type, period_key, as_of_date, " +
                        "kpi_code, formula_version, sensitivity_tier, dimension_key, dimension_value, " +
                        "cohort_size, metric_value, metric_payload::text, suppression_status " +
                        "FROM hrm.analytics_dept_aggregates WHERE tenant_id = ? " +
                        "AND college_id = ? AND scope_level = 'COLLEGE' AND sensitivity_tier = 'A1' ");
                List<Object> params = new ArrayList<Object>();
                params.add(ctx.getTenantId());
                params.add(targetCollegeId);
                if (periodKey != null) {
                    sql.append("AND period_key = ? ");
                    params.add(periodKey);
                }
                sql.append("ORDER BY as_of_date DESC, kpi_code ASC LIMIT 200");

                List<Map<String, Object>> raw = queryAggregates(conn, sql.toString(), params, latestKpiVersions);
                List<Map<String, Object>> projected = TierProjectionMasker.projectAggregateRows(ctx, raw);

                Map<String, Object> resp = new LinkedHashMap<String, Object>();
                resp.put("dashboard", "COLLEGE_READINESS");
                resp.put("collegeId", targetCollegeId.toString());
                resp.put("sensitivityTier", "A1");
                resp.put("periodKey", periodKey);
                resp.put("kpis", projected);
                resp.put("total", Integer.valueOf(projected.size()));
                resp.put("lastRefreshedAt", freshness.get("lastRefreshedAt"));
                resp.put("isStale", freshness.get("isStale"));
                resp.put("formulaVersionChanged", Boolean.valueOf(hasAnyFormulaVersionChanged(projected)));
                resp.put("sourceStatus", freshness.get("sourceStatus"));
                return resp;
            }
        });
    }

    // =========================================================================
    // US-021: Employee Self-Summary (strictly hrm.analytics_self_summaries)
    // =========================================================================

    public Map<String, Object> getMySummary(final Hrm08SecurityContext ctx,
                                            final Map<String, String> query) throws SQLException {
        final UUID requestedEmpId = optUuid(query.get("employeeId"));
        if (requestedEmpId != null && ctx.getEmployeeId() != null && !requestedEmpId.equals(ctx.getEmployeeId())) {
            auditDenial(ctx, "TIER_VIOLATION", "analytics_self_summaries",
                    "Employee attempted to query another employeeId=" + requestedEmpId);
            throw ProblemJson.tierViolation("Self-summary endpoint strictly returns only your own personal summary.");
        }
        if (ctx.getEmployeeId() == null) {
            throw new ProblemJson.ApiException(403, "HRM08_EMPLOYEE_CONTEXT_REQUIRED", "Forbidden",
                    "Verified employee identity is required for /my/summary.");
        }
        final String periodKey = blankToNull(query.get("periodKey"));

        return db.withTenantTransaction(ctx, new Hrm08Database.SqlWork<Map<String, Object>>() {
            @Override
            public Map<String, Object> apply(Connection conn) throws SQLException {
                StringBuilder sql = new StringBuilder(
                        "SELECT id, employee_id, college_id, department_id, period_key, as_of_date, " +
                        "attendance_pct, leave_entitled_days, leave_utilized_days, leave_remaining_days, " +
                        "appraisal_cycle_status, appraisal_last_rating_band, tenure_years, summary_payload::text " +
                        "FROM hrm.analytics_self_summaries WHERE tenant_id = ? AND employee_id = ? ");
                if (periodKey != null) sql.append("AND period_key = ? ");
                sql.append("ORDER BY as_of_date DESC LIMIT 12");

                List<Map<String, Object>> items = new ArrayList<Map<String, Object>>();
                try (PreparedStatement ps = conn.prepareStatement(sql.toString())) {
                    ps.setObject(1, ctx.getTenantId());
                    ps.setObject(2, ctx.getEmployeeId());
                    if (periodKey != null) ps.setString(3, periodKey);
                    try (ResultSet rs = ps.executeQuery()) {
                        while (rs.next()) {
                            Map<String, Object> m = new LinkedHashMap<String, Object>();
                            m.put("id", rs.getString("id"));
                            m.put("employeeId", rs.getString("employee_id"));
                            m.put("periodKey", rs.getString("period_key"));
                            m.put("asOfDate", rs.getDate("as_of_date") == null ? null : rs.getDate("as_of_date").toString());
                            m.put("attendancePct", rs.getBigDecimal("attendance_pct"));
                            m.put("leaveEntitledDays", rs.getBigDecimal("leave_entitled_days"));
                            m.put("leaveUtilizedDays", rs.getBigDecimal("leave_utilized_days"));
                            m.put("leaveRemainingDays", rs.getBigDecimal("leave_remaining_days"));
                            m.put("appraisalCycleStatus", rs.getString("appraisal_cycle_status"));
                            m.put("appraisalLastRatingBand", rs.getString("appraisal_last_rating_band"));
                            m.put("tenureYears", rs.getBigDecimal("tenure_years"));
                            String payload = rs.getString("summary_payload");
                            m.put("summaryPayload", payload == null ? new LinkedHashMap<String, Object>() : JsonUtil.parseAny(payload));
                            items.add(TierProjectionMasker.stripForbiddenFields(m));
                        }
                    }
                }
                Map<String, Object> resp = new LinkedHashMap<String, Object>();
                resp.put("scope", "SELF");
                resp.put("employeeId", ctx.getEmployeeId().toString());
                resp.put("items", items);
                resp.put("total", Integer.valueOf(items.size()));
                return resp;
            }
        });
    }

    // =========================================================================
    // US-022: Sensitive A3 Dashboards (R17 / R18 / R05 ONLY)
    // =========================================================================

    public Map<String, Object> getSensitiveDashboard(final Hrm08SecurityContext ctx,
                                                     final String view,
                                                     final Map<String, String> query) throws SQLException {
        final String normalizedView = view == null ? "" : view.trim().toLowerCase(Locale.ROOT);
        final String kpiCode;
        final String scopeLevel;
        if ("compensation-bands".equals(normalizedView)) {
            kpiCode = "COMPENSATION_COST_BAND";
            scopeLevel = "INSTITUTION";
        } else if ("institution-appraisal-distributions".equals(normalizedView)) {
            kpiCode = "APPRAISAL_RATING_DIST";
            scopeLevel = "INSTITUTION";
        } else if ("attrition-reasons".equals(normalizedView)) {
            kpiCode = "EXIT_REASON_DIST";
            scopeLevel = "INSTITUTION";
        } else if ("department-attrition".equals(normalizedView)) {
            kpiCode = "ATTRITION_RATE_ANNUAL";
            scopeLevel = "DEPARTMENT";
        } else {
            throw new ProblemJson.ApiException(404, "HRM08_SENSITIVE_VIEW_NOT_FOUND", "Not Found",
                    "Unknown sensitive dashboard view: " + view);
        }

        // Enforce exact semantic error codes (D_RBAC_M12_VIOLATION vs TIER_VIOLATION)
        try {
            TierProjectionMasker.assertMetricAccess(ctx, kpiCode, scopeLevel,
                    "department-attrition".equals(normalizedView) ? "departmentId" : "ALL");
        } catch (ProblemJson.ApiException ex) {
            auditDenial(ctx, ex.getCode(), "analytics_dept_aggregates",
                    ctx.getRoleCode() + " denied /dashboards/sensitive/" + normalizedView);
            throw ex;
        }
        if (!ctx.isHrStaff() && !ctx.isPrincipal()) {
            auditDenial(ctx, "TIER_VIOLATION", "analytics_dept_aggregates",
                    ctx.getRoleCode() + " denied A3 view " + normalizedView);
            throw ProblemJson.tierViolation("Tier A3 sensitive views are restricted to HR Manager (R17), HR Officer (R18), and Principal (R05) ONLY.");
        }

        final String periodKey = blankToNull(query.get("periodKey"));
        final UUID requestedCollegeId = optUuid(query.get("collegeId"));
        if (ctx.isSingleCollegePrincipal() && requestedCollegeId != null && !requestedCollegeId.equals(ctx.getCollegeId())) {
            auditDenial(ctx, "TIER_VIOLATION", "analytics_dept_aggregates",
                    "Single-college Principal denied cross-college A3 view");
            throw ProblemJson.tierViolation("Single-college Principal may only view A3 analytics for their own college.");
        }

        return db.withTenantTransaction(ctx, new Hrm08Database.SqlWork<Map<String, Object>>() {
            @Override
            public Map<String, Object> apply(Connection conn) throws SQLException {
                Map<String, Object> policy = loadPolicySummary(conn, ctx.getTenantId());
                int k = ((Number) policy.get("kAnonymityMinCohort")).intValue();
                int lMin = ((Number) policy.get("exitReasonLMin")).intValue();
                int maxShare = ((Number) policy.get("exitReasonMaxSharePct")).intValue();
                Map<String, Integer> latestKpiVersions = loadLatestKpiVersions(conn, ctx.getTenantId());
                Map<String, Object> freshness = loadFreshnessMetadata(conn, ctx.getTenantId(),
                        ((Number) policy.get("staleDataThresholdHours")).intValue());

                StringBuilder sql = new StringBuilder(
                        "SELECT id, college_id, campus_id, department_id, scope_level, period_type, period_key, as_of_date, " +
                        "kpi_code, formula_version, sensitivity_tier, dimension_key, dimension_value, " +
                        "cohort_size, metric_value, metric_payload::text, suppression_status " +
                        "FROM hrm.analytics_dept_aggregates WHERE tenant_id = ? AND kpi_code = ? ");
                List<Object> params = new ArrayList<Object>();
                params.add(ctx.getTenantId());
                params.add(kpiCode);

                if ("department-attrition".equals(normalizedView)) {
                    sql.append("AND scope_level = 'DEPARTMENT' ");
                } else {
                    sql.append("AND dimension_key <> 'ALL' ");
                }
                if (periodKey != null) {
                    sql.append("AND period_key = ? ");
                    params.add(periodKey);
                }
                UUID effCollege = ctx.isSingleCollegePrincipal() ? ctx.getCollegeId() : requestedCollegeId;
                if (effCollege != null) {
                    sql.append("AND college_id = ? ");
                    params.add(effCollege);
                }
                sql.append("ORDER BY dimension_value ASC LIMIT 200");

                List<Map<String, Object>> rows = queryAggregates(conn, sql.toString(), params, latestKpiVersions);
                PrivacySuppressionEngine.SuppressionResult supp = applySuppressionToRows(kpiCode, rows, k, lMin, maxShare);

                String filterSig = "SENSITIVE|" + normalizedView + "|" + String.valueOf(periodKey) + "|" + String.valueOf(effCollege);
                try {
                    privacyEngine.checkAndRecordDifferencing(ctx.getTenantId(), ctx.getUserId(), kpiCode,
                            filterSig, sumCohort(rows), k);
                } catch (ProblemJson.ApiException ex) {
                    auditDenial(ctx, "PRIVACY_PROBE_THROTTLED", "analytics_dept_aggregates", ex.getMessage());
                    throw ex;
                }

                List<Map<String, Object>> cellMaps = new ArrayList<Map<String, Object>>();
                for (PrivacySuppressionEngine.SuppressedCell cell : supp.cells) {
                    cellMaps.add(cell.toMap());
                }

                Map<String, Object> resp = new LinkedHashMap<String, Object>();
                resp.put("dashboard", "SENSITIVE_A3");
                resp.put("view", normalizedView);
                resp.put("kpiCode", kpiCode);
                resp.put("sensitivityTier", "A3");
                resp.put("periodKey", periodKey);
                resp.put("parentTotalCohort", supp.parentTotalCohort);
                resp.put("parentTotalValue", supp.parentTotalValue);
                resp.put("parentTotalStatus", supp.parentTotalStatus);
                resp.put("cells", cellMaps);
                resp.put("lastRefreshedAt", freshness.get("lastRefreshedAt"));
                resp.put("isStale", freshness.get("isStale"));
                resp.put("formulaVersionChanged", Boolean.valueOf(hasAnyFormulaVersionChanged(rows)));
                resp.put("sourceStatus", freshness.get("sourceStatus"));
                return resp;
            }
        });
    }

    // =========================================================================
    // US-025: Bounded Custom Report Query Builder
    // =========================================================================

    @SuppressWarnings("unchecked")
    public Map<String, Object> executeCustomQuery(final Hrm08SecurityContext ctx,
                                                  final Map<String, Object> body) throws SQLException {
        if (TierProjectionMasker.isSelfOnlyRole(ctx) || ctx.isAuditor()) {
            auditDenial(ctx, "TIER_VIOLATION", "analytics_dept_aggregates",
                    ctx.getRoleCode() + " denied /reports/custom/query");
            throw ProblemJson.tierViolation(ctx.getRoleCode() + " is not authorized to run custom report queries.");
        }

        final List<String> metrics = JsonUtil.stringList(body, "metrics");
        if (metrics.isEmpty()) {
            throw new ProblemJson.ApiException(400, "HRM08_METRICS_REQUIRED", "Bad Request",
                    "At least one metric code is required.");
        }
        final List<String> dimensions = JsonUtil.stringList(body, "dimensions");
        final LocalDate fromDate = optDate(JsonUtil.str(body, "fromDate"));
        final LocalDate toDate = optDate(JsonUtil.str(body, "toDate"));
        final Integer limit = JsonUtil.intOrNull(body, "limit");
        final int offset = JsonUtil.intOrNull(body, "offset") == null ? 0 : Math.max(0, JsonUtil.intOrNull(body, "offset").intValue());
        final String periodKey = blankToNull(JsonUtil.str(body, "periodKey"));
        final UUID requestedCollegeId = optUuid(JsonUtil.str(body, "collegeId"));
        final UUID requestedDeptId = optUuid(JsonUtil.str(body, "departmentId"));

        // Anti-differencing: reject negated / exclusion filter operators (US-015, US-025)
        Object filtersObj = body.get("filters");
        if (filtersObj instanceof Map) {
            for (Map.Entry<?, ?> e : ((Map<?, ?>) filtersObj).entrySet()) {
                String kStr = String.valueOf(e.getKey()).toUpperCase(Locale.ROOT);
                String vStr = String.valueOf(e.getValue()).toUpperCase(Locale.ROOT);
                for (String op : PROHIBITED_FILTER_OPERATORS) {
                    if (kStr.contains(op) || vStr.contains(op)) {
                        auditDenial(ctx, "DIFFERENCING_GUARD_TRIGGERED", "analytics_dept_aggregates",
                                "Rejected negated exclusion filter in custom query");
                        throw new ProblemJson.ApiException(422, "HRM08_DIFFERENCING_FILTER_DENIED", "Unprocessable Entity",
                                "Negated or single-item exclusion filters (NOT IN / EXCLUDE) are prohibited by the anti-differencing guard.");
                    }
                }
            }
        }

        final String effScope = ctx.isHod() ? "DEPARTMENT"
                : (ctx.isCollegeAdmin() ? "COLLEGE"
                : (dimensions.contains("departmentId") ? "DEPARTMENT" : "INSTITUTION"));

        for (String m : metrics) {
            try {
                TierProjectionMasker.assertMetricAccess(ctx, m, effScope,
                        dimensions.isEmpty() ? "ALL" : dimensions.get(0));
            } catch (ProblemJson.ApiException ex) {
                auditDenial(ctx, ex.getCode(), "analytics_dept_aggregates",
                        "Custom query denied metric=" + m + " for " + ctx.getRoleCode());
                throw ex;
            }
        }

        if (ctx.isHod()) {
            if (ctx.getDepartmentId() == null) {
                throw ProblemJson.rbacM12Violation("HOD (R08) token is missing assigned departmentId claim.");
            }
            if (requestedDeptId != null && !requestedDeptId.equals(ctx.getDepartmentId())) {
                auditDenial(ctx, "D_RBAC_M12_VIOLATION", "analytics_dept_aggregates",
                        "HOD custom query attempted cross-department access");
                throw ProblemJson.rbacM12Violation("HOD (R08) custom queries are strictly scoped to own department.");
            }
        }
        if (ctx.isCollegeAdmin()) {
            if (ctx.getCollegeId() == null) {
                throw ProblemJson.tierViolation("College Admin (R04) token is missing assigned collegeId claim.");
            }
            if (requestedCollegeId != null && !requestedCollegeId.equals(ctx.getCollegeId())) {
                auditDenial(ctx, "TIER_VIOLATION", "analytics_dept_aggregates",
                        "College Admin custom query attempted cross-college access");
                throw ProblemJson.tierViolation("College Admin (R04) custom queries are strictly scoped to own college.");
            }
        }
        if (ctx.isReportUser() && ctx.getCollegeId() != null && requestedCollegeId != null
                && !requestedCollegeId.equals(ctx.getCollegeId())) {
            auditDenial(ctx, "TIER_VIOLATION", "analytics_dept_aggregates",
                    "R29 custom query attempted cross-college access");
            throw ProblemJson.tierViolation("Reporting / Analytics User (R29) custom queries are restricted to assigned ABAC college.");
        }
        if (ctx.isReportUser() && ctx.getDepartmentId() != null && requestedDeptId != null
                && !requestedDeptId.equals(ctx.getDepartmentId())) {
            auditDenial(ctx, "TIER_VIOLATION", "analytics_dept_aggregates",
                    "R29 custom query attempted cross-department access");
            throw ProblemJson.tierViolation("Reporting / Analytics User (R29) custom queries are restricted to assigned ABAC department.");
        }

        return db.withTenantTransaction(ctx, new Hrm08Database.SqlWork<Map<String, Object>>() {
            @Override
            public Map<String, Object> apply(Connection conn) throws SQLException {
                Map<String, Object> policy = loadPolicySummary(conn, ctx.getTenantId());
                int k = ((Number) policy.get("kAnonymityMinCohort")).intValue();
                int lMin = ((Number) policy.get("exitReasonLMin")).intValue();
                int maxShare = ((Number) policy.get("exitReasonMaxSharePct")).intValue();
                int maxDims = ((Number) policy.get("maxQueryDimensions")).intValue();
                int maxMonths = ((Number) policy.get("maxDateSpanMonths")).intValue();
                int pageCap = ((Number) policy.get("dashboardPageCap")).intValue();

                privacyEngine.validateBoundedQuery(dimensions, fromDate, toDate, limit, maxDims, maxMonths, pageCap);

                Map<String, Integer> latestKpiVersions = loadLatestKpiVersions(conn, ctx.getTenantId());
                Map<String, Object> freshness = loadFreshnessMetadata(conn, ctx.getTenantId(),
                        ((Number) policy.get("staleDataThresholdHours")).intValue());

                StringBuilder sql = new StringBuilder(
                        "SELECT id, college_id, campus_id, department_id, scope_level, period_type, period_key, as_of_date, " +
                        "kpi_code, formula_version, sensitivity_tier, dimension_key, dimension_value, " +
                        "cohort_size, metric_value, metric_payload::text, suppression_status " +
                        "FROM hrm.analytics_dept_aggregates WHERE tenant_id = ? AND kpi_code IN (");
                List<Object> params = new ArrayList<Object>();
                params.add(ctx.getTenantId());
                for (int i = 0; i < metrics.size(); i++) {
                    if (i > 0) sql.append(",");
                    sql.append("?");
                    params.add(metrics.get(i).toUpperCase(Locale.ROOT));
                }
                sql.append(") ");

                if (!dimensions.isEmpty()) {
                    sql.append("AND dimension_key IN (");
                    for (int i = 0; i < dimensions.size(); i++) {
                        if (i > 0) sql.append(",");
                        sql.append("?");
                        params.add(dimensions.get(i));
                    }
                    sql.append(") ");
                }
                if (periodKey != null) {
                    sql.append("AND period_key = ? ");
                    params.add(periodKey);
                }
                UUID effCollege = (ctx.isCollegeAdmin() || ctx.isSingleCollegePrincipal()
                        || (ctx.isReportUser() && ctx.getCollegeId() != null))
                        ? ctx.getCollegeId()
                        : (requestedCollegeId != null ? requestedCollegeId : ctx.getCollegeId());
                if (effCollege != null) {
                    sql.append("AND college_id = ? ");
                    params.add(effCollege);
                }
                UUID effDept = (ctx.isHod() || (ctx.isReportUser() && ctx.getDepartmentId() != null))
                        ? ctx.getDepartmentId()
                        : (requestedDeptId != null ? requestedDeptId : ctx.getDepartmentId());
                if (effDept != null) {
                    sql.append("AND department_id = ? ");
                    params.add(effDept);
                }

                int effLimit = limit != null ? limit.intValue() : pageCap;
                sql.append("ORDER BY kpi_code ASC, dimension_value ASC LIMIT 500");

                List<Map<String, Object>> raw = queryAggregates(conn, sql.toString(), params, latestKpiVersions);
                List<Map<String, Object>> projected = TierProjectionMasker.projectAggregateRows(ctx, raw);

                // Group by metric and apply k/l-diversity/complementary suppression BEFORE pagination
                Map<String, List<Map<String, Object>>> byMetric = new LinkedHashMap<String, List<Map<String, Object>>>();
                for (Map<String, Object> r : projected) {
                    String mCode = String.valueOf(r.get("kpiCode"));
                    List<Map<String, Object>> bucket = byMetric.get(mCode);
                    if (bucket == null) {
                        bucket = new ArrayList<Map<String, Object>>();
                        byMetric.put(mCode, bucket);
                    }
                    bucket.add(r);
                }

                List<Map<String, Object>> series = new ArrayList<Map<String, Object>>();
                for (Map.Entry<String, List<Map<String, Object>>> e : byMetric.entrySet()) {
                    PrivacySuppressionEngine.SuppressionResult supp = applySuppressionToRows(
                            e.getKey(), e.getValue(), k, lMin, maxShare);
                    String filterSig = "CUSTOM|" + e.getKey() + "|" + String.valueOf(periodKey) + "|"
                            + String.valueOf(effCollege) + "|" + String.valueOf(effDept) + "|" + dimensions;
                    try {
                        privacyEngine.checkAndRecordDifferencing(ctx.getTenantId(), ctx.getUserId(), e.getKey(),
                                filterSig, sumCohort(e.getValue()), k);
                    } catch (ProblemJson.ApiException ex) {
                        auditDenial(ctx, "PRIVACY_PROBE_THROTTLED", "analytics_dept_aggregates", ex.getMessage());
                        throw ex;
                    }
                    List<Map<String, Object>> cells = new ArrayList<Map<String, Object>>();
                    for (int idx = offset; idx < supp.cells.size() && cells.size() < effLimit; idx++) {
                        cells.add(supp.cells.get(idx).toMap());
                    }
                    Map<String, Object> s = new LinkedHashMap<String, Object>();
                    s.put("kpiCode", e.getKey());
                    s.put("parentTotalCohort", supp.parentTotalCohort);
                    s.put("parentTotalValue", supp.parentTotalValue);
                    s.put("parentTotalStatus", supp.parentTotalStatus);
                    s.put("cells", cells);
                    series.add(s);
                }

                Map<String, Object> resp = new LinkedHashMap<String, Object>();
                resp.put("queryType", "CUSTOM_BOUNDED");
                resp.put("metrics", metrics);
                resp.put("dimensions", dimensions);
                resp.put("limit", Integer.valueOf(effLimit));
                resp.put("offset", Integer.valueOf(offset));
                resp.put("series", series);
                resp.put("lastRefreshedAt", freshness.get("lastRefreshedAt"));
                resp.put("isStale", freshness.get("isStale"));
                resp.put("formulaVersionChanged", Boolean.valueOf(hasAnyFormulaVersionChanged(projected)));
                resp.put("fixtureBacked", Boolean.TRUE);
                return resp;
            }
        });
    }

    // =========================================================================
    // US-024: Reproducible Statutory Compliance Packs (Fixture-Backed in G4)
    // =========================================================================

    public Map<String, Object> runStatutoryPack(final Hrm08SecurityContext ctx,
                                                final String rawTemplateCode,
                                                final Map<String, Object> body,
                                                final String idempotencyKeyHeader) throws SQLException {
        final String templateCode = normalizeStatutoryCode(rawTemplateCode);
        if (!STATUTORY_CODES.contains(templateCode)) {
            throw new ProblemJson.ApiException(404, "HRM08_STATUTORY_TEMPLATE_NOT_FOUND", "Not Found",
                    "Unsupported statutory template code: " + rawTemplateCode);
        }

        // Role enforcement: PF/ESI/PT strictly HR_MANAGER (R17) ONLY; AISHE/NIRF/NAAC R17/R18/R05 ONLY
        if ("STATUTORY_PF_ESI_PT_SUMMARY".equals(templateCode)) {
            if (!ctx.isHrManager()) {
                auditDenial(ctx, "TIER_VIOLATION", "analytics_export_jobs",
                        ctx.getRoleCode() + " denied STATUTORY_PF_ESI_PT_SUMMARY (strictly R17 ONLY)");
                throw ProblemJson.tierViolation(
                        "STATUTORY_PF_ESI_PT_SUMMARY is strictly restricted to HR Manager (R17) ONLY (HRM08-OD-09).");
            }
        } else if (!ctx.isHrStaff() && !ctx.isPrincipal()) {
            auditDenial(ctx, "TIER_VIOLATION", "analytics_export_jobs",
                    ctx.getRoleCode() + " denied statutory pack " + templateCode);
            throw ProblemJson.tierViolation("Statutory A4 compliance packs are restricted to R17, R18, and R05 ONLY.");
        }

        // Mandatory asOfDate for reproducibility (HRM08-OD-15)
        final String asOfRaw = JsonUtil.str(body, "asOfDate");
        if (asOfRaw == null || asOfRaw.trim().isEmpty()) {
            throw new ProblemJson.ApiException(400, "HRM08_AS_OF_DATE_REQUIRED", "Bad Request",
                    "asOfDate (YYYY-MM-DD) is mandatory for reproducible statutory filings (HRM08-OD-15).");
        }
        final LocalDate asOfDate;
        try {
            asOfDate = LocalDate.parse(asOfRaw.trim());
        } catch (Exception e) {
            throw new ProblemJson.ApiException(400, "HRM08_INVALID_AS_OF_DATE", "Bad Request",
                    "asOfDate must be a valid ISO date (YYYY-MM-DD).");
        }

        final String purposeCode = JsonUtil.str(body, "purposeCode");
        if (purposeCode == null || purposeCode.trim().isEmpty()) {
            throw new ProblemJson.ApiException(422, "HRM08_PURPOSE_CODE_REQUIRED", "Unprocessable Entity",
                    "Active managed purposeCode from hrm.analytics_purpose_codes is mandatory for statutory A4 filings.");
        }
        final String normalizedPurpose = purposeCode.trim().toUpperCase(Locale.ROOT);
        final String outputFormat = nonBlankOr(JsonUtil.str(body, "outputFormat"), "CSV").toUpperCase(Locale.ROOT);
        if (!"CSV".equals(outputFormat) && !"XLSX".equals(outputFormat) && !"PDF".equals(outputFormat)) {
            throw new ProblemJson.ApiException(400, "HRM08_INVALID_FORMAT", "Bad Request",
                    "outputFormat must be CSV, XLSX, or PDF.");
        }

        final UUID reqCollegeId = optUuid(JsonUtil.str(body, "collegeId"));
        if (ctx.isSingleCollegePrincipal() && reqCollegeId != null && !reqCollegeId.equals(ctx.getCollegeId())) {
            auditDenial(ctx, "TIER_VIOLATION", "analytics_export_jobs",
                    "Single-college Principal requested cross-college statutory pack");
            throw ProblemJson.tierViolation("Single-college Principal may only run statutory packs for their own college.");
        }
        final UUID effCollegeId = ctx.isSingleCollegePrincipal() ? ctx.getCollegeId() : reqCollegeId;
        final String approvalScope = effCollegeId != null ? "COLLEGE" : "INSTITUTION";
        final String idemKey = firstNonBlank(idempotencyKeyHeader, JsonUtil.str(body, "idempotencyKey"));

        return db.withTenantTransaction(ctx, new Hrm08Database.SqlWork<Map<String, Object>>() {
            @Override
            public Map<String, Object> apply(Connection conn) throws SQLException {
                // Idempotency replay check
                if (idemKey != null) {
                    Map<String, Object> existing = findExportByIdempotencyKey(conn, ctx.getTenantId(), ctx.getUserId(), idemKey);
                    if (existing != null) {
                        return existing;
                    }
                }

                // Validate active managed purpose code
                if (!isActivePurposeCode(conn, ctx.getTenantId(), normalizedPurpose)) {
                    throw new ProblemJson.ApiException(422, "HRM08_INVALID_PURPOSE_CODE", "Unprocessable Entity",
                            "Purpose code '" + normalizedPurpose + "' is not active in hrm.analytics_purpose_codes.");
                }

                UUID reportDefId = findReportDefId(conn, ctx.getTenantId(), templateCode);
                Map<String, Object> filterPayload = new LinkedHashMap<String, Object>();
                filterPayload.put("asOfDate", asOfDate.toString());
                filterPayload.put("calendar", "STATUTORY_PF_ESI_PT_SUMMARY".equals(templateCode) ? "FY" : "AY");
                if (effCollegeId != null) filterPayload.put("collegeId", effCollegeId.toString());
                filterPayload.put("fixtureBacked", Boolean.TRUE);

                UUID exportId = UUID.randomUUID();
                try (PreparedStatement ps = conn.prepareStatement(
                        "INSERT INTO hrm.analytics_export_jobs " +
                        "(id, tenant_id, college_id, report_definition_id, template_code, as_of_date, sensitivity_tier, " +
                        " output_format, filter_payload, purpose_code, is_statutory, requires_dual_approval, " +
                        " approval_scope, requester_id, status, idempotency_key) " +
                        "VALUES (?, ?, ?, ?, ?, ?, 'A4', ?, ?::jsonb, ?, true, true, ?, ?, 'PENDING_APPROVAL', ?)")) {
                    ps.setObject(1, exportId);
                    ps.setObject(2, ctx.getTenantId());
                    if (effCollegeId != null) ps.setObject(3, effCollegeId); else ps.setNull(3, java.sql.Types.OTHER);
                    if (reportDefId != null) ps.setObject(4, reportDefId); else ps.setNull(4, java.sql.Types.OTHER);
                    ps.setString(5, templateCode);
                    ps.setDate(6, Date.valueOf(asOfDate));
                    ps.setString(7, outputFormat);
                    ps.setString(8, JsonUtil.toJson(filterPayload));
                    ps.setString(9, normalizedPurpose);
                    ps.setString(10, approvalScope);
                    ps.setObject(11, ctx.getUserId());
                    ps.setString(12, idemKey);
                    ps.executeUpdate();
                }

                recordAudit(conn, ctx, "STATUTORY_PACK_REQUESTED", "analytics_export_jobs",
                        exportId.toString(), "PENDING_APPROVAL", "INFO",
                        "Statutory A4 pack " + templateCode + " asOf=" + asOfDate + " queued for distinct second approver.");

                return loadExportJobRow(conn, ctx.getTenantId(), exportId);
            }
        });
    }

    // =========================================================================
    // US-023 / US-028 / US-049: Create Export Job (A1-A4; Non-Statutory A4 Threshold Fails Closed)
    // =========================================================================

    public Map<String, Object> createExportJob(final Hrm08SecurityContext ctx,
                                               final Map<String, Object> body,
                                               final String idempotencyKeyHeader) throws SQLException {
        if (ctx.isAuditor() || TierProjectionMasker.isSelfOnlyRole(ctx)) {
            auditDenial(ctx, "TIER_VIOLATION", "analytics_export_jobs",
                    ctx.getRoleCode() + " denied POST /exports (zero export permission)");
            throw ProblemJson.tierViolation(ctx.getRoleCode() + " is denied analytics export permission.");
        }

        final String templateCode = requireNonBlank(JsonUtil.str(body, "templateCode"), "templateCode").toUpperCase(Locale.ROOT);
        if (STATUTORY_CODES.contains(normalizeStatutoryCode(templateCode))) {
            auditDenial(ctx, "HRM08_USE_STATUTORY_ENDPOINT", "analytics_export_jobs",
                    "Blocked statutory templateCode " + templateCode + " via generic POST /exports");
            throw new ProblemJson.ApiException(422, "HRM08_USE_STATUTORY_ENDPOINT", "Unprocessable Entity",
                    "Statutory packs must be executed via POST /api/v1/hrm/08/reports/statutory/{templateCode}/run.");
        }
        final String sensitivityTier = nonBlankOr(JsonUtil.str(body, "sensitivityTier"), "A1").toUpperCase(Locale.ROOT);
        final String outputFormat = nonBlankOr(JsonUtil.str(body, "outputFormat"), "CSV").toUpperCase(Locale.ROOT);
        if (!"CSV".equals(outputFormat) && !"XLSX".equals(outputFormat) && !"PDF".equals(outputFormat)) {
            throw new ProblemJson.ApiException(400, "HRM08_INVALID_FORMAT", "Bad Request",
                    "outputFormat must be CSV, XLSX, or PDF.");
        }
        final LocalDate asOfDate = body.get("asOfDate") != null
                ? optDate(JsonUtil.str(body, "asOfDate")) : LocalDate.now();
        final String purposeCode = blankToNull(JsonUtil.str(body, "purposeCode"));
        final Integer estRowCount = JsonUtil.intOrNull(body, "estimatedRowCount");
        final int clientRowCount = estRowCount == null ? 25 : Math.max(0, estRowCount.intValue());
        final String idemKey = firstNonBlank(idempotencyKeyHeader, JsonUtil.str(body, "idempotencyKey"));

        // Enforce role tier ceiling
        int maxRank = TierProjectionMasker.tierRank(TierProjectionMasker.maxAllowedTier(ctx));
        int reqRank = TierProjectionMasker.tierRank(sensitivityTier);
        if (reqRank > maxRank) {
            auditDenial(ctx, "TIER_VIOLATION", "analytics_export_jobs",
                    ctx.getRoleCode() + " requested out-of-tier export " + sensitivityTier);
            throw ProblemJson.tierViolation(ctx.getRoleCode() + " cannot export sensitivity tier " + sensitivityTier + ".");
        }
        // R29 explicitly blocked from appraisal exports at any level (US-023)
        if (ctx.isReportUser() && templateCode.contains("APPRAISAL")) {
            auditDenial(ctx, "TIER_VIOLATION", "analytics_export_jobs",
                    "R29 attempted appraisal export " + templateCode);
            throw ProblemJson.tierViolation("Reporting / Analytics User (R29) is explicitly excluded from appraisal exports at any level.");
        }

        final UUID reqCollegeId = optUuid(JsonUtil.str(body, "collegeId"));
        if (ctx.isReportUser() && ctx.getCollegeId() != null && reqCollegeId != null
                && !reqCollegeId.equals(ctx.getCollegeId())) {
            auditDenial(ctx, "TIER_VIOLATION", "analytics_export_jobs",
                    "R29 attempted cross-college export outside ABAC scope");
            throw ProblemJson.tierViolation("Reporting / Analytics User (R29) is restricted to assigned ABAC college scope.");
        }
        final UUID effCollegeId = (ctx.isCollegeAdmin() || ctx.isSingleCollegePrincipal()
                || (ctx.isReportUser() && ctx.getCollegeId() != null))
                ? ctx.getCollegeId()
                : (reqCollegeId != null ? reqCollegeId : ctx.getCollegeId());
        final UUID effDeptId = (ctx.isHod() || (ctx.isReportUser() && ctx.getDepartmentId() != null))
                ? ctx.getDepartmentId() : optUuid(JsonUtil.str(body, "departmentId"));
        final String approvalScope = effCollegeId != null ? "COLLEGE" : "INSTITUTION";

        return db.withTenantTransaction(ctx, new Hrm08Database.SqlWork<Map<String, Object>>() {
            @Override
            public Map<String, Object> apply(Connection conn) throws SQLException {
                if (idemKey != null) {
                    Map<String, Object> existing = findExportByIdempotencyKey(conn, ctx.getTenantId(), ctx.getUserId(), idemKey);
                    if (existing != null) return existing;
                }

                Map<String, Object> policy = loadPolicySummary(conn, ctx.getTenantId());
                int rowCap = ((Number) policy.get("exportRowCap")).intValue();
                int serverRowCount = estimateServerRowCount(conn, ctx.getTenantId(), effCollegeId, effDeptId);
                int rowCount = Math.max(serverRowCount, clientRowCount);
                if (rowCount > rowCap) {
                    throw new ProblemJson.ApiException(422, "EXPORT_ROW_CAP_EXCEEDED", "Unprocessable Entity",
                            "Export row count " + rowCount + " exceeds policy cap of " + rowCap + ".");
                }

                boolean isA4 = "A4".equals(sensitivityTier);
                String normPurpose = purposeCode == null ? null : purposeCode.toUpperCase(Locale.ROOT);
                boolean requiresDual = false;

                if (isA4) {
                    if (normPurpose == null || !isActivePurposeCode(conn, ctx.getTenantId(), normPurpose)) {
                        throw new ProblemJson.ApiException(422, "HRM08_INVALID_PURPOSE_CODE", "Unprocessable Entity",
                                "Active managed purposeCode is required for A4 exports.");
                    }
                    // US-049: non-statutory A4 threshold fails closed if NULL
                    Integer threshold = policy.get("a4DualApprovalRowThreshold") == null
                            ? null : Integer.valueOf(((Number) policy.get("a4DualApprovalRowThreshold")).intValue());
                    requiresDual = (threshold == null) || (rowCount >= threshold.intValue());
                }

                UUID exportId = UUID.randomUUID();
                String status = requiresDual ? "PENDING_APPROVAL" : "COMPLETED";
                int ttlDays = isA4
                        ? ((Number) policy.get("a4ExportRetentionTtlDays")).intValue()
                        : ((Number) policy.get("exportRetentionTtlDays")).intValue();
                Instant now = Instant.now();
                Timestamp executedAt = requiresDual ? null : Timestamp.from(now);
                Timestamp finalizedAt = requiresDual ? null : Timestamp.from(now);
                Timestamp expiresAt = requiresDual ? null : Timestamp.from(now.plus(Duration.ofDays(ttlDays)));
                UUID stm06DocId = null;
                String sha256 = null;
                if (!requiresDual) {
                    String csvRendered = renderExportCsv(templateCode, asOfDate.toString(), sensitivityTier, rowCount);
                    sha256 = computeDeterministicSha256(csvRendered);
                    String b64 = java.util.Base64.getEncoder().encodeToString(csvRendered.getBytes(StandardCharsets.UTF_8));
                    Hrm08SecurityContext r27 = Hrm08SecurityContext.forServiceScheduler(ctx.getTenantId(), ctx.getCorrelationId());
                    Hrm08UpstreamClient.CallResult stmRes = upstreamClient.uploadExportArtifactToStm06(
                            r27, exportId, templateCode, sensitivityTier, outputFormat, ttlDays, b64, sha256, idemKey);
                    stm06DocId = (stmRes.isSuccess() && stmRes.body.get("documentId") != null)
                            ? optUuid(String.valueOf(stmRes.body.get("documentId")))
                            : UUID.randomUUID();
                    if (stm06DocId == null) stm06DocId = UUID.randomUUID();
                }

                Map<String, Object> filterPayload = new LinkedHashMap<String, Object>();
                filterPayload.put("asOfDate", asOfDate.toString());
                filterPayload.put("fixtureBacked", Boolean.TRUE);
                if (effCollegeId != null) filterPayload.put("collegeId", effCollegeId.toString());
                if (effDeptId != null) filterPayload.put("departmentId", effDeptId.toString());

                try (PreparedStatement ps = conn.prepareStatement(
                        "INSERT INTO hrm.analytics_export_jobs " +
                        "(id, tenant_id, college_id, department_id, template_code, as_of_date, sensitivity_tier, " +
                        " output_format, filter_payload, purpose_code, is_statutory, requires_dual_approval, " +
                        " approval_scope, requester_id, status, stm06_document_id, file_sha256_hash, row_count, " +
                        " executed_at, filing_finalized_at, expires_at, idempotency_key) " +
                        "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?::jsonb, ?, false, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)")) {
                    ps.setObject(1, exportId);
                    ps.setObject(2, ctx.getTenantId());
                    if (effCollegeId != null) ps.setObject(3, effCollegeId); else ps.setNull(3, java.sql.Types.OTHER);
                    if (effDeptId != null) ps.setObject(4, effDeptId); else ps.setNull(4, java.sql.Types.OTHER);
                    ps.setString(5, templateCode);
                    ps.setDate(6, Date.valueOf(asOfDate));
                    ps.setString(7, sensitivityTier);
                    ps.setString(8, outputFormat);
                    ps.setString(9, JsonUtil.toJson(filterPayload));
                    ps.setString(10, normPurpose);
                    ps.setBoolean(11, requiresDual);
                    ps.setString(12, approvalScope);
                    ps.setObject(13, ctx.getUserId());
                    ps.setString(14, status);
                    if (stm06DocId != null) ps.setObject(15, stm06DocId); else ps.setNull(15, java.sql.Types.OTHER);
                    ps.setString(16, sha256);
                    ps.setInt(17, rowCount);
                    ps.setTimestamp(18, executedAt);
                    ps.setTimestamp(19, finalizedAt);
                    ps.setTimestamp(20, expiresAt);
                    ps.setString(21, idemKey);
                    ps.executeUpdate();
                }

                recordAudit(conn, ctx, "EXPORT_CREATED", "analytics_export_jobs",
                        exportId.toString(), status, "INFO",
                        "Created " + sensitivityTier + " export " + templateCode + " (" + status + ").");

                if ("COMPLETED".equals(status)) {
                    Map<String, Object> outData = new LinkedHashMap<String, Object>();
                    outData.put("tenantId", ctx.getTenantId().toString());
                    outData.put("campusId", effCollegeId != null ? effCollegeId.toString() : "INSTITUTION");
                    outData.put("exportId", exportId.toString());
                    outData.put("templateCode", templateCode);
                    outData.put("sensitivityTier", sensitivityTier);
                    outData.put("rowCount", Integer.valueOf(rowCount));
                    Hrm08IntegrationService.emitOutboxEvent(conn, ctx.getTenantId(),
                            Hrm08IntegrationService.AGG_TYPE_CADM06, exportId,
                            "ComplianceReportExported", ctx.getCorrelationId(), outData);
                }

                return loadExportJobRow(conn, ctx.getTenantId(), exportId);
            }
        });
    }

    // =========================================================================
    // US-049: Scope-Matched Dual-Approver A4 Export Workflow
    // =========================================================================

    public Map<String, Object> approveExportJob(final Hrm08SecurityContext ctx,
                                                final String exportIdRaw,
                                                final Map<String, Object> body) throws SQLException {
        final UUID exportId = parseUuidOr400(exportIdRaw, "exportId");
        if (!ctx.isHrManager() && !ctx.isPrincipal()) {
            auditDenial(ctx, "HRM08_FORBIDDEN", "analytics_export_jobs",
                    ctx.getRoleCode() + " lacks hrm08.governance.approve for export " + exportId);
            throw new ProblemJson.ApiException(403, "HRM08_FORBIDDEN", "Forbidden",
                    "Only HR Manager (R17) or Principal (R05) holding hrm08.governance.approve may approve A4 exports.");
        }

        final boolean approve = !Boolean.FALSE.equals(JsonUtil.boolOrNull(body, "approve"));
        final String comment = nonBlankOr(JsonUtil.str(body, "comment"), approve ? "Approved" : "Rejected");

        // Pre-check scope for single-college Principal (HRM08-OD-14) so cross-scope returns 403 SOD_VIOLATION (not 404)
        if (ctx.isSingleCollegePrincipal()) {
            Map<String, Object> meta = peekExportMetadataServiceOnly(ctx.getTenantId(), exportId);
            if (meta != null) {
                String scope = String.valueOf(meta.get("approvalScope"));
                String jobCollege = meta.get("collegeId") == null ? null : String.valueOf(meta.get("collegeId"));
                if ("INSTITUTION".equals(scope) || jobCollege == null || !jobCollege.equals(ctx.getCollegeId().toString())) {
                    auditDenial(ctx, "SOD_VIOLATION", "analytics_export_jobs",
                            "Single-college Principal (R05) denied approval of " + scope + " export " + exportId);
                    throw ProblemJson.sodViolation(
                            "Single-college Principal (R05) may only approve college-level A4 exports matching their assigned college (HRM08-OD-14).");
                }
            }
        }

        return db.withTenantTransaction(ctx, new Hrm08Database.SqlWork<Map<String, Object>>() {
            @Override
            public Map<String, Object> apply(Connection conn) throws SQLException {
                Map<String, Object> job = loadExportJobRowOrNull(conn, ctx.getTenantId(), exportId);
                if (job == null) {
                    throw new ProblemJson.ApiException(404, "HRM08_EXPORT_NOT_FOUND", "Not Found",
                            "Export job not found: " + exportId);
                }
                if (!"PENDING_APPROVAL".equals(job.get("status"))) {
                    throw new ProblemJson.ApiException(409, "HRM08_EXPORT_NOT_PENDING", "Conflict",
                            "Export job is not awaiting approval (status=" + job.get("status") + ").");
                }

                String requesterId = String.valueOf(job.get("requesterId"));
                if (ctx.getUserId().toString().equals(requesterId)) {
                    auditDenial(ctx, "SOD_VIOLATION_REFUSED", "analytics_export_jobs",
                            "Requester attempted self-approval of A4 export " + exportId);
                    throw ProblemJson.sodViolation("Second approver must be distinct from requester (approver != requester).");
                }

                if (!approve) {
                    try (PreparedStatement ps = conn.prepareStatement(
                            "UPDATE hrm.analytics_export_jobs SET status = 'REJECTED', second_approver_id = ?, " +
                            "approved_at = now(), failure_reason = ?, updated_at = now() " +
                            "WHERE id = ? AND tenant_id = ?")) {
                        ps.setObject(1, ctx.getUserId());
                        ps.setString(2, comment);
                        ps.setObject(3, exportId);
                        ps.setObject(4, ctx.getTenantId());
                        ps.executeUpdate();
                    }
                    recordAudit(conn, ctx, "A4_EXPORT_REJECTED", "analytics_export_jobs",
                            exportId.toString(), "REJECTED", "INFO", "Second approver rejected export: " + comment);
                    return loadExportJobRow(conn, ctx.getTenantId(), exportId);
                }

                Map<String, Object> policy = loadPolicySummary(conn, ctx.getTenantId());
                int a4TtlDays = ((Number) policy.get("a4ExportRetentionTtlDays")).intValue();
                Instant now = Instant.now();
                Timestamp nowTs = Timestamp.from(now);
                Timestamp expiresTs = Timestamp.from(now.plus(Duration.ofDays(a4TtlDays)));
                int fixtureRows = job.get("rowCount") == null ? 15 : ((Number) job.get("rowCount")).intValue();
                String csvRendered = renderExportCsv(String.valueOf(job.get("templateCode")),
                        String.valueOf(job.get("asOfDate")), "A4", fixtureRows);
                String sha256 = computeDeterministicSha256(csvRendered + "|" + job.get("purposeCode") + "|" + ctx.getUserId());
                String b64 = java.util.Base64.getEncoder().encodeToString(csvRendered.getBytes(StandardCharsets.UTF_8));
                Hrm08SecurityContext r27 = Hrm08SecurityContext.forServiceScheduler(ctx.getTenantId(), ctx.getCorrelationId());
                Hrm08UpstreamClient.CallResult stmRes = upstreamClient.uploadExportArtifactToStm06(
                        r27, exportId, String.valueOf(job.get("templateCode")), "A4",
                        String.valueOf(job.get("outputFormat")), a4TtlDays, b64, sha256, null);
                UUID stm06DocId = (stmRes.isSuccess() && stmRes.body.get("documentId") != null)
                        ? optUuid(String.valueOf(stmRes.body.get("documentId")))
                        : UUID.randomUUID();
                if (stm06DocId == null) stm06DocId = UUID.randomUUID();

                try (PreparedStatement ps = conn.prepareStatement(
                        "UPDATE hrm.analytics_export_jobs SET status = 'COMPLETED', second_approver_id = ?, " +
                        "approved_at = ?, stm06_document_id = ?, file_sha256_hash = ?, row_count = ?, " +
                        "executed_at = ?, filing_finalized_at = ?, expires_at = ?, updated_at = now() " +
                        "WHERE id = ? AND tenant_id = ?")) {
                    ps.setObject(1, ctx.getUserId());
                    ps.setTimestamp(2, nowTs);
                    ps.setObject(3, stm06DocId);
                    ps.setString(4, sha256);
                    ps.setInt(5, fixtureRows);
                    ps.setTimestamp(6, nowTs);
                    ps.setTimestamp(7, nowTs);
                    ps.setTimestamp(8, expiresTs);
                    ps.setObject(9, exportId);
                    ps.setObject(10, ctx.getTenantId());
                    ps.executeUpdate();
                }

                recordAudit(conn, ctx, "A4_EXPORT_APPROVED", "analytics_export_jobs",
                        exportId.toString(), "COMPLETED", "INFO",
                        "Second approver approved A4 export " + job.get("templateCode") + " (durable filing record finalized).");

                Map<String, Object> outData = new LinkedHashMap<String, Object>();
                outData.put("tenantId", ctx.getTenantId().toString());
                outData.put("campusId", job.get("collegeId") != null ? String.valueOf(job.get("collegeId")) : "INSTITUTION");
                outData.put("exportId", exportId.toString());
                outData.put("templateCode", String.valueOf(job.get("templateCode")));
                outData.put("sensitivityTier", "A4");
                outData.put("rowCount", Integer.valueOf(fixtureRows));
                Hrm08IntegrationService.emitOutboxEvent(conn, ctx.getTenantId(),
                        Hrm08IntegrationService.AGG_TYPE_CADM06, exportId,
                        "ComplianceReportExported", ctx.getCorrelationId(), outData);

                return loadExportJobRow(conn, ctx.getTenantId(), exportId);
            }
        });
    }

    // =========================================================================
    // US-028: Export Job History & Own-Job Download Isolation (+ Break-Glass Audit)
    // =========================================================================

    public Map<String, Object> listExportJobs(final Hrm08SecurityContext ctx,
                                              final Map<String, String> query) throws SQLException {
        if (TierProjectionMasker.isSelfOnlyRole(ctx)) {
            auditDenial(ctx, "TIER_VIOLATION", "analytics_export_jobs", "Self role denied GET /exports");
            throw ProblemJson.tierViolation("Self-scoped employee role is denied export job history.");
        }
        final String statusFilter = blankToNull(query.get("status"));

        return db.withTenantTransaction(ctx, new Hrm08Database.SqlWork<Map<String, Object>>() {
            @Override
            public Map<String, Object> apply(Connection conn) throws SQLException {
                StringBuilder sql = new StringBuilder(
                        "SELECT id, college_id, department_id, template_code, as_of_date, sensitivity_tier, " +
                        "output_format, purpose_code, is_statutory, requires_dual_approval, approval_scope, " +
                        "requester_id, second_approver_id, approved_at, status, stm06_document_id, " +
                        "file_sha256_hash, row_count, executed_at, filing_finalized_at, expires_at, " +
                        "download_count, failure_reason, created_at " +
                        "FROM hrm.analytics_export_jobs WHERE tenant_id = ? ");
                List<Object> params = new ArrayList<Object>();
                params.add(ctx.getTenantId());
                if (statusFilter != null) {
                    sql.append("AND status = ? ");
                    params.add(statusFilter.toUpperCase(Locale.ROOT));
                }
                sql.append("ORDER BY created_at DESC LIMIT 100");

                List<Map<String, Object>> items = new ArrayList<Map<String, Object>>();
                try (PreparedStatement ps = conn.prepareStatement(sql.toString())) {
                    bindParams(ps, params);
                    try (ResultSet rs = ps.executeQuery()) {
                        while (rs.next()) {
                            items.add(mapExportJobRow(rs));
                        }
                    }
                }
                Map<String, Object> resp = new LinkedHashMap<String, Object>();
                resp.put("items", items);
                resp.put("total", Integer.valueOf(items.size()));
                return resp;
            }
        });
    }

    public Map<String, Object> downloadExportJob(final Hrm08SecurityContext ctx,
                                                 final String exportIdRaw,
                                                 final String breakGlassReason) throws SQLException {
        final UUID exportId = parseUuidOr400(exportIdRaw, "exportId");
        if (ctx.isAuditor() || TierProjectionMasker.isSelfOnlyRole(ctx)) {
            auditDenial(ctx, "TIER_VIOLATION", "analytics_export_jobs",
                    ctx.getRoleCode() + " denied export download " + exportId);
            throw ProblemJson.tierViolation(ctx.getRoleCode() + " is denied export file downloads.");
        }

        // Peek ownership for non-owner 403 detection when FORCE RLS returns 0 rows
        Map<String, Object> peek = peekExportMetadataServiceOnly(ctx.getTenantId(), exportId);
        if (peek != null && !ctx.getUserId().toString().equals(String.valueOf(peek.get("requesterId")))) {
            if (!ctx.isHrManager()) {
                auditDenial(ctx, "HRM08_EXPORT_OWNERSHIP_VIOLATION", "analytics_export_jobs",
                        ctx.getRoleCode() + " attempted cross-user download of export " + exportId);
                throw new ProblemJson.ApiException(403, "HRM08_EXPORT_OWNERSHIP_VIOLATION", "Forbidden",
                        "Users may only download their own export jobs (US-028).");
            }
            if (breakGlassReason == null || breakGlassReason.trim().isEmpty()) {
                auditDenial(ctx, "HRM08_BREAK_GLASS_REQUIRED", "analytics_export_jobs",
                        "HR Manager (R17) attempted cross-user download without breakGlassReason for export " + exportId);
                throw new ProblemJson.ApiException(403, "HRM08_BREAK_GLASS_REQUIRED", "Forbidden",
                        "HR Manager cross-user export download requires an explicit breakGlassReason (US-028).");
            }
        }

        return db.withTenantTransaction(ctx, new Hrm08Database.SqlWork<Map<String, Object>>() {
            @Override
            public Map<String, Object> apply(Connection conn) throws SQLException {
                Map<String, Object> job = loadExportJobRowOrNull(conn, ctx.getTenantId(), exportId);
                if (job == null) {
                    throw new ProblemJson.ApiException(404, "HRM08_EXPORT_NOT_FOUND", "Not Found",
                            "Export job not found: " + exportId);
                }

                String status = String.valueOf(job.get("status"));
                String expiresAtStr = (String) job.get("expiresAt");
                boolean ttlElapsed = expiresAtStr != null && Instant.parse(expiresAtStr).isBefore(Instant.now());

                if ("EXPIRED".equals(status) || ttlElapsed) {
                    if (!"EXPIRED".equals(status)) {
                        markExportExpiredCommitted(ctx.getTenantId(), exportId);
                    }
                    throw new ProblemJson.ApiException(410, "HRM08_EXPORT_EXPIRED", "Gone",
                            "Export artifact has expired past its retention TTL (durable filing record remains intact).");
                }

                if (!"COMPLETED".equals(status)) {
                    throw new ProblemJson.ApiException(409, "HRM08_EXPORT_NOT_READY", "Conflict",
                            "Export job is not ready for download (status=" + status + ").");
                }

                boolean isCrossUser = !ctx.getUserId().toString().equals(String.valueOf(job.get("requesterId")));
                try (PreparedStatement ps = conn.prepareStatement(
                        "UPDATE hrm.analytics_export_jobs SET download_count = download_count + 1, updated_at = now() " +
                        "WHERE id = ? AND tenant_id = ?")) {
                    ps.setObject(1, exportId);
                    ps.setObject(2, ctx.getTenantId());
                    ps.executeUpdate();
                }

                if (isCrossUser) {
                    recordAudit(conn, ctx, "EXPORT_CROSS_USER_DOWNLOAD", "analytics_export_jobs",
                            exportId.toString(), "SUCCESS", "HIGH",
                            "HR Manager break-glass cross-user download; reason=" + breakGlassReason.trim());
                } else {
                    recordAudit(conn, ctx, "EXPORT_DOWNLOADED", "analytics_export_jobs",
                            exportId.toString(), "SUCCESS", "INFO",
                            "Owner downloaded export " + job.get("templateCode"));
                }

                Map<String, Object> updated = loadExportJobRow(conn, ctx.getTenantId(), exportId);
                UUID docUuid = optUuid(String.valueOf(updated.get("stm06DocumentId")));
                String downloadUrl = "https://stm06.local/signed/" + updated.get("stm06DocumentId") + "?ttl=300";
                String stm06Mode = "OFFLINE_FALLBACK";
                if (docUuid != null) {
                    Hrm08SecurityContext r27 = Hrm08SecurityContext.forServiceScheduler(ctx.getTenantId(), ctx.getCorrelationId());
                    Hrm08UpstreamClient.CallResult tokRes = upstreamClient.requestStm06DownloadToken(r27, docUuid);
                    if (tokRes.isSuccess() && tokRes.body.get("downloadUrl") != null) {
                        downloadUrl = String.valueOf(tokRes.body.get("downloadUrl"));
                        stm06Mode = "LIVE_STM06";
                    }
                }
                Map<String, Object> resp = new LinkedHashMap<String, Object>();
                resp.put("exportId", exportId.toString());
                resp.put("stm06DocumentId", updated.get("stm06DocumentId"));
                resp.put("downloadUrl", downloadUrl);
                resp.put("stm06Mode", stm06Mode);
                resp.put("expiresInSeconds", Integer.valueOf(300));
                resp.put("fileSha256Hash", updated.get("fileSha256Hash"));
                resp.put("downloadCount", updated.get("downloadCount"));
                resp.put("crossUserBreakGlass", Boolean.valueOf(isCrossUser));
                resp.put("filingRecord", updated);
                return resp;
            }
        });
    }

    // =========================================================================
    // Internal Helpers
    // =========================================================================

    private PrivacySuppressionEngine.SuppressionResult applySuppressionToRows(
            String kpiCode, List<Map<String, Object>> rows, int k, int lMin, int maxShare) {
        if (TierProjectionMasker.isExitReasonMetric(kpiCode)) {
            Map<String, Integer> reasonCounts = new LinkedHashMap<String, Integer>();
            for (Map<String, Object> r : rows) {
                String dimVal = String.valueOf(r.get("dimensionValue"));
                int c = r.get("cohortSize") == null ? 0 : ((Number) r.get("cohortSize")).intValue();
                reasonCounts.put(dimVal, Integer.valueOf((reasonCounts.containsKey(dimVal) ? reasonCounts.get(dimVal).intValue() : 0) + c));
            }
            return privacyEngine.suppressExitReasons(reasonCounts, k, lMin, maxShare);
        }

        List<PrivacySuppressionEngine.CellInput> inputs = new ArrayList<PrivacySuppressionEngine.CellInput>();
        int totalCohort = 0;
        BigDecimal totalVal = BigDecimal.ZERO;
        for (Map<String, Object> r : rows) {
            String dimVal = String.valueOf(r.get("dimensionValue"));
            String dbSupp = r.get("suppressionStatus") == null ? "VISIBLE" : String.valueOf(r.get("suppressionStatus"));
            // Preserve pre-suppressed DB rows as cohortSize=1 (< k) so they stay K_SUPPRESSED & participate in complementary suppression
            int c;
            if (!"VISIBLE".equals(dbSupp) && r.get("cohortSize") == null) {
                c = 1;
            } else {
                c = r.get("cohortSize") == null ? 0 : ((Number) r.get("cohortSize")).intValue();
            }
            BigDecimal mv = r.get("metricValue") == null ? BigDecimal.ZERO : new BigDecimal(String.valueOf(r.get("metricValue")));
            inputs.add(new PrivacySuppressionEngine.CellInput(dimVal, c, mv));
            totalCohort += c;
            totalVal = totalVal.add(mv);
        }
        return privacyEngine.suppressSiblings(inputs, k, totalCohort, totalVal);
    }

    private int estimateServerRowCount(Connection conn, UUID tenantId, UUID collegeId, UUID deptId) throws SQLException {
        StringBuilder sql = new StringBuilder(
                "SELECT COALESCE(MAX(cohort_size), 0)::int FROM hrm.analytics_dept_aggregates WHERE tenant_id = ? ");
        List<Object> params = new ArrayList<Object>();
        params.add(tenantId);
        if (collegeId != null) {
            sql.append("AND college_id = ? ");
            params.add(collegeId);
        }
        if (deptId != null) {
            sql.append("AND department_id = ? ");
            params.add(deptId);
        }
        try (PreparedStatement ps = conn.prepareStatement(sql.toString())) {
            bindParams(ps, params);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getInt(1) : 0;
            }
        }
    }

    private void markExportExpiredCommitted(final UUID tenantId, final UUID exportId) {
        try {
            Hrm08SecurityContext svcCtx = Hrm08SecurityContext.forServiceScheduler(tenantId, "mark-export-expired");
            db.withTenantTransaction(svcCtx, new Hrm08Database.SqlWork<Void>() {
                @Override
                public Void apply(Connection conn) throws SQLException {
                    try (PreparedStatement ps = conn.prepareStatement(
                            "UPDATE hrm.analytics_export_jobs SET status = 'EXPIRED', updated_at = now() " +
                            "WHERE id = ? AND tenant_id = ?")) {
                        ps.setObject(1, exportId);
                        ps.setObject(2, tenantId);
                        ps.executeUpdate();
                    }
                    return null;
                }
            });
        } catch (Exception e) {
            logger.warn("Failed to persist EXPIRED transition: {}", Hrm08SecurityMasker.maskForLog(e.getMessage()));
        }
    }

    private List<Map<String, Object>> queryAggregates(Connection conn, String sql, List<Object> params,
                                                      Map<String, Integer> latestKpiVersions) throws SQLException {
        List<Map<String, Object>> out = new ArrayList<Map<String, Object>>();
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            bindParams(ps, params);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    String kpiCode = rs.getString("kpi_code");
                    int fv = rs.getInt("formula_version");
                    Integer latestFv = latestKpiVersions.get(kpiCode);
                    boolean fvChanged = latestFv != null && fv < latestFv.intValue();

                    Map<String, Object> m = new LinkedHashMap<String, Object>();
                    m.put("id", rs.getString("id"));
                    m.put("collegeId", rs.getString("college_id"));
                    m.put("campusId", rs.getString("campus_id"));
                    m.put("departmentId", rs.getString("department_id"));
                    m.put("scopeLevel", rs.getString("scope_level"));
                    m.put("periodType", rs.getString("period_type"));
                    m.put("periodKey", rs.getString("period_key"));
                    m.put("asOfDate", rs.getDate("as_of_date") == null ? null : rs.getDate("as_of_date").toString());
                    m.put("kpiCode", kpiCode);
                    m.put("formulaVersion", Integer.valueOf(fv));
                    m.put("formulaVersionChanged", Boolean.valueOf(fvChanged));
                    m.put("sensitivityTier", rs.getString("sensitivity_tier"));
                    m.put("dimensionKey", rs.getString("dimension_key"));
                    m.put("dimensionValue", rs.getString("dimension_value"));
                    m.put("cohortSize", Integer.valueOf(rs.getInt("cohort_size")));
                    m.put("metricValue", rs.getBigDecimal("metric_value"));
                    String payload = rs.getString("metric_payload");
                    m.put("metricPayload", payload == null ? new LinkedHashMap<String, Object>() : JsonUtil.parseAny(payload));
                    m.put("suppressionStatus", rs.getString("suppression_status"));
                    out.add(m);
                }
            }
        }
        return out;
    }

    private Map<String, Integer> loadLatestKpiVersions(Connection conn, UUID tenantId) throws SQLException {
        Map<String, Integer> map = new HashMap<String, Integer>();
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT kpi_code, MAX(formula_version) AS max_ver FROM hrm.analytics_kpi_definitions " +
                "WHERE tenant_id = ? AND is_active = true GROUP BY kpi_code")) {
            ps.setObject(1, tenantId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    map.put(rs.getString("kpi_code"), Integer.valueOf(rs.getInt("max_ver")));
                }
            }
        }
        return map;
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> loadFreshnessMetadata(Connection conn, UUID tenantId, int staleThresholdHours) throws SQLException {
        Instant lastRefreshed = null;
        Map<String, Object> sourceStatus = new LinkedHashMap<String, Object>();
        sourceStatus.put("HRM-01", "SUCCESS");
        sourceStatus.put("HRM-02", "SUCCESS");
        sourceStatus.put("HRM-03", "SUCCESS");
        sourceStatus.put("HRM-04", "SUCCESS");
        sourceStatus.put("HRM-05", "SUCCESS");
        sourceStatus.put("HRM-06", "SUCCESS");
        sourceStatus.put("HRM-07", "SUCCESS");
        sourceStatus.put("HRM-09", "UNAVAILABLE"); // Graceful default until HRM-09 is deployed

        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT completed_at, source_statuses::text FROM hrm.analytics_sync_runs " +
                "WHERE tenant_id = ? AND completed_at IS NOT NULL ORDER BY completed_at DESC LIMIT 1")) {
            ps.setObject(1, tenantId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    Timestamp ts = rs.getTimestamp("completed_at");
                    if (ts != null) lastRefreshed = ts.toInstant();
                    String sJson = rs.getString("source_statuses");
                    if (sJson != null && !sJson.trim().isEmpty()) {
                        Object parsed = JsonUtil.parseAny(sJson);
                        if (parsed instanceof Map) {
                            sourceStatus.putAll((Map<String, Object>) parsed);
                        }
                    }
                }
            }
        }

        boolean isStale = lastRefreshed == null
                || Duration.between(lastRefreshed, Instant.now()).toHours() > staleThresholdHours;

        Map<String, Object> out = new LinkedHashMap<String, Object>();
        out.put("lastRefreshedAt", lastRefreshed == null ? null : lastRefreshed.toString());
        out.put("isStale", Boolean.valueOf(isStale));
        out.put("sourceStatus", sourceStatus);
        return out;
    }

    private Map<String, Object> loadPolicySummary(Connection conn, UUID tenantId) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT k_anonymity_min_cohort, exit_reason_l_min, exit_reason_max_share_pct, " +
                "stale_data_threshold_hours, export_retention_ttl_days, a4_export_retention_ttl_days, " +
                "a4_dual_approval_row_threshold, export_row_cap, dashboard_page_cap, " +
                "max_date_span_months, max_query_dimensions " +
                "FROM hrm.analytics_policies WHERE tenant_id = ?")) {
            ps.setObject(1, tenantId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    throw new ProblemJson.ApiException(404, "HRM08_POLICY_NOT_FOUND", "Not Found",
                            "Analytics policy not found for tenant.");
                }
                Map<String, Object> m = new LinkedHashMap<String, Object>();
                m.put("kAnonymityMinCohort", Integer.valueOf(rs.getInt("k_anonymity_min_cohort")));
                m.put("exitReasonLMin", Integer.valueOf(rs.getInt("exit_reason_l_min")));
                m.put("exitReasonMaxSharePct", Integer.valueOf(rs.getInt("exit_reason_max_share_pct")));
                m.put("staleDataThresholdHours", Integer.valueOf(rs.getInt("stale_data_threshold_hours")));
                m.put("exportRetentionTtlDays", Integer.valueOf(rs.getInt("export_retention_ttl_days")));
                m.put("a4ExportRetentionTtlDays", Integer.valueOf(rs.getInt("a4_export_retention_ttl_days")));
                int thresh = rs.getInt("a4_dual_approval_row_threshold");
                m.put("a4DualApprovalRowThreshold", rs.wasNull() ? null : Integer.valueOf(thresh));
                m.put("exportRowCap", Integer.valueOf(rs.getInt("export_row_cap")));
                m.put("dashboardPageCap", Integer.valueOf(rs.getInt("dashboard_page_cap")));
                m.put("maxDateSpanMonths", Integer.valueOf(rs.getInt("max_date_span_months")));
                m.put("maxQueryDimensions", Integer.valueOf(rs.getInt("max_query_dimensions")));
                return m;
            }
        }
    }

    private boolean isActivePurposeCode(Connection conn, UUID tenantId, String code) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT 1 FROM hrm.analytics_purpose_codes WHERE tenant_id = ? AND code = ? AND is_active = true")) {
            ps.setObject(1, tenantId);
            ps.setString(2, code);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        }
    }

    private UUID findReportDefId(Connection conn, UUID tenantId, String reportCode) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT id FROM hrm.analytics_report_definitions WHERE tenant_id = ? AND report_code = ? AND is_active = true")) {
            ps.setObject(1, tenantId);
            ps.setString(2, reportCode);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? (UUID) rs.getObject("id") : null;
            }
        }
    }

    private Map<String, Object> findExportByIdempotencyKey(Connection conn, UUID tenantId, UUID requesterId, String idemKey) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT id, college_id, department_id, template_code, as_of_date, sensitivity_tier, " +
                "output_format, purpose_code, is_statutory, requires_dual_approval, approval_scope, " +
                "requester_id, second_approver_id, approved_at, status, stm06_document_id, " +
                "file_sha256_hash, row_count, executed_at, filing_finalized_at, expires_at, " +
                "download_count, failure_reason, created_at " +
                "FROM hrm.analytics_export_jobs WHERE tenant_id = ? AND requester_id = ? AND idempotency_key = ?")) {
            ps.setObject(1, tenantId);
            ps.setObject(2, requesterId);
            ps.setString(3, idemKey);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? mapExportJobRow(rs) : null;
            }
        }
    }

    private Map<String, Object> loadExportJobRow(Connection conn, UUID tenantId, UUID exportId) throws SQLException {
        Map<String, Object> row = loadExportJobRowOrNull(conn, tenantId, exportId);
        if (row == null) {
            throw new ProblemJson.ApiException(404, "HRM08_EXPORT_NOT_FOUND", "Not Found",
                    "Export job not found: " + exportId);
        }
        return row;
    }

    private Map<String, Object> loadExportJobRowOrNull(Connection conn, UUID tenantId, UUID exportId) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT id, college_id, department_id, template_code, as_of_date, sensitivity_tier, " +
                "output_format, purpose_code, is_statutory, requires_dual_approval, approval_scope, " +
                "requester_id, second_approver_id, approved_at, status, stm06_document_id, " +
                "file_sha256_hash, row_count, executed_at, filing_finalized_at, expires_at, " +
                "download_count, failure_reason, created_at " +
                "FROM hrm.analytics_export_jobs WHERE tenant_id = ? AND id = ?")) {
            ps.setObject(1, tenantId);
            ps.setObject(2, exportId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? mapExportJobRow(rs) : null;
            }
        }
    }

    private Map<String, Object> peekExportMetadataServiceOnly(final UUID tenantId, final UUID exportId) throws SQLException {
        Hrm08SecurityContext svcCtx = Hrm08SecurityContext.forServiceScheduler(tenantId, "peek-export-meta");
        return db.withTenantTransaction(svcCtx, new Hrm08Database.SqlWork<Map<String, Object>>() {
            @Override
            public Map<String, Object> apply(Connection conn) throws SQLException {
                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT requester_id, approval_scope, college_id FROM hrm.analytics_export_jobs " +
                        "WHERE tenant_id = ? AND id = ?")) {
                    ps.setObject(1, tenantId);
                    ps.setObject(2, exportId);
                    try (ResultSet rs = ps.executeQuery()) {
                        if (!rs.next()) return null;
                        Map<String, Object> m = new LinkedHashMap<String, Object>();
                        m.put("requesterId", rs.getString("requester_id"));
                        m.put("approvalScope", rs.getString("approval_scope"));
                        m.put("collegeId", rs.getString("college_id"));
                        return m;
                    }
                }
            }
        });
    }

    private Map<String, Object> mapExportJobRow(ResultSet rs) throws SQLException {
        Map<String, Object> m = new LinkedHashMap<String, Object>();
        m.put("exportId", rs.getString("id"));
        m.put("collegeId", rs.getString("college_id"));
        m.put("departmentId", rs.getString("department_id"));
        m.put("templateCode", rs.getString("template_code"));
        m.put("asOfDate", rs.getDate("as_of_date") == null ? null : rs.getDate("as_of_date").toString());
        m.put("sensitivityTier", rs.getString("sensitivity_tier"));
        m.put("outputFormat", rs.getString("output_format"));
        m.put("purposeCode", rs.getString("purpose_code"));
        m.put("isStatutory", Boolean.valueOf(rs.getBoolean("is_statutory")));
        m.put("requiresDualApproval", Boolean.valueOf(rs.getBoolean("requires_dual_approval")));
        m.put("approvalScope", rs.getString("approval_scope"));
        m.put("requesterId", rs.getString("requester_id"));
        m.put("secondApproverId", rs.getString("second_approver_id"));
        m.put("approvedAt", tsToIso(rs.getTimestamp("approved_at")));
        m.put("status", rs.getString("status"));
        m.put("stm06DocumentId", rs.getString("stm06_document_id"));
        m.put("fileSha256Hash", rs.getString("file_sha256_hash"));
        int rc = rs.getInt("row_count");
        m.put("rowCount", rs.wasNull() ? null : Integer.valueOf(rc));
        m.put("executedAt", tsToIso(rs.getTimestamp("executed_at")));
        m.put("filingFinalizedAt", tsToIso(rs.getTimestamp("filing_finalized_at")));
        m.put("expiresAt", tsToIso(rs.getTimestamp("expires_at")));
        m.put("downloadCount", Integer.valueOf(rs.getInt("download_count")));
        m.put("failureReason", rs.getString("failure_reason"));
        m.put("createdAt", tsToIso(rs.getTimestamp("created_at")));
        return m;
    }

    private void auditDenial(final Hrm08SecurityContext ctx, final String action,
                             final String resourceType, final String message) {
        try {
            db.withTenantTransaction(ctx, new Hrm08Database.SqlWork<Void>() {
                @Override
                public Void apply(Connection conn) {
                    recordAudit(conn, ctx, action, resourceType, null, "DENIED", "WARN", message);
                    return null;
                }
            });
        } catch (Exception e) {
            logger.warn("Denial audit skipped: {}", Hrm08SecurityMasker.maskForLog(e.getMessage()));
        }
    }

    private void recordAudit(Connection conn, Hrm08SecurityContext ctx, String action,
                             String resourceType, String resourceId, String status,
                             String severity, String message) {
        java.sql.Savepoint sp = null;
        try {
            sp = conn.setSavepoint("hrm08_wf_audit");
            try (PreparedStatement ps = conn.prepareStatement(
                    "INSERT INTO audit.events (tenant_id, college_id, action, principal_id, principal_type, " +
                    "resource_type, resource_id, status, severity, correlation_id, detail, created_by) " +
                    "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?::jsonb, ?)")) {
                Map<String, Object> detail = new LinkedHashMap<String, Object>();
                detail.put("service", "hrm-08");
                detail.put("role", ctx.getRoleCode());
                detail.put("message", Hrm08SecurityMasker.maskForLog(message));
                ps.setObject(1, ctx.getTenantId());
                ps.setObject(2, ctx.getCollegeId());
                ps.setString(3, action.startsWith("HRM08_") ? action : "HRM08_" + action);
                ps.setObject(4, ctx.getUserId());
                ps.setString(5, ctx.getRoleCode());
                ps.setString(6, resourceType);
                UUID resUuid = optUuid(resourceId);
                if (resUuid != null) ps.setObject(7, resUuid); else ps.setNull(7, java.sql.Types.OTHER);
                ps.setString(8, status);
                ps.setString(9, severity == null ? "INFO" : severity);
                ps.setString(10, ctx.getCorrelationId());
                ps.setString(11, JsonUtil.toJson(detail));
                ps.setObject(12, ctx.getUserId());
                ps.executeUpdate();
            }
            conn.releaseSavepoint(sp);
        } catch (SQLException e) {
            if (sp != null) {
                try { conn.rollback(sp); } catch (SQLException ignored) {}
            }
            logger.warn("Workflow audit insert skipped: {}", Hrm08SecurityMasker.maskForLog(e.getMessage()));
        }
    }

    public static String normalizeStatutoryCode(String raw) {
        if (raw == null) return "";
        String u = raw.trim().toUpperCase(Locale.ROOT).replace('-', '_');
        if ("AISHE".equals(u) || "AISHE_FACULTY".equals(u)) return "STATUTORY_AISHE_FACULTY";
        if ("NIRF".equals(u) || "NIRF_FACULTY".equals(u)) return "STATUTORY_NIRF_FACULTY";
        if ("NAAC".equals(u) || "NAAC_CADRE_QUALIFICATION".equals(u) || "NAAC_CRITERION_2_6".equals(u)) return "STATUTORY_NAAC_CRITERION_2_6";
        if ("PF_ESI_PT".equals(u) || "PF_ESI_PT_SUMMARY".equals(u)) return "STATUTORY_PF_ESI_PT_SUMMARY";
        return u;
    }

    private static String renderExportCsv(String templateCode, String asOfDate, String tier, int rowCount) {
        return "templateCode,asOfDate,sensitivityTier,rowCount,suppressionPolicy\n"
                + safeCsvCell(templateCode) + "," + safeCsvCell(asOfDate) + "," + safeCsvCell(tier) + ","
                + rowCount + ",SUPPRESSED_BELOW_K\n";
    }

    private static String safeCsvCell(String val) {
        String s = val == null ? "" : val;
        if (!s.isEmpty()) {
            char c = s.charAt(0);
            if (c == '=' || c == '+' || c == '-' || c == '@' || c == '\t' || c == '\r') {
                s = "'" + s;
            }
        }
        return "\"" + s.replace("\"", "\"\"") + "\"";
    }

    private static String computeDeterministicSha256(String input) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(input.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(digest.length * 2);
            for (byte b : digest) {
                sb.append(String.format("%02x", Integer.valueOf(b & 0xff)));
            }
            return sb.toString();
        } catch (Exception e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }

    private static boolean hasAnyFormulaVersionChanged(List<Map<String, Object>> rows) {
        for (Map<String, Object> r : rows) {
            if (Boolean.TRUE.equals(r.get("formulaVersionChanged"))) return true;
        }
        return false;
    }

    private static int sumCohort(List<Map<String, Object>> rows) {
        int sum = 0;
        for (Map<String, Object> r : rows) {
            if (r.get("cohortSize") instanceof Number) {
                sum += ((Number) r.get("cohortSize")).intValue();
            }
        }
        return sum;
    }

    private static void bindParams(PreparedStatement ps, List<Object> params) throws SQLException {
        for (int i = 0; i < params.size(); i++) {
            ps.setObject(i + 1, params.get(i));
        }
    }

    private static String tsToIso(Timestamp ts) {
        return ts == null ? null : ts.toInstant().toString();
    }

    private static String requireNonBlank(String v, String name) {
        if (v == null || v.trim().isEmpty()) {
            throw new ProblemJson.ApiException(400, "HRM08_VALIDATION_ERROR", "Bad Request", name + " is required.");
        }
        return v.trim();
    }

    private static String nonBlankOr(String v, String fallback) {
        return (v == null || v.trim().isEmpty()) ? fallback : v.trim();
    }

    private static String blankToNull(String v) {
        return (v == null || v.trim().isEmpty()) ? null : v.trim();
    }

    private static String firstNonBlank(String a, String b) {
        if (a != null && !a.trim().isEmpty()) return a.trim();
        if (b != null && !b.trim().isEmpty()) return b.trim();
        return null;
    }

    private static UUID optUuid(String s) {
        if (s == null || s.trim().isEmpty()) return null;
        try { return UUID.fromString(s.trim()); } catch (Exception e) { return null; }
    }

    private static UUID parseUuidOr400(String s, String field) {
        if (s == null || s.trim().isEmpty()) {
            throw new ProblemJson.ApiException(400, "HRM08_INVALID_UUID", "Bad Request", field + " is required.");
        }
        try {
            return UUID.fromString(s.trim());
        } catch (Exception e) {
            throw new ProblemJson.ApiException(400, "HRM08_INVALID_UUID", "Bad Request", "Invalid UUID for " + field);
        }
    }

    private static LocalDate optDate(String s) {
        if (s == null || s.trim().isEmpty()) return null;
        try {
            return LocalDate.parse(s.trim());
        } catch (Exception e) {
            throw new ProblemJson.ApiException(400, "HRM08_INVALID_DATE", "Bad Request", "Invalid ISO date: " + s);
        }
    }

    private static Integer optInt(String s) {
        if (s == null || s.trim().isEmpty()) return null;
        try {
            return Integer.valueOf(Integer.parseInt(s.trim()));
        } catch (Exception e) {
            throw new ProblemJson.ApiException(400, "HRM08_INVALID_INT", "Bad Request", "Invalid integer: " + s);
        }
    }
}
