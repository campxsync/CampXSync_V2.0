package com.campx.hrm.analytics.service;

import com.campx.hrm.analytics.domain.CalendarResolver;
import com.campx.hrm.analytics.domain.PrivacySuppressionEngine;
import com.campx.hrm.analytics.persistence.Hrm08Database;
import com.campx.hrm.analytics.security.Hrm08SecurityContext;
import com.campx.hrm.analytics.security.Hrm08SecurityMasker;
import com.campx.hrm.analytics.util.JsonUtil;
import com.campx.hrm.analytics.util.ProblemJson;
import com.campx.logger.CampXLogger;
import com.campx.logger.CampXLoggerFactory;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Core Gate G3 domain service for HRM-08 (:8122):
 *  - KPI registry & formula versioning (US-007, US-045)
 *  - Privacy/governance policies & directional dual-approval (US-008, US-048)
 *  - Managed purpose codes & allowlisted report definitions (US-009, US-048)
 *  - Keyed-token snapshot, rollup & self-summary engine (US-010, US-015)
 *  - Bounded query & dimension validator (US-016)
 * ZERO hard-coded policy numbers; ZERO writes to upstream HRM-01..07 tables.
 */
public class Hrm08DomainService {

    private static final CampXLogger logger = CampXLoggerFactory.getLogger(Hrm08DomainService.class);

    private static final Set<String> FORBIDDEN_SNAPSHOT_FIELDS = new HashSet<String>(Arrays.asList(
            "pan", "panNumber", "aadhaar", "aadhaarNumber", "uan", "bankAccount", "ifsc",
            "netSalary", "grossSalary", "basicPay", "exitInterviewText", "e3Narrative", "appraisalComment"
    ));

    private final Hrm08Database db;
    private final PrivacySuppressionEngine privacyEngine;

    public Hrm08DomainService(Hrm08Database db) {
        this(db, new PrivacySuppressionEngine());
    }

    public Hrm08DomainService(Hrm08Database db, PrivacySuppressionEngine privacyEngine) {
        this.db = db;
        this.privacyEngine = privacyEngine;
    }

    public PrivacySuppressionEngine getPrivacyEngine() {
        return privacyEngine;
    }

    // =========================================================================
    // 1. Privacy & Governance Policies (US-008, US-048, US-050)
    // =========================================================================

    public Map<String, Object> getPolicy(final Hrm08SecurityContext ctx) throws SQLException {
        requireMetadataReader(ctx, "GET /policies");
        return db.withTenantTransaction(ctx, new Hrm08Database.SqlWork<Map<String, Object>>() {
            @Override
            public Map<String, Object> apply(Connection conn) throws SQLException {
                return loadPolicyRow(conn, ctx.getTenantId());
            }
        });
    }

    public Map<String, Object> updatePolicy(final Hrm08SecurityContext ctx, final Map<String, Object> body) throws SQLException {
        requireHrManager(ctx, "Only HR Manager (R17) may update tenant analytics policies.");
        return db.withTenantTransaction(ctx, new Hrm08Database.SqlWork<Map<String, Object>>() {
            @Override
            public Map<String, Object> apply(Connection conn) throws SQLException {
                Map<String, Object> current = loadPolicyRow(conn, ctx.getTenantId());
                int curK = ((Number) current.get("kAnonymityMinCohort")).intValue();
                int curGenTtl = ((Number) current.get("exportRetentionTtlDays")).intValue();
                int curA4Ttl = ((Number) current.get("a4ExportRetentionTtlDays")).intValue();

                Integer reqK = JsonUtil.intOrNull(body, "kAnonymityMinCohort");
                Integer reqGenTtl = JsonUtil.intOrNull(body, "exportRetentionTtlDays");
                Integer reqA4Ttl = JsonUtil.intOrNull(body, "a4ExportRetentionTtlDays");

                int effK = reqK != null ? reqK.intValue() : curK;
                int effGenTtl = reqGenTtl != null ? reqGenTtl.intValue() : curGenTtl;
                int effA4Ttl = reqA4Ttl != null ? reqA4Ttl.intValue() : curA4Ttl;

                if (effK < PrivacySuppressionEngine.HARD_K_FLOOR) {
                    throw new ProblemJson.ApiException(422, "HRM08_K_FLOOR_VIOLATION", "Unprocessable Entity",
                            "kAnonymityMinCohort cannot be lowered below hard floor " + PrivacySuppressionEngine.HARD_K_FLOOR + ".");
                }
                if (effA4Ttl < 1 || effGenTtl < 1 || effA4Ttl > effGenTtl) {
                    throw new ProblemJson.ApiException(422, "HRM08_TTL_VIOLATION", "Unprocessable Entity",
                            "a4ExportRetentionTtlDays must be >= 1 and <= exportRetentionTtlDays.");
                }
                int curLMin = ((Number) current.get("exitReasonLMin")).intValue();
                int effLMin = intValOr(body, "exitReasonLMin", curLMin);
                int curMaxShare = ((Number) current.get("exitReasonMaxSharePct")).intValue();
                int effMaxShare = intValOr(body, "exitReasonMaxSharePct", curMaxShare);
                int curRowCap = ((Number) current.get("exportRowCap")).intValue();
                int effRowCap = intValOr(body, "exportRowCap", curRowCap);
                Integer curA4Thresh = current.get("a4DualApprovalRowThreshold") == null
                        ? null : Integer.valueOf(((Number) current.get("a4DualApprovalRowThreshold")).intValue());
                Integer effA4Thresh = body.containsKey("a4DualApprovalRowThreshold")
                        ? JsonUtil.intOrNull(body, "a4DualApprovalRowThreshold") : curA4Thresh;

                if (effLMin < 2 || effMaxShare < 50 || effMaxShare > 95 || effRowCap < 1) {
                    throw new ProblemJson.ApiException(422, "HRM08_POLICY_BOUNDS_VIOLATION", "Unprocessable Entity",
                            "exitReasonLMin must be >= 2, exitReasonMaxSharePct in [50, 95], and exportRowCap >= 1.");
                }
                if (effA4Thresh != null && effA4Thresh.intValue() < 0) {
                    throw new ProblemJson.ApiException(422, "HRM08_POLICY_BOUNDS_VIOLATION", "Unprocessable Entity",
                            "a4DualApprovalRowThreshold must be >= 0 or null.");
                }

                // Directional dual-approval check (US-048): lowering k, shortening general/A4 TTL,
                // weakening l-diversity, raising exportRowCap, or relaxing a4DualApprovalRowThreshold
                boolean a4ThresholdRelaxed = (curA4Thresh == null && effA4Thresh != null)
                        || (curA4Thresh != null && effA4Thresh != null && effA4Thresh.intValue() > curA4Thresh.intValue());
                boolean isDirectionalRelaxation = (effK < curK) || (effGenTtl < curGenTtl) || (effA4Ttl < curA4Ttl)
                        || (effLMin < curLMin) || (effMaxShare > curMaxShare) || (effRowCap > curRowCap)
                        || a4ThresholdRelaxed;
                if (isDirectionalRelaxation) {
                    Map<String, Object> pending = new LinkedHashMap<String, Object>();
                    pending.put("requestedBy", ctx.getUserId().toString());
                    pending.put("requestedRole", ctx.getRoleCode());
                    pending.put("requestedAt", Instant.now().toString());
                    pending.put("scope", "INSTITUTION");
                    pending.put("changeType", "POLICY_DIRECTIONAL_CHANGE");
                    pending.put("reason", nonBlankOr(JsonUtil.str(body, "reason"), "Directional policy update"));
                    pending.put("proposedPatch", body);

                    try (PreparedStatement ps = conn.prepareStatement(
                            "UPDATE hrm.analytics_policies SET pending_governance_change = ?::jsonb, updated_at = now(), updated_by = ? " +
                            "WHERE tenant_id = ?")) {
                        ps.setString(1, JsonUtil.toJson(pending));
                        ps.setObject(2, ctx.getUserId());
                        ps.setObject(3, ctx.getTenantId());
                        ps.executeUpdate();
                    }
                    recordAudit(conn, ctx, "POLICY_CHANGE_REQUESTED", "analytics_policies",
                            (String) current.get("id"), "PENDING_DUAL_APPROVAL",
                            "Directional privacy/TTL change queued for institution-scoped second approver.");

                    Map<String, Object> resp = new LinkedHashMap<String, Object>();
                    resp.put("status", "PENDING_DUAL_APPROVAL");
                    resp.put("pendingGovernanceChange", pending);
                    resp.put("policy", loadPolicyRow(conn, ctx.getTenantId()));
                    return resp;
                }

                applyPolicyPatch(conn, ctx, current, body);
                recordAudit(conn, ctx, "POLICY_UPDATED", "analytics_policies",
                        (String) current.get("id"), "SUCCESS", "Policy updated directly (non-relaxing).");

                Map<String, Object> resp = new LinkedHashMap<String, Object>();
                resp.put("status", "APPLIED");
                resp.put("policy", loadPolicyRow(conn, ctx.getTenantId()));
                return resp;
            }
        });
    }

    @SuppressWarnings("unchecked")
    public Map<String, Object> approvePendingPolicyChange(final Hrm08SecurityContext ctx, final Map<String, Object> body) throws SQLException {
        requireInstitutionGovernanceApprover(ctx, "Tenant-wide governance approval requires HR Manager (R17) or institution-level Principal (R05 with college_id IS NULL).");
        return db.withTenantTransaction(ctx, new Hrm08Database.SqlWork<Map<String, Object>>() {
            @Override
            public Map<String, Object> apply(Connection conn) throws SQLException {
                Map<String, Object> current = loadPolicyRow(conn, ctx.getTenantId());
                Object pendingObj = current.get("pendingGovernanceChange");
                if (!(pendingObj instanceof Map)) {
                    throw new ProblemJson.ApiException(409, "HRM08_NO_PENDING_CHANGE", "Conflict",
                            "No pending governance policy change exists.");
                }
                Map<String, Object> pending = (Map<String, Object>) pendingObj;
                String requesterId = String.valueOf(pending.get("requestedBy"));
                if (ctx.getUserId().toString().equals(requesterId)) {
                    recordAudit(conn, ctx, "SOD_VIOLATION_REFUSED", "analytics_policies",
                            (String) current.get("id"), "DENIED", "Requester attempted self-approval of policy change.");
                    throw ProblemJson.sodViolation("Second approver must be distinct from requester (approver != requester).");
                }
                boolean approve = !Boolean.FALSE.equals(JsonUtil.boolOrNull(body, "approve"));
                if (approve) {
                    Map<String, Object> patch = (Map<String, Object>) pending.get("proposedPatch");
                    applyPolicyPatch(conn, ctx, current, patch);
                }
                try (PreparedStatement ps = conn.prepareStatement(
                        "UPDATE hrm.analytics_policies SET pending_governance_change = NULL, updated_at = now(), updated_by = ? " +
                        "WHERE tenant_id = ?")) {
                    ps.setObject(1, ctx.getUserId());
                    ps.setObject(2, ctx.getTenantId());
                    ps.executeUpdate();
                }
                recordAudit(conn, ctx, approve ? "POLICY_CHANGE_APPROVED" : "POLICY_CHANGE_REJECTED",
                        "analytics_policies", (String) current.get("id"), approve ? "APPROVED" : "REJECTED",
                        "Second approver resolved directional policy change.");

                Map<String, Object> resp = new LinkedHashMap<String, Object>();
                resp.put("status", approve ? "APPROVED" : "REJECTED");
                resp.put("approvedBy", ctx.getUserId().toString());
                resp.put("policy", loadPolicyRow(conn, ctx.getTenantId()));
                return resp;
            }
        });
    }

    // =========================================================================
    // 2. KPI Registry & Formula Versioning (US-007, US-045)
    // =========================================================================

    public Map<String, Object> listKpis(final Hrm08SecurityContext ctx, final String tierFilter, final boolean activeOnly) throws SQLException {
        requireMetadataReader(ctx, "GET /kpis");
        return db.withTenantTransaction(ctx, new Hrm08Database.SqlWork<Map<String, Object>>() {
            @Override
            public Map<String, Object> apply(Connection conn) throws SQLException {
                StringBuilder sql = new StringBuilder(
                        "SELECT id, kpi_code, formula_version, name, description, domain_source, sensitivity_tier, " +
                        "formula_expression, unit, period_calendar, effective_from, effective_to, is_active, row_version " +
                        "FROM hrm.analytics_kpi_definitions WHERE tenant_id = ? ");
                if (activeOnly) sql.append("AND is_active = true ");
                if (tierFilter != null && !tierFilter.trim().isEmpty()) sql.append("AND sensitivity_tier = ? ");
                sql.append("ORDER BY kpi_code, formula_version DESC");

                List<Map<String, Object>> items = new ArrayList<Map<String, Object>>();
                try (PreparedStatement ps = conn.prepareStatement(sql.toString())) {
                    ps.setObject(1, ctx.getTenantId());
                    if (tierFilter != null && !tierFilter.trim().isEmpty()) {
                        ps.setString(2, tierFilter.trim().toUpperCase(Locale.ROOT));
                    }
                    try (ResultSet rs = ps.executeQuery()) {
                        while (rs.next()) {
                            Map<String, Object> m = new LinkedHashMap<String, Object>();
                            m.put("id", rs.getString("id"));
                            m.put("kpiCode", rs.getString("kpi_code"));
                            m.put("formulaVersion", Integer.valueOf(rs.getInt("formula_version")));
                            m.put("name", rs.getString("name"));
                            m.put("description", rs.getString("description"));
                            m.put("domainSource", rs.getString("domain_source"));
                            m.put("sensitivityTier", rs.getString("sensitivity_tier"));
                            m.put("formulaExpression", rs.getString("formula_expression"));
                            m.put("unit", rs.getString("unit"));
                            m.put("periodCalendar", rs.getString("period_calendar"));
                            m.put("effectiveFrom", rs.getDate("effective_from") == null ? null : rs.getDate("effective_from").toString());
                            m.put("effectiveTo", rs.getDate("effective_to") == null ? null : rs.getDate("effective_to").toString());
                            m.put("isActive", Boolean.valueOf(rs.getBoolean("is_active")));
                            items.add(m);
                        }
                    }
                }
                Map<String, Object> res = new LinkedHashMap<String, Object>();
                res.put("items", items);
                res.put("total", Integer.valueOf(items.size()));
                return res;
            }
        });
    }

    public Map<String, Object> createKpiVersion(final Hrm08SecurityContext ctx, final Map<String, Object> body) throws SQLException {
        requireHrManager(ctx, "Only HR Manager (R17) may create or version KPI definitions.");
        final String kpiCode = requireNonBlank(JsonUtil.str(body, "kpiCode"), "kpiCode").toUpperCase(Locale.ROOT);
        final String name = requireNonBlank(JsonUtil.str(body, "name"), "name");
        final String domainSource = requireNonBlank(JsonUtil.str(body, "domainSource"), "domainSource").toUpperCase(Locale.ROOT);
        final String tier = requireNonBlank(JsonUtil.str(body, "sensitivityTier"), "sensitivityTier").toUpperCase(Locale.ROOT);
        final String formula = requireNonBlank(JsonUtil.str(body, "formulaExpression"), "formulaExpression");
        final String unit = requireNonBlank(JsonUtil.str(body, "unit"), "unit").toUpperCase(Locale.ROOT);
        final String calendar = nonBlankOr(JsonUtil.str(body, "periodCalendar"), "AY").toUpperCase(Locale.ROOT);
        final String description = JsonUtil.str(body, "description");
        final LocalDate effFrom = body.get("effectiveFrom") != null
                ? LocalDate.parse(JsonUtil.str(body, "effectiveFrom")) : LocalDate.now();

        return db.withTenantTransaction(ctx, new Hrm08Database.SqlWork<Map<String, Object>>() {
            @Override
            public Map<String, Object> apply(Connection conn) throws SQLException {
                int nextVersion = 1;
                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT COALESCE(MAX(formula_version), 0) + 1 FROM hrm.analytics_kpi_definitions " +
                        "WHERE tenant_id = ? AND kpi_code = ?")) {
                    ps.setObject(1, ctx.getTenantId());
                    ps.setString(2, kpiCode);
                    try (ResultSet rs = ps.executeQuery()) {
                        if (rs.next()) nextVersion = rs.getInt(1);
                    }
                }

                UUID id = UUID.randomUUID();
                try (PreparedStatement ps = conn.prepareStatement(
                        "INSERT INTO hrm.analytics_kpi_definitions " +
                        "(id, tenant_id, kpi_code, formula_version, name, description, domain_source, " +
                        " sensitivity_tier, formula_expression, unit, period_calendar, effective_from, is_active, created_by) " +
                        "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, true, ?)")) {
                    ps.setObject(1, id);
                    ps.setObject(2, ctx.getTenantId());
                    ps.setString(3, kpiCode);
                    ps.setInt(4, nextVersion);
                    ps.setString(5, name);
                    ps.setString(6, description);
                    ps.setString(7, domainSource);
                    ps.setString(8, tier);
                    ps.setString(9, formula);
                    ps.setString(10, unit);
                    ps.setString(11, calendar);
                    ps.setDate(12, Date.valueOf(effFrom));
                    ps.setObject(13, ctx.getUserId());
                    ps.executeUpdate();
                }

                recordAudit(conn, ctx, "KPI_VERSION_CREATED", "analytics_kpi_definitions",
                        id.toString(), "SUCCESS", "Created KPI " + kpiCode + " v" + nextVersion);

                Map<String, Object> res = new LinkedHashMap<String, Object>();
                res.put("id", id.toString());
                res.put("kpiCode", kpiCode);
                res.put("formulaVersion", Integer.valueOf(nextVersion));
                res.put("name", name);
                res.put("domainSource", domainSource);
                res.put("sensitivityTier", tier);
                res.put("formulaExpression", formula);
                res.put("unit", unit);
                res.put("periodCalendar", calendar);
                res.put("effectiveFrom", effFrom.toString());
                return res;
            }
        });
    }

    // =========================================================================
    // 3. Managed Purpose Codes & Report Definitions (US-009, US-048)
    // =========================================================================

    public Map<String, Object> listPurposeCodes(final Hrm08SecurityContext ctx) throws SQLException {
        if (!ctx.isHrStaff() && !ctx.isPrincipal() && !ctx.isAuditor() && !ctx.isServiceClient()) {
            throw ProblemJson.tierViolation(ctx.getRoleCode() + " is denied GET /purpose-codes.");
        }
        return db.withTenantTransaction(ctx, new Hrm08Database.SqlWork<Map<String, Object>>() {
            @Override
            public Map<String, Object> apply(Connection conn) throws SQLException {
                List<Map<String, Object>> items = new ArrayList<Map<String, Object>>();
                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT id, code, label, category, requires_dual_approval, is_active " +
                        "FROM hrm.analytics_purpose_codes WHERE tenant_id = ? AND is_active = true ORDER BY code")) {
                    ps.setObject(1, ctx.getTenantId());
                    try (ResultSet rs = ps.executeQuery()) {
                        while (rs.next()) {
                            Map<String, Object> m = new LinkedHashMap<String, Object>();
                            m.put("id", rs.getString("id"));
                            m.put("code", rs.getString("code"));
                            m.put("label", rs.getString("label"));
                            m.put("category", rs.getString("category"));
                            m.put("requiresDualApproval", Boolean.valueOf(rs.getBoolean("requires_dual_approval")));
                            m.put("isActive", Boolean.valueOf(rs.getBoolean("is_active")));
                            items.add(m);
                        }
                    }
                }
                Map<String, Object> res = new LinkedHashMap<String, Object>();
                res.put("items", items);
                res.put("total", Integer.valueOf(items.size()));
                return res;
            }
        });
    }

    public Map<String, Object> createPurposeCode(final Hrm08SecurityContext ctx, final Map<String, Object> body) throws SQLException {
        requireHrManager(ctx, "Only HR Manager (R17) may manage purpose codes.");
        final String code = requireNonBlank(JsonUtil.str(body, "code"), "code").toUpperCase(Locale.ROOT);
        final String label = requireNonBlank(JsonUtil.str(body, "label"), "label");
        final String category = nonBlankOr(JsonUtil.str(body, "category"), "STATUTORY_FILING").toUpperCase(Locale.ROOT);
        final boolean dual = !Boolean.FALSE.equals(JsonUtil.boolOrNull(body, "requiresDualApproval"));

        return db.withTenantTransaction(ctx, new Hrm08Database.SqlWork<Map<String, Object>>() {
            @Override
            public Map<String, Object> apply(Connection conn) throws SQLException {
                UUID id = UUID.randomUUID();
                try (PreparedStatement ps = conn.prepareStatement(
                        "INSERT INTO hrm.analytics_purpose_codes (id, tenant_id, code, label, category, requires_dual_approval, created_by) " +
                        "VALUES (?, ?, ?, ?, ?, ?, ?) " +
                        "ON CONFLICT (tenant_id, code) DO UPDATE SET label = EXCLUDED.label, category = EXCLUDED.category, " +
                        "requires_dual_approval = EXCLUDED.requires_dual_approval, is_active = true, updated_at = now(), updated_by = EXCLUDED.created_by " +
                        "RETURNING id")) {
                    ps.setObject(1, id);
                    ps.setObject(2, ctx.getTenantId());
                    ps.setString(3, code);
                    ps.setString(4, label);
                    ps.setString(5, category);
                    ps.setBoolean(6, dual);
                    ps.setObject(7, ctx.getUserId());
                    try (ResultSet rs = ps.executeQuery()) {
                        if (rs.next()) id = (UUID) rs.getObject("id");
                    }
                }
                recordAudit(conn, ctx, "PURPOSE_CODE_UPSERTED", "analytics_purpose_codes",
                        id.toString(), "SUCCESS", "Upserted purpose code " + code);
                Map<String, Object> res = new LinkedHashMap<String, Object>();
                res.put("id", id.toString());
                res.put("code", code);
                res.put("label", label);
                res.put("category", category);
                res.put("requiresDualApproval", Boolean.valueOf(dual));
                return res;
            }
        });
    }

    public Map<String, Object> listReportDefinitions(final Hrm08SecurityContext ctx) throws SQLException {
        requireMetadataReader(ctx, "GET /report-definitions");
        return db.withTenantTransaction(ctx, new Hrm08Database.SqlWork<Map<String, Object>>() {
            @Override
            public Map<String, Object> apply(Connection conn) throws SQLException {
                List<Map<String, Object>> items = new ArrayList<Map<String, Object>>();
                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT id, report_code, name, category, sensitivity_tier, allowed_roles::text, " +
                        "allowed_fields::text, allowed_dimensions::text, requires_purpose_code, always_dual_approval, " +
                        "is_active, pending_field_change::text " +
                        "FROM hrm.analytics_report_definitions WHERE tenant_id = ? AND is_active = true ORDER BY report_code")) {
                    ps.setObject(1, ctx.getTenantId());
                    try (ResultSet rs = ps.executeQuery()) {
                        while (rs.next()) {
                            items.add(mapReportDef(rs));
                        }
                    }
                }
                Map<String, Object> res = new LinkedHashMap<String, Object>();
                res.put("items", items);
                res.put("total", Integer.valueOf(items.size()));
                return res;
            }
        });
    }

    public Map<String, Object> upsertReportDefinition(final Hrm08SecurityContext ctx, final Map<String, Object> body) throws SQLException {
        requireHrManager(ctx, "Only HR Manager (R17) may manage report definitions.");
        final String reportCode = requireNonBlank(JsonUtil.str(body, "reportCode"), "reportCode").toUpperCase(Locale.ROOT);
        final String name = requireNonBlank(JsonUtil.str(body, "name"), "name");
        final String category = nonBlankOr(JsonUtil.str(body, "category"), "CUSTOM").toUpperCase(Locale.ROOT);
        final String tier = nonBlankOr(JsonUtil.str(body, "sensitivityTier"), "A1").toUpperCase(Locale.ROOT);
        final List<String> allowedRoles = JsonUtil.stringList(body, "allowedRoles");
        final List<String> allowedFields = JsonUtil.stringList(body, "allowedFields");
        final List<String> allowedDims = JsonUtil.stringList(body, "allowedDimensions");
        final boolean reqPurpose = Boolean.TRUE.equals(JsonUtil.boolOrNull(body, "requiresPurposeCode"));
        final boolean alwaysDual = Boolean.TRUE.equals(JsonUtil.boolOrNull(body, "alwaysDualApproval"));

        return db.withTenantTransaction(ctx, new Hrm08Database.SqlWork<Map<String, Object>>() {
            @Override
            public Map<String, Object> apply(Connection conn) throws SQLException {
                String existingId = null;
                String existingFieldsJson = null;
                String existingRolesJson = null;
                boolean existingReqPurpose = false;
                boolean existingAlwaysDual = false;
                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT id, allowed_fields::text, allowed_roles::text, requires_purpose_code, always_dual_approval " +
                        "FROM hrm.analytics_report_definitions " +
                        "WHERE tenant_id = ? AND report_code = ? FOR UPDATE")) {
                    ps.setObject(1, ctx.getTenantId());
                    ps.setString(2, reportCode);
                    try (ResultSet rs = ps.executeQuery()) {
                        if (rs.next()) {
                            existingId = rs.getString("id");
                            existingFieldsJson = rs.getString("allowed_fields");
                            existingRolesJson = rs.getString("allowed_roles");
                            existingReqPurpose = rs.getBoolean("requires_purpose_code");
                            existingAlwaysDual = rs.getBoolean("always_dual_approval");
                        }
                    }
                }

                // Changing field allowlist or weakening governance flags on an existing report definition requires dual approval (US-048)
                String proposedFieldsJson = JsonUtil.toJson(allowedFields);
                String normalizedExistingFields = existingFieldsJson == null ? "[]" : JsonUtil.toJson(JsonUtil.parseAny(existingFieldsJson));
                String normalizedExistingRoles = existingRolesJson == null ? "[]" : JsonUtil.toJson(JsonUtil.parseAny(existingRolesJson));
                boolean fieldsChanged = !proposedFieldsJson.equals(normalizedExistingFields);
                boolean governanceWeakened = (existingReqPurpose && !reqPurpose) || (existingAlwaysDual && !alwaysDual)
                        || !JsonUtil.toJson(allowedRoles).equals(normalizedExistingRoles);
                if (existingId != null && (fieldsChanged || governanceWeakened)) {
                    Map<String, Object> pending = new LinkedHashMap<String, Object>();
                    pending.put("requestedBy", ctx.getUserId().toString());
                    pending.put("requestedAt", Instant.now().toString());
                    pending.put("proposedAllowedFields", allowedFields);
                    pending.put("reason", nonBlankOr(JsonUtil.str(body, "reason"), "Field allowlist update"));

                    try (PreparedStatement ps = conn.prepareStatement(
                            "UPDATE hrm.analytics_report_definitions SET pending_field_change = ?::jsonb, updated_at = now(), updated_by = ? " +
                            "WHERE id = ? AND tenant_id = ?")) {
                        ps.setString(1, JsonUtil.toJson(pending));
                        ps.setObject(2, ctx.getUserId());
                        ps.setObject(3, UUID.fromString(existingId));
                        ps.setObject(4, ctx.getTenantId());
                        ps.executeUpdate();
                    }
                    recordAudit(conn, ctx, "REPORT_DEF_ALLOWLIST_REQUESTED", "analytics_report_definitions",
                            existingId, "PENDING_DUAL_APPROVAL", "Queued field allowlist change for " + reportCode);

                    Map<String, Object> resp = new LinkedHashMap<String, Object>();
                    resp.put("status", "PENDING_DUAL_APPROVAL");
                    resp.put("reportCode", reportCode);
                    resp.put("pendingFieldChange", pending);
                    return resp;
                }

                UUID id = existingId != null ? UUID.fromString(existingId) : UUID.randomUUID();
                try (PreparedStatement ps = conn.prepareStatement(
                        "INSERT INTO hrm.analytics_report_definitions " +
                        "(id, tenant_id, report_code, name, category, sensitivity_tier, allowed_roles, allowed_fields, " +
                        " allowed_dimensions, requires_purpose_code, always_dual_approval, created_by) " +
                        "VALUES (?, ?, ?, ?, ?, ?, ?::jsonb, ?::jsonb, ?::jsonb, ?, ?, ?) " +
                        "ON CONFLICT (tenant_id, report_code) DO UPDATE SET name = EXCLUDED.name, " +
                        "allowed_roles = EXCLUDED.allowed_roles, allowed_dimensions = EXCLUDED.allowed_dimensions, " +
                        "requires_purpose_code = EXCLUDED.requires_purpose_code, always_dual_approval = EXCLUDED.always_dual_approval, " +
                        "row_version = hrm.analytics_report_definitions.row_version + 1, updated_at = now(), updated_by = EXCLUDED.created_by")) {
                    ps.setObject(1, id);
                    ps.setObject(2, ctx.getTenantId());
                    ps.setString(3, reportCode);
                    ps.setString(4, name);
                    ps.setString(5, category);
                    ps.setString(6, tier);
                    ps.setString(7, JsonUtil.toJson(allowedRoles));
                    ps.setString(8, proposedFieldsJson);
                    ps.setString(9, JsonUtil.toJson(allowedDims));
                    ps.setBoolean(10, reqPurpose);
                    ps.setBoolean(11, alwaysDual);
                    ps.setObject(12, ctx.getUserId());
                    ps.executeUpdate();
                }

                recordAudit(conn, ctx, "REPORT_DEF_UPSERTED", "analytics_report_definitions",
                        id.toString(), "SUCCESS", "Upserted report definition " + reportCode);

                Map<String, Object> resp = new LinkedHashMap<String, Object>();
                resp.put("status", "APPLIED");
                resp.put("id", id.toString());
                resp.put("reportCode", reportCode);
                return resp;
            }
        });
    }

    @SuppressWarnings("unchecked")
    public Map<String, Object> approvePendingReportFieldChange(final Hrm08SecurityContext ctx, final String reportCode,
                                                               final Map<String, Object> body) throws SQLException {
        requireInstitutionGovernanceApprover(ctx, "Allowlist governance approval requires HR Manager (R17) or institution-level Principal (R05).");
        return db.withTenantTransaction(ctx, new Hrm08Database.SqlWork<Map<String, Object>>() {
            @Override
            public Map<String, Object> apply(Connection conn) throws SQLException {
                String id = null;
                String pendingJson = null;
                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT id, pending_field_change::text FROM hrm.analytics_report_definitions " +
                        "WHERE tenant_id = ? AND report_code = ? FOR UPDATE")) {
                    ps.setObject(1, ctx.getTenantId());
                    ps.setString(2, reportCode.toUpperCase(Locale.ROOT));
                    try (ResultSet rs = ps.executeQuery()) {
                        if (rs.next()) {
                            id = rs.getString("id");
                            pendingJson = rs.getString("pending_field_change");
                        }
                    }
                }
                if (id == null) {
                    throw new ProblemJson.ApiException(404, "HRM08_REPORT_DEF_NOT_FOUND", "Not Found",
                            "Report definition not found: " + reportCode);
                }
                if (pendingJson == null) {
                    throw new ProblemJson.ApiException(409, "HRM08_NO_PENDING_CHANGE", "Conflict",
                            "No pending field allowlist change for " + reportCode);
                }
                Map<String, Object> pending = JsonUtil.parseObject(pendingJson);
                if (ctx.getUserId().toString().equals(String.valueOf(pending.get("requestedBy")))) {
                    throw ProblemJson.sodViolation("Second approver must be distinct from requester (approver != requester).");
                }
                boolean approve = !Boolean.FALSE.equals(JsonUtil.boolOrNull(body, "approve"));
                if (approve) {
                    String newFields = JsonUtil.toJson(pending.get("proposedAllowedFields"));
                    try (PreparedStatement ps = conn.prepareStatement(
                            "UPDATE hrm.analytics_report_definitions SET allowed_fields = ?::jsonb, pending_field_change = NULL, " +
                            "row_version = row_version + 1, updated_at = now(), updated_by = ? WHERE id = ? AND tenant_id = ?")) {
                        ps.setString(1, newFields);
                        ps.setObject(2, ctx.getUserId());
                        ps.setObject(3, UUID.fromString(id));
                        ps.setObject(4, ctx.getTenantId());
                        ps.executeUpdate();
                    }
                } else {
                    try (PreparedStatement ps = conn.prepareStatement(
                            "UPDATE hrm.analytics_report_definitions SET pending_field_change = NULL, updated_at = now(), updated_by = ? " +
                            "WHERE id = ? AND tenant_id = ?")) {
                        ps.setObject(1, ctx.getUserId());
                        ps.setObject(2, UUID.fromString(id));
                        ps.setObject(3, ctx.getTenantId());
                        ps.executeUpdate();
                    }
                }
                recordAudit(conn, ctx, approve ? "REPORT_DEF_ALLOWLIST_APPROVED" : "REPORT_DEF_ALLOWLIST_REJECTED",
                        "analytics_report_definitions", id, approve ? "APPROVED" : "REJECTED",
                        "Resolved pending allowlist change for " + reportCode);
                Map<String, Object> resp = new LinkedHashMap<String, Object>();
                resp.put("status", approve ? "APPROVED" : "REJECTED");
                resp.put("reportCode", reportCode.toUpperCase(Locale.ROOT));
                resp.put("approvedBy", ctx.getUserId().toString());
                return resp;
            }
        });
    }

    // =========================================================================
    // 4. Keyed-Token Snapshot, Rollup & Self-Summary Engine (US-010, US-015)
    // =========================================================================

    @SuppressWarnings("unchecked")
    public Map<String, Object> ingestSnapshotBatch(final Hrm08SecurityContext ctx, final Map<String, Object> body) throws SQLException {
        if (!ctx.isHrManager() && !ctx.isServiceClient()) {
            throw new ProblemJson.ApiException(403, "HRM08_SYNC_FORBIDDEN", "Forbidden",
                    "Only HR Manager (R17) or System Scheduler (R27) may trigger snapshot ingestion.");
        }
        final LocalDate asOfDate = body.get("asOfDate") != null
                ? LocalDate.parse(JsonUtil.str(body, "asOfDate")) : LocalDate.now();
        final String runType = nonBlankOr(JsonUtil.str(body, "runType"), "MANUAL").toUpperCase(Locale.ROOT);
        Object recordsObj = body.get("records");
        final List<Map<String, Object>> records = (recordsObj instanceof List)
                ? (List<Map<String, Object>>) recordsObj : new ArrayList<Map<String, Object>>();

        // Guard against forbidden PII / sensitive raw fields (US-040 permanent exclusion)
        for (Map<String, Object> rec : records) {
            for (String forbidden : FORBIDDEN_SNAPSHOT_FIELDS) {
                if (rec.containsKey(forbidden) && rec.get(forbidden) != null) {
                    throw new ProblemJson.ApiException(422, "HRM08_FORBIDDEN_PII_FIELD", "Unprocessable Entity",
                            "Snapshot ingestion strictly rejects raw sensitive field: " + forbidden);
                }
            }
        }

        // Execute snapshot + rollup writes under service-only RLS context (analytics_workforce_snapshots is R27-only)
        final Hrm08SecurityContext serviceCtx = Hrm08SecurityContext.forServiceScheduler(ctx.getTenantId(), ctx.getCorrelationId());
        return db.withTenantTransaction(serviceCtx, new Hrm08Database.SqlWork<Map<String, Object>>() {
            @Override
            public Map<String, Object> apply(Connection conn) throws SQLException {
                Map<String, Object> policy = loadPolicyRow(conn, ctx.getTenantId());
                int kThreshold = ((Number) policy.get("kAnonymityMinCohort")).intValue();
                String ayStart = (String) policy.get("ayStartMmdd");
                String fyStart = (String) policy.get("fyStartMmdd");
                String periodKey = CalendarResolver.resolvePeriodKey(asOfDate, "AY", ayStart, fyStart);

                UUID syncRunId = UUID.randomUUID();
                try (PreparedStatement ps = conn.prepareStatement(
                        "INSERT INTO hrm.analytics_sync_runs (id, tenant_id, run_type, as_of_date, status, triggered_by) " +
                        "VALUES (?, ?, ?, ?, 'RUNNING', ?)")) {
                    ps.setObject(1, syncRunId);
                    ps.setObject(2, ctx.getTenantId());
                    ps.setString(3, runType);
                    ps.setDate(4, Date.valueOf(asOfDate));
                    ps.setObject(5, ctx.getUserId());
                    ps.executeUpdate();
                }

                // Group active headcount by department for k-anonymized + complementary-suppressed rollup
                Map<String, Integer> deptCounts = new LinkedHashMap<String, Integer>();
                Map<String, UUID> deptToCollege = new LinkedHashMap<String, UUID>();
                int activeCount = 0;

                for (Map<String, Object> rec : records) {
                    UUID empId = UUID.fromString(requireNonBlank(JsonUtil.str(rec, "employeeId"), "employeeId"));
                    UUID collegeId = optUuid(JsonUtil.str(rec, "collegeId"));
                    UUID campusId = optUuid(JsonUtil.str(rec, "campusId"));
                    UUID deptId = optUuid(JsonUtil.str(rec, "departmentId"));
                    String subjectToken = Hrm08SecurityMasker.deriveSubjectToken(ctx.getTenantId(), empId);
                    String status = nonBlankOr(JsonUtil.str(rec, "employmentStatus"), "ACTIVE");
                    boolean isActive = "ACTIVE".equalsIgnoreCase(status) || "NOTICE_PERIOD".equalsIgnoreCase(status);
                    Boolean apprDone = JsonUtil.boolOrNull(rec, "appraisalCompleted");

                    try (PreparedStatement ps = conn.prepareStatement(
                            "INSERT INTO hrm.analytics_workforce_snapshots " +
                            "(tenant_id, college_id, campus_id, department_id, as_of_date, subject_token, cadre, " +
                            " designation_name, highest_qualification, gender_bucket, employment_status, tenure_band, " +
                            " attendance_pct, leave_utilized_days, leave_entitled_days, appraisal_completed, " +
                            " appraisal_rating_band, compensation_band, exit_separation_type, exit_reason_category, " +
                            " is_active_headcount, source_sync_run_id) " +
                            "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?) " +
                            "ON CONFLICT (tenant_id, as_of_date, subject_token) DO UPDATE SET " +
                            "college_id = EXCLUDED.college_id, department_id = EXCLUDED.department_id, " +
                            "employment_status = EXCLUDED.employment_status, is_active_headcount = EXCLUDED.is_active_headcount, " +
                            "attendance_pct = EXCLUDED.attendance_pct, leave_utilized_days = EXCLUDED.leave_utilized_days, " +
                            "leave_entitled_days = EXCLUDED.leave_entitled_days, source_sync_run_id = EXCLUDED.source_sync_run_id, updated_at = now()")) {
                        ps.setObject(1, ctx.getTenantId());
                        ps.setObject(2, collegeId);
                        ps.setObject(3, campusId);
                        ps.setObject(4, deptId);
                        ps.setDate(5, Date.valueOf(asOfDate));
                        ps.setString(6, subjectToken);
                        ps.setString(7, JsonUtil.str(rec, "cadre"));
                        ps.setString(8, JsonUtil.str(rec, "designationName"));
                        ps.setString(9, JsonUtil.str(rec, "highestQualification"));
                        ps.setString(10, JsonUtil.str(rec, "genderBucket"));
                        ps.setString(11, status);
                        ps.setString(12, JsonUtil.str(rec, "tenureBand"));
                        setBigDecimalOrNull(ps, 13, rec.get("attendancePct"));
                        setBigDecimalOrNull(ps, 14, rec.get("leaveUtilizedDays"));
                        setBigDecimalOrNull(ps, 15, rec.get("leaveEntitledDays"));
                        if (apprDone == null) ps.setNull(16, java.sql.Types.BOOLEAN); else ps.setBoolean(16, apprDone.booleanValue());
                        ps.setString(17, JsonUtil.str(rec, "appraisalRatingBand"));
                        ps.setString(18, JsonUtil.str(rec, "compensationBand"));
                        ps.setString(19, JsonUtil.str(rec, "exitSeparationType"));
                        ps.setString(20, JsonUtil.str(rec, "exitReasonCategory"));
                        ps.setBoolean(21, isActive);
                        ps.setObject(22, syncRunId);
                        ps.executeUpdate();
                    }

                    // Upsert personal self-summary row (hrm.analytics_self_summaries)
                    BigDecimal ent = toBigDecimal(rec.get("leaveEntitledDays"));
                    BigDecimal used = toBigDecimal(rec.get("leaveUtilizedDays"));
                    BigDecimal rem = (ent != null && used != null) ? ent.subtract(used) : null;
                    try (PreparedStatement ps = conn.prepareStatement(
                            "INSERT INTO hrm.analytics_self_summaries " +
                            "(tenant_id, employee_id, college_id, department_id, period_key, as_of_date, " +
                            " attendance_pct, leave_entitled_days, leave_utilized_days, leave_remaining_days, " +
                            " appraisal_cycle_status, appraisal_last_rating_band) " +
                            "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?) " +
                            "ON CONFLICT (tenant_id, employee_id, period_key) DO UPDATE SET " +
                            "as_of_date = EXCLUDED.as_of_date, attendance_pct = EXCLUDED.attendance_pct, " +
                            "leave_entitled_days = EXCLUDED.leave_entitled_days, leave_utilized_days = EXCLUDED.leave_utilized_days, " +
                            "leave_remaining_days = EXCLUDED.leave_remaining_days, updated_at = now()")) {
                        ps.setObject(1, ctx.getTenantId());
                        ps.setObject(2, empId);
                        ps.setObject(3, collegeId);
                        ps.setObject(4, deptId);
                        ps.setString(5, periodKey);
                        ps.setDate(6, Date.valueOf(asOfDate));
                        setBigDecimalOrNull(ps, 7, rec.get("attendancePct"));
                        setBigDecimalOrNull(ps, 8, ent);
                        setBigDecimalOrNull(ps, 9, used);
                        setBigDecimalOrNull(ps, 10, rem);
                        ps.setString(11, Boolean.TRUE.equals(apprDone) ? "COMPLETED" : "PENDING");
                        ps.setString(12, JsonUtil.str(rec, "appraisalRatingBand"));
                        ps.executeUpdate();
                    }

                    if (isActive) {
                        activeCount++;
                        if (deptId != null) {
                            String dk = deptId.toString();
                            deptCounts.put(dk, Integer.valueOf((deptCounts.containsKey(dk) ? deptCounts.get(dk).intValue() : 0) + 1));
                            if (collegeId != null) deptToCollege.put(dk, collegeId);
                        }
                    }
                }

                // Compute k-anonymized + complementary-suppressed department rollups
                List<PrivacySuppressionEngine.CellInput> cells = new ArrayList<PrivacySuppressionEngine.CellInput>();
                for (Map.Entry<String, Integer> e : deptCounts.entrySet()) {
                    cells.add(new PrivacySuppressionEngine.CellInput(e.getKey(), e.getValue().intValue(),
                            BigDecimal.valueOf(e.getValue().intValue())));
                }
                PrivacySuppressionEngine.SuppressionResult supp = privacyEngine.suppressSiblings(
                        cells, kThreshold, activeCount, BigDecimal.valueOf(activeCount));

                // Upsert institution total rollup
                upsertAggregate(conn, ctx.getTenantId(), null, null, null, "INSTITUTION", "AY", periodKey,
                        asOfDate, "HEADCOUNT_ACTIVE", "A1", "ALL", "ALL",
                        supp.parentTotalCohort == null ? 0 : supp.parentTotalCohort.intValue(),
                        supp.parentTotalValue, supp.parentTotalStatus, syncRunId);

                // Upsert per-department rollups
                for (PrivacySuppressionEngine.SuppressedCell cell : supp.cells) {
                    UUID deptId = UUID.fromString(cell.key);
                    UUID colId = deptToCollege.get(cell.key);
                    upsertAggregate(conn, ctx.getTenantId(), colId, null, deptId, "DEPARTMENT", "AY", periodKey,
                            asOfDate, "HEADCOUNT_ACTIVE", "A1", "departmentId", cell.key,
                            cell.cohortSize == null ? 0 : cell.cohortSize.intValue(),
                            cell.metricValue, cell.suppressionStatus, syncRunId);
                }

                try (PreparedStatement ps = conn.prepareStatement(
                        "UPDATE hrm.analytics_sync_runs SET status = 'COMPLETED', snapshot_headcount = ?, " +
                        "records_processed = ?, completed_at = now() WHERE id = ? AND tenant_id = ?")) {
                    ps.setInt(1, activeCount);
                    ps.setInt(2, records.size());
                    ps.setObject(3, syncRunId);
                    ps.setObject(4, ctx.getTenantId());
                    ps.executeUpdate();
                }

                Map<String, Object> resp = new LinkedHashMap<String, Object>();
                resp.put("syncRunId", syncRunId.toString());
                resp.put("asOfDate", asOfDate.toString());
                resp.put("periodKey", periodKey);
                resp.put("recordsProcessed", Integer.valueOf(records.size()));
                resp.put("activeHeadcount", Integer.valueOf(activeCount));
                resp.put("parentTotalStatus", supp.parentTotalStatus);
                resp.put("status", "COMPLETED");
                return resp;
            }
        });
    }

    public Map<String, Object> validateBoundedQuery(final Hrm08SecurityContext ctx, final Map<String, Object> body) throws SQLException {
        requireMetadataReader(ctx, "POST /queries/validate");
        return db.withTenantTransaction(ctx, new Hrm08Database.SqlWork<Map<String, Object>>() {
            @Override
            public Map<String, Object> apply(Connection conn) throws SQLException {
                Map<String, Object> policy = loadPolicyRow(conn, ctx.getTenantId());
                int maxDims = ((Number) policy.get("maxQueryDimensions")).intValue();
                int maxMonths = ((Number) policy.get("maxDateSpanMonths")).intValue();
                int pageCap = ((Number) policy.get("dashboardPageCap")).intValue();

                List<String> dims = JsonUtil.stringList(body, "dimensions");
                LocalDate fromDate = body.get("fromDate") != null ? LocalDate.parse(JsonUtil.str(body, "fromDate")) : null;
                LocalDate toDate = body.get("toDate") != null ? LocalDate.parse(JsonUtil.str(body, "toDate")) : null;
                Integer limit = JsonUtil.intOrNull(body, "limit");

                privacyEngine.validateBoundedQuery(dims, fromDate, toDate, limit, maxDims, maxMonths, pageCap);

                String calendar = nonBlankOr(JsonUtil.str(body, "periodCalendar"), "AY");
                LocalDate refDate = toDate != null ? toDate : LocalDate.now();
                String periodKey = CalendarResolver.resolvePeriodKey(
                        refDate, calendar, (String) policy.get("ayStartMmdd"), (String) policy.get("fyStartMmdd"));

                Map<String, Object> res = new LinkedHashMap<String, Object>();
                res.put("valid", Boolean.TRUE);
                res.put("resolvedPeriodKey", periodKey);
                res.put("dimensions", dims);
                res.put("effectiveLimit", Integer.valueOf(limit == null ? pageCap : limit.intValue()));
                return res;
            }
        });
    }

    // =========================================================================
    // Helpers
    // =========================================================================

    private void upsertAggregate(Connection conn, UUID tenantId, UUID collegeId, UUID campusId, UUID deptId,
                                 String scopeLevel, String periodType, String periodKey, LocalDate asOfDate,
                                 String kpiCode, String tier, String dimKey, String dimVal,
                                 int cohortSize, BigDecimal metricVal, String suppStatus, UUID syncRunId) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO hrm.analytics_dept_aggregates " +
                "(tenant_id, college_id, campus_id, department_id, scope_level, period_type, period_key, as_of_date, " +
                " kpi_code, formula_version, sensitivity_tier, dimension_key, dimension_value, cohort_size, " +
                " metric_value, suppression_status, source_sync_run_id) " +
                "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, 1, ?, ?, ?, ?, ?, ?, ?) " +
                "ON CONFLICT (tenant_id, period_type, period_key, as_of_date, scope_level, " +
                " COALESCE(college_id, '00000000-0000-0000-0000-000000000000'::uuid), " +
                " COALESCE(campus_id, '00000000-0000-0000-0000-000000000000'::uuid), " +
                " COALESCE(department_id, '00000000-0000-0000-0000-000000000000'::uuid), " +
                " kpi_code, dimension_key, dimension_value) DO UPDATE SET " +
                "cohort_size = EXCLUDED.cohort_size, metric_value = EXCLUDED.metric_value, " +
                "suppression_status = EXCLUDED.suppression_status, source_sync_run_id = EXCLUDED.source_sync_run_id, updated_at = now()")) {
            ps.setObject(1, tenantId);
            ps.setObject(2, collegeId);
            ps.setObject(3, campusId);
            ps.setObject(4, deptId);
            ps.setString(5, scopeLevel);
            ps.setString(6, periodType);
            ps.setString(7, periodKey);
            ps.setDate(8, Date.valueOf(asOfDate));
            ps.setString(9, kpiCode);
            ps.setString(10, tier);
            ps.setString(11, dimKey);
            ps.setString(12, dimVal);
            ps.setInt(13, cohortSize);
            setBigDecimalOrNull(ps, 14, metricVal);
            ps.setString(15, suppStatus);
            ps.setObject(16, syncRunId);
            ps.executeUpdate();
        }
    }

    private void applyPolicyPatch(Connection conn, Hrm08SecurityContext ctx,
                                  Map<String, Object> cur, Map<String, Object> patch) throws SQLException {
        int k = intValOr(patch, "kAnonymityMinCohort", ((Number) cur.get("kAnonymityMinCohort")).intValue());
        int lMin = intValOr(patch, "exitReasonLMin", ((Number) cur.get("exitReasonLMin")).intValue());
        int maxShare = intValOr(patch, "exitReasonMaxSharePct", ((Number) cur.get("exitReasonMaxSharePct")).intValue());
        String ayStart = nonBlankOr(JsonUtil.str(patch, "ayStartMmdd"), (String) cur.get("ayStartMmdd"));
        String ayEnd = nonBlankOr(JsonUtil.str(patch, "ayEndMmdd"), (String) cur.get("ayEndMmdd"));
        String fyStart = nonBlankOr(JsonUtil.str(patch, "fyStartMmdd"), (String) cur.get("fyStartMmdd"));
        String fyEnd = nonBlankOr(JsonUtil.str(patch, "fyEndMmdd"), (String) cur.get("fyEndMmdd"));
        String cadence = nonBlankOr(JsonUtil.str(patch, "snapshotRefreshCadence"), (String) cur.get("snapshotRefreshCadence"));
        int staleHrs = intValOr(patch, "staleDataThresholdHours", ((Number) cur.get("staleDataThresholdHours")).intValue());
        int genTtl = intValOr(patch, "exportRetentionTtlDays", ((Number) cur.get("exportRetentionTtlDays")).intValue());
        int a4Ttl = intValOr(patch, "a4ExportRetentionTtlDays", ((Number) cur.get("a4ExportRetentionTtlDays")).intValue());
        if (k < PrivacySuppressionEngine.HARD_K_FLOOR) {
            throw new ProblemJson.ApiException(422, "HRM08_K_FLOOR_VIOLATION", "Unprocessable Entity",
                    "kAnonymityMinCohort cannot be lowered below hard floor " + PrivacySuppressionEngine.HARD_K_FLOOR + ".");
        }
        if (a4Ttl < 1 || genTtl < 1 || a4Ttl > genTtl) {
            throw new ProblemJson.ApiException(422, "HRM08_TTL_VIOLATION", "Unprocessable Entity",
                    "a4ExportRetentionTtlDays must be >= 1 and <= exportRetentionTtlDays.");
        }
        if (lMin < 2 || maxShare < 50 || maxShare > 95) {
            throw new ProblemJson.ApiException(422, "HRM08_POLICY_BOUNDS_VIOLATION", "Unprocessable Entity",
                    "exitReasonLMin must be >= 2 and exitReasonMaxSharePct in [50, 95].");
        }
        Integer a4Thresh = patch.containsKey("a4DualApprovalRowThreshold")
                ? JsonUtil.intOrNull(patch, "a4DualApprovalRowThreshold")
                : (cur.get("a4DualApprovalRowThreshold") == null ? null : Integer.valueOf(((Number) cur.get("a4DualApprovalRowThreshold")).intValue()));
        int rowCap = intValOr(patch, "exportRowCap", ((Number) cur.get("exportRowCap")).intValue());
        int timeoutSec = intValOr(patch, "exportTimeoutSeconds", ((Number) cur.get("exportTimeoutSeconds")).intValue());
        int pageCap = intValOr(patch, "dashboardPageCap", ((Number) cur.get("dashboardPageCap")).intValue());
        int maxMonths = intValOr(patch, "maxDateSpanMonths", ((Number) cur.get("maxDateSpanMonths")).intValue());
        int maxDims = intValOr(patch, "maxQueryDimensions", ((Number) cur.get("maxQueryDimensions")).intValue());
        boolean placeholder = patch.containsKey("isPlaceholderDefault")
                ? Boolean.TRUE.equals(JsonUtil.boolOrNull(patch, "isPlaceholderDefault"))
                : false;

        try (PreparedStatement ps = conn.prepareStatement(
                "UPDATE hrm.analytics_policies SET " +
                "k_anonymity_min_cohort = ?, exit_reason_l_min = ?, exit_reason_max_share_pct = ?, " +
                "ay_start_mmdd = ?, ay_end_mmdd = ?, fy_start_mmdd = ?, fy_end_mmdd = ?, " +
                "snapshot_refresh_cadence = ?, stale_data_threshold_hours = ?, " +
                "export_retention_ttl_days = ?, a4_export_retention_ttl_days = ?, a4_dual_approval_row_threshold = ?, " +
                "export_row_cap = ?, export_timeout_seconds = ?, dashboard_page_cap = ?, " +
                "max_date_span_months = ?, max_query_dimensions = ?, is_placeholder_default = ?, " +
                "row_version = row_version + 1, updated_at = now(), updated_by = ? " +
                "WHERE tenant_id = ?")) {
            ps.setInt(1, k);
            ps.setInt(2, lMin);
            ps.setInt(3, maxShare);
            ps.setString(4, ayStart);
            ps.setString(5, ayEnd);
            ps.setString(6, fyStart);
            ps.setString(7, fyEnd);
            ps.setString(8, cadence);
            ps.setInt(9, staleHrs);
            ps.setInt(10, genTtl);
            ps.setInt(11, a4Ttl);
            if (a4Thresh == null) ps.setNull(12, java.sql.Types.INTEGER); else ps.setInt(12, a4Thresh.intValue());
            ps.setInt(13, rowCap);
            ps.setInt(14, timeoutSec);
            ps.setInt(15, pageCap);
            ps.setInt(16, maxMonths);
            ps.setInt(17, maxDims);
            ps.setBoolean(18, placeholder);
            ps.setObject(19, ctx.getUserId());
            ps.setObject(20, ctx.getTenantId());
            ps.executeUpdate();
        }
    }

    private Map<String, Object> loadPolicyRow(Connection conn, UUID tenantId) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT id, k_anonymity_min_cohort, exit_reason_l_min, exit_reason_max_share_pct, " +
                "ay_start_mmdd, ay_end_mmdd, fy_start_mmdd, fy_end_mmdd, snapshot_refresh_cadence, " +
                "stale_data_threshold_hours, export_retention_ttl_days, a4_export_retention_ttl_days, " +
                "a4_dual_approval_row_threshold, export_row_cap, export_timeout_seconds, dashboard_page_cap, " +
                "max_date_span_months, max_query_dimensions, excluded_leave_type_codes::text, " +
                "is_placeholder_default, pending_governance_change::text, row_version " +
                "FROM hrm.analytics_policies WHERE tenant_id = ?")) {
            ps.setObject(1, tenantId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    throw new ProblemJson.ApiException(404, "HRM08_POLICY_NOT_FOUND", "Not Found",
                            "Analytics policy not found for tenant.");
                }
                Map<String, Object> m = new LinkedHashMap<String, Object>();
                m.put("id", rs.getString("id"));
                m.put("kAnonymityMinCohort", Integer.valueOf(rs.getInt("k_anonymity_min_cohort")));
                m.put("exitReasonLMin", Integer.valueOf(rs.getInt("exit_reason_l_min")));
                m.put("exitReasonMaxSharePct", Integer.valueOf(rs.getInt("exit_reason_max_share_pct")));
                m.put("ayStartMmdd", rs.getString("ay_start_mmdd"));
                m.put("ayEndMmdd", rs.getString("ay_end_mmdd"));
                m.put("fyStartMmdd", rs.getString("fy_start_mmdd"));
                m.put("fyEndMmdd", rs.getString("fy_end_mmdd"));
                m.put("snapshotRefreshCadence", rs.getString("snapshot_refresh_cadence"));
                m.put("staleDataThresholdHours", Integer.valueOf(rs.getInt("stale_data_threshold_hours")));
                m.put("exportRetentionTtlDays", Integer.valueOf(rs.getInt("export_retention_ttl_days")));
                m.put("a4ExportRetentionTtlDays", Integer.valueOf(rs.getInt("a4_export_retention_ttl_days")));
                int thresh = rs.getInt("a4_dual_approval_row_threshold");
                m.put("a4DualApprovalRowThreshold", rs.wasNull() ? null : Integer.valueOf(thresh));
                m.put("exportRowCap", Integer.valueOf(rs.getInt("export_row_cap")));
                m.put("exportTimeoutSeconds", Integer.valueOf(rs.getInt("export_timeout_seconds")));
                m.put("dashboardPageCap", Integer.valueOf(rs.getInt("dashboard_page_cap")));
                m.put("maxDateSpanMonths", Integer.valueOf(rs.getInt("max_date_span_months")));
                m.put("maxQueryDimensions", Integer.valueOf(rs.getInt("max_query_dimensions")));
                m.put("excludedLeaveTypeCodes", JsonUtil.parseAny(rs.getString("excluded_leave_type_codes")));
                m.put("isPlaceholderDefault", Boolean.valueOf(rs.getBoolean("is_placeholder_default")));
                String pendingTxt = rs.getString("pending_governance_change");
                m.put("pendingGovernanceChange", pendingTxt == null ? null : JsonUtil.parseAny(pendingTxt));
                m.put("rowVersion", Integer.valueOf(rs.getInt("row_version")));
                return m;
            }
        }
    }

    private Map<String, Object> mapReportDef(ResultSet rs) throws SQLException {
        Map<String, Object> m = new LinkedHashMap<String, Object>();
        m.put("id", rs.getString("id"));
        m.put("reportCode", rs.getString("report_code"));
        m.put("name", rs.getString("name"));
        m.put("category", rs.getString("category"));
        m.put("sensitivityTier", rs.getString("sensitivity_tier"));
        m.put("allowedRoles", JsonUtil.parseAny(rs.getString("allowed_roles")));
        m.put("allowedFields", JsonUtil.parseAny(rs.getString("allowed_fields")));
        m.put("allowedDimensions", JsonUtil.parseAny(rs.getString("allowed_dimensions")));
        m.put("requiresPurposeCode", Boolean.valueOf(rs.getBoolean("requires_purpose_code")));
        m.put("alwaysDualApproval", Boolean.valueOf(rs.getBoolean("always_dual_approval")));
        m.put("isActive", Boolean.valueOf(rs.getBoolean("is_active")));
        String p = rs.getString("pending_field_change");
        m.put("pendingFieldChange", p == null ? null : JsonUtil.parseAny(p));
        return m;
    }

    private void recordAudit(Connection conn, Hrm08SecurityContext ctx, String action,
                             String resourceType, String resourceId, String status, String message) {
        java.sql.Savepoint sp = null;
        try {
            sp = conn.setSavepoint("hrm08_audit");
            try (PreparedStatement ps = conn.prepareStatement(
                    "INSERT INTO audit.events (tenant_id, college_id, action, principal_id, principal_type, " +
                    "resource_type, resource_id, status, severity, correlation_id, detail, created_by) " +
                    "VALUES (?, ?, ?, ?, ?, ?, ?, ?, 'INFO', ?, ?::jsonb, ?)")) {
                Map<String, Object> detail = new LinkedHashMap<String, Object>();
                detail.put("service", "hrm-08");
                detail.put("role", ctx.getRoleCode());
                detail.put("message", Hrm08SecurityMasker.maskForLog(message));
                ps.setObject(1, ctx.getTenantId());
                ps.setObject(2, ctx.getCollegeId());
                ps.setString(3, "HRM08_" + action);
                ps.setObject(4, ctx.getUserId());
                ps.setString(5, ctx.getRoleCode());
                ps.setString(6, resourceType);
                UUID resUuid = optUuid(resourceId);
                if (resUuid != null) ps.setObject(7, resUuid); else ps.setNull(7, java.sql.Types.OTHER);
                ps.setString(8, status);
                ps.setString(9, ctx.getCorrelationId());
                ps.setString(10, JsonUtil.toJson(detail));
                ps.setObject(11, ctx.getUserId());
                ps.executeUpdate();
            }
            conn.releaseSavepoint(sp);
        } catch (SQLException e) {
            if (sp != null) {
                try { conn.rollback(sp); } catch (SQLException ignored) {}
            }
            logger.warn("Audit insert skipped: {}", Hrm08SecurityMasker.maskForLog(e.getMessage()));
        }
    }

    private static void requireMetadataReader(Hrm08SecurityContext ctx, String endpoint) {
        if (!ctx.isHrStaff() && !ctx.isPrincipal() && !ctx.isCollegeAdmin() && !ctx.isHod()
                && !ctx.isReportUser() && !ctx.isAuditor() && !ctx.isServiceClient()) {
            throw ProblemJson.tierViolation(ctx.getRoleCode() + " is not authorized for " + endpoint + ".");
        }
    }

    private static void requireHrManager(Hrm08SecurityContext ctx, String msg) {
        if (!ctx.isHrManager()) {
            throw new ProblemJson.ApiException(403, "HRM08_FORBIDDEN", "Forbidden", msg);
        }
    }

    private static void requireInstitutionGovernanceApprover(Hrm08SecurityContext ctx, String msg) {
        if (ctx.isHrManager() || ctx.isInstitutionPrincipal()) {
            return;
        }
        if (ctx.isSingleCollegePrincipal()) {
            throw new ProblemJson.ApiException(403, "HRM08_INSTITUTION_SCOPE_REQUIRED", "Forbidden",
                    "Single-college Principal (college_id != null) is denied tenant-wide governance approval (HRM08-OD-14).");
        }
        throw new ProblemJson.ApiException(403, "HRM08_FORBIDDEN", "Forbidden", msg);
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

    private static int intValOr(Map<String, Object> m, String key, int def) {
        Integer v = JsonUtil.intOrNull(m, key);
        return v == null ? def : v.intValue();
    }

    private static UUID optUuid(String s) {
        if (s == null || s.trim().isEmpty()) return null;
        return UUID.fromString(s.trim());
    }

    private static BigDecimal toBigDecimal(Object o) {
        if (o == null) return null;
        if (o instanceof BigDecimal) return (BigDecimal) o;
        if (o instanceof Number) return BigDecimal.valueOf(((Number) o).doubleValue());
        String s = String.valueOf(o).trim();
        return s.isEmpty() ? null : new BigDecimal(s);
    }

    private static void setBigDecimalOrNull(PreparedStatement ps, int idx, Object o) throws SQLException {
        BigDecimal bd = toBigDecimal(o);
        if (bd == null) ps.setNull(idx, java.sql.Types.NUMERIC); else ps.setBigDecimal(idx, bd);
    }
}
