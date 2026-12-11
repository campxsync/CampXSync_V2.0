package com.campx.hrm.payroll.service;

import com.campx.hrm.payroll.engine.PayCalculationEngine;
import com.campx.hrm.payroll.integration.UpstreamClients;
import com.campx.hrm.payroll.persistence.Hrm05Database;
import com.campx.hrm.payroll.security.Hrm05SecurityContext;
import com.campx.hrm.payroll.security.SecurityMasker;
import com.campx.hrm.payroll.util.JsonUtil;
import com.campx.hrm.payroll.util.ProblemJson;
import com.campx.logger.CampXLogger;
import com.campx.logger.CampXLoggerFactory;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Authoritative domain service for HRM-05 Payroll Fixation Service (:8119).
 * Implements all 59 Planned V1.1 stories with strict RBAC/SoD, BigDecimal arithmetic,
 * effective-dated history, append-only snapshots, F4 encryption/masking, audit.events, and sys.outbox_events.
 */
public class Hrm05DomainService {

    private static final CampXLogger logger = CampXLoggerFactory.getLogger(Hrm05DomainService.class);

    private final Hrm05Database db;
    private final UpstreamClients upstream;

    public Hrm05DomainService(Hrm05Database db, UpstreamClients upstream) {
        this.db = db;
        this.upstream = upstream;
    }

    // =========================================================================
    // Authorization Guards (D-RBAC-M12, D-RBAC-M13, HRM05-OD-09..11)
    // =========================================================================

    private void denyAdminForR04R08(Hrm05SecurityContext ctx) {
        if (ctx.isCollegeAdminOrHod()) {
            throw new ProblemJson.ApiException(403, "HRM05_FORBIDDEN_ROLE", "Forbidden",
                    "Role " + ctx.getRoleCode() + " has zero administrative/HR/departmental access to HRM-05 (own-record /my/* self-service only).");
        }
    }

    private void requireHrManager(Hrm05SecurityContext ctx) {
        denyAdminForR04R08(ctx);
        if (!ctx.isHrManager()) {
            throw new ProblemJson.ApiException(403, "HRM05_FORBIDDEN", "Forbidden", "Requires HR Manager (R17) role.");
        }
    }

    private void requireHrWriter(Hrm05SecurityContext ctx) {
        denyAdminForR04R08(ctx);
        if (!ctx.isHrManager() && !ctx.isHrOfficer()) {
            throw new ProblemJson.ApiException(403, "HRM05_FORBIDDEN", "Forbidden", "Requires HR Officer (R18) or HR Manager (R17).");
        }
    }

    private void requireCatalogReader(Hrm05SecurityContext ctx) {
        denyAdminForR04R08(ctx);
        if (!ctx.isHrManager() && !ctx.isHrOfficer() && !ctx.isPrincipal() && !ctx.isServiceClient() && !ctx.isAuditor()) {
            throw new ProblemJson.ApiException(403, "HRM05_FORBIDDEN", "Forbidden", "Catalog read permission required.");
        }
    }

    private void requireFixationReader(Hrm05SecurityContext ctx) {
        denyAdminForR04R08(ctx);
        if (!ctx.isHrManager() && !ctx.isHrOfficer() && !ctx.isPrincipal()) {
            throw new ProblemJson.ApiException(403, "HRM05_FORBIDDEN", "Forbidden", "Requires HR or Principal role.");
        }
    }

    private void requireFin06Consumer(Hrm05SecurityContext ctx, boolean writeAck) {
        denyAdminForR04R08(ctx);
        if (writeAck) {
            if (!ctx.isServiceClient()) {
                throw new ProblemJson.ApiException(403, "HRM05_FIN06_ACK_FORBIDDEN", "Forbidden",
                        "Only R27 FIN-06 service client may post batch acknowledgements.");
            }
        } else {
            if (!ctx.isServiceClient() && !ctx.isFinanceHuman() && !ctx.isHrManager()) {
                throw new ProblemJson.ApiException(403, "HRM05_FIN06_READ_FORBIDDEN", "Forbidden",
                        "Requires R27 FIN-06 or authorized Finance/HR read role.");
            }
        }
    }

    private void checkNoSelfModification(Hrm05SecurityContext ctx, UUID targetEmployeeId, String action) {
        if (targetEmployeeId != null && (targetEmployeeId.equals(ctx.getUserId()) || targetEmployeeId.equals(ctx.getEmployeeId()))) {
            recordRefusedSecurityAudit(ctx, "HRM05_SELF_MODIFICATION_REFUSED", targetEmployeeId, action);
            throw new ProblemJson.ApiException(403, "SELF_MODIFICATION_PROHIBITED", "Forbidden",
                    "Self-modification is unconditionally prohibited for " + action + ".");
        }
    }

    private UUID verifyApproverOrDelegate(Connection conn, Hrm05SecurityContext ctx) throws SQLException {
        denyAdminForR04R08(ctx);
        if (ctx.isPrincipal()) {
            return null; // Direct Principal (R05)
        }
        // Check active R05-created delegation (never honor legacy VICE_PRINCIPAL grant without active delegation)
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT id FROM hrm.approval_delegations " +
                "WHERE tenant_id = ? AND delegate_user_id = ? AND is_active = true " +
                "AND valid_from <= CURRENT_DATE AND valid_to >= CURRENT_DATE LIMIT 1")) {
            ps.setObject(1, ctx.getTenantId());
            ps.setObject(2, ctx.getUserId());
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) return (UUID) rs.getObject("id");
            }
        }
        throw new ProblemJson.ApiException(403, "HRM05_APPROVAL_FORBIDDEN", "Forbidden",
                "Requires Principal (R05) or an active R05-configured approval delegation.");
    }

    // =========================================================================
    // 1. Pay Components, Pay Grades, Templates, Statutory Slabs, Increment Policies (US-007..014)
    // =========================================================================

    public Map<String, Object> createPayComponent(Hrm05SecurityContext ctx, Map<String, Object> body) {
        requireHrManager(ctx);
        final String code = reqStr(body, "code").toUpperCase();
        final String name = reqStr(body, "name");
        final String category = reqStr(body, "category").toUpperCase();
        final String formulaType = JsonUtil.strOr(body, "formulaType", "FIXED").toUpperCase();
        final String formulaExpr = JsonUtil.str(body, "formulaExpression");
        final String dependsOn = JsonUtil.str(body, "dependsOnCode");
        final String roundingMode = JsonUtil.strOr(body, "roundingMode", "HALF_UP").toUpperCase();
        final int roundingScale = JsonUtil.integer(body, "roundingScale") != null ? JsonUtil.integer(body, "roundingScale").intValue() : 2;
        if (roundingScale != 0 && roundingScale != 2) {
            throw new ProblemJson.ApiException(422, "HRM05_INVALID_ROUNDING", "Unprocessable Entity", "roundingScale must be 0 or 2.");
        }
        final LocalDate effFrom = parseDateOr(JsonUtil.str(body, "effectiveFrom"), LocalDate.now());
        final int versionNo = JsonUtil.integer(body, "versionNo") != null ? JsonUtil.integer(body, "versionNo").intValue() : 1;

        return execTx(ctx, new Hrm05Database.SqlWork<Map<String, Object>>() {
            @Override
            public Map<String, Object> apply(Connection conn) throws SQLException {
                try (PreparedStatement ps = conn.prepareStatement(
                        "INSERT INTO hrm.pay_components " +
                        "(tenant_id, code, name, category, formula_type, formula_expression, depends_on_code, rounding_mode, rounding_scale, version_no, effective_from, status, created_by) " +
                        "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'ACTIVE', ?) RETURNING id, created_at")) {
                    ps.setObject(1, ctx.getTenantId());
                    ps.setString(2, code);
                    ps.setString(3, name);
                    ps.setString(4, category);
                    ps.setString(5, formulaType);
                    ps.setString(6, formulaExpr);
                    ps.setString(7, dependsOn);
                    ps.setString(8, roundingMode);
                    ps.setInt(9, roundingScale);
                    ps.setInt(10, versionNo);
                    ps.setDate(11, Date.valueOf(effFrom));
                    ps.setObject(12, ctx.getUserId());
                    try (ResultSet rs = ps.executeQuery()) {
                        rs.next();
                        UUID id = (UUID) rs.getObject("id");
                        writeAudit(conn, ctx, "HRM05_PAY_COMPONENT_CREATED", "pay_components", id.toString(), mapOf("code", code, "category", category));
                        Map<String, Object> res = new LinkedHashMap<String, Object>();
                        res.put("id", id.toString());
                        res.put("code", code);
                        res.put("name", name);
                        res.put("category", category);
                        res.put("formulaType", formulaType);
                        res.put("roundingMode", roundingMode);
                        res.put("roundingScale", Integer.valueOf(roundingScale));
                        res.put("versionNo", Integer.valueOf(versionNo));
                        res.put("status", "ACTIVE");
                        return res;
                    }
                }
            }
        });
    }

    public Map<String, Object> deactivatePayComponent(Hrm05SecurityContext ctx, final UUID componentId) {
        requireHrManager(ctx);
        return execTx(ctx, new Hrm05Database.SqlWork<Map<String, Object>>() {
            @Override
            public Map<String, Object> apply(Connection conn) throws SQLException {
                try (PreparedStatement ps = conn.prepareStatement(
                        "UPDATE hrm.pay_components SET status = 'INACTIVE', updated_at = now(), updated_by = ?, row_version = row_version + 1 " +
                        "WHERE tenant_id = ? AND id = ? RETURNING code, status")) {
                    ps.setObject(1, ctx.getUserId());
                    ps.setObject(2, ctx.getTenantId());
                    ps.setObject(3, componentId);
                    try (ResultSet rs = ps.executeQuery()) {
                        if (!rs.next()) {
                            throw new ProblemJson.ApiException(404, "HRM05_NOT_FOUND", "Not Found", "Pay component not found.");
                        }
                        writeAudit(conn, ctx, "HRM05_PAY_COMPONENT_DEACTIVATED", "pay_components", componentId.toString(), mapOf("code", rs.getString("code")));
                        return mapOf("id", componentId.toString(), "code", rs.getString("code"), "status", rs.getString("status"));
                    }
                }
            }
        });
    }

    public Map<String, Object> listPayComponents(Hrm05SecurityContext ctx) {
        requireCatalogReader(ctx);
        return execTx(ctx, new Hrm05Database.SqlWork<Map<String, Object>>() {
            @Override
            public Map<String, Object> apply(Connection conn) throws SQLException {
                List<Map<String, Object>> items = new ArrayList<Map<String, Object>>();
                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT id, code, name, category, formula_type, depends_on_code, rounding_mode, rounding_scale, version_no, effective_from, status " +
                        "FROM hrm.pay_components WHERE tenant_id = ? ORDER BY code, version_no DESC")) {
                    ps.setObject(1, ctx.getTenantId());
                    try (ResultSet rs = ps.executeQuery()) {
                        while (rs.next()) {
                            Map<String, Object> row = new LinkedHashMap<String, Object>();
                            row.put("id", rs.getObject("id").toString());
                            row.put("code", rs.getString("code"));
                            row.put("name", rs.getString("name"));
                            row.put("category", rs.getString("category"));
                            row.put("formulaType", rs.getString("formula_type"));
                            row.put("dependsOnCode", rs.getString("depends_on_code"));
                            row.put("roundingMode", rs.getString("rounding_mode"));
                            row.put("roundingScale", Integer.valueOf(rs.getInt("rounding_scale")));
                            row.put("versionNo", Integer.valueOf(rs.getInt("version_no")));
                            row.put("effectiveFrom", rs.getDate("effective_from").toString());
                            row.put("status", rs.getString("status"));
                            items.add(row);
                        }
                    }
                }
                return mapOf("items", items, "total", Integer.valueOf(items.size()));
            }
        });
    }

    public Map<String, Object> createPayGrade(Hrm05SecurityContext ctx, Map<String, Object> body) {
        requireHrManager(ctx);
        final String gradeCode = reqStr(body, "gradeCode").toUpperCase();
        final String name = reqStr(body, "name");
        final String designationRef = reqStr(body, "designationRef");
        final BigDecimal minCtc = reqDecimal(body, "minCtc");
        final BigDecimal maxCtc = reqDecimal(body, "maxCtc");
        if (minCtc.compareTo(BigDecimal.ZERO) < 0 || maxCtc.compareTo(minCtc) < 0) {
            throw new ProblemJson.ApiException(422, "HRM05_INVALID_CTC_BOUNDS", "Unprocessable Entity",
                    "minCtc must be >= 0 and <= maxCtc (Total CTC band per HRM05-OD-08).");
        }
        final LocalDate effFrom = parseDateOr(JsonUtil.str(body, "effectiveFrom"), LocalDate.now());
        final int versionNo = JsonUtil.integer(body, "versionNo") != null ? JsonUtil.integer(body, "versionNo").intValue() : 1;

        return execTx(ctx, new Hrm05Database.SqlWork<Map<String, Object>>() {
            @Override
            public Map<String, Object> apply(Connection conn) throws SQLException {
                try (PreparedStatement ps = conn.prepareStatement(
                        "INSERT INTO hrm.pay_grades " +
                        "(tenant_id, grade_code, name, designation_ref, min_ctc, max_ctc, version_no, effective_from, status, created_by) " +
                        "VALUES (?, ?, ?, ?, ?, ?, ?, ?, 'ACTIVE', ?) RETURNING id")) {
                    ps.setObject(1, ctx.getTenantId());
                    ps.setString(2, gradeCode);
                    ps.setString(3, name);
                    ps.setString(4, designationRef);
                    ps.setBigDecimal(5, minCtc.setScale(2, RoundingMode.HALF_UP));
                    ps.setBigDecimal(6, maxCtc.setScale(2, RoundingMode.HALF_UP));
                    ps.setInt(7, versionNo);
                    ps.setDate(8, Date.valueOf(effFrom));
                    ps.setObject(9, ctx.getUserId());
                    try (ResultSet rs = ps.executeQuery()) {
                        rs.next();
                        UUID id = (UUID) rs.getObject("id");
                        writeAudit(conn, ctx, "HRM05_PAY_GRADE_CREATED", "pay_grades", id.toString(),
                                mapOf("gradeCode", gradeCode, "designationRef", designationRef));
                        Map<String, Object> res = new LinkedHashMap<String, Object>();
                        res.put("id", id.toString());
                        res.put("gradeCode", gradeCode);
                        res.put("name", name);
                        res.put("designationRef", designationRef);
                        res.put("minCtc", minCtc.setScale(2, RoundingMode.HALF_UP).toPlainString());
                        res.put("maxCtc", maxCtc.setScale(2, RoundingMode.HALF_UP).toPlainString());
                        res.put("versionNo", Integer.valueOf(versionNo));
                        res.put("status", "ACTIVE");
                        return res;
                    }
                }
            }
        });
    }

    public Map<String, Object> listPayGrades(Hrm05SecurityContext ctx) {
        requireCatalogReader(ctx);
        return execTx(ctx, new Hrm05Database.SqlWork<Map<String, Object>>() {
            @Override
            public Map<String, Object> apply(Connection conn) throws SQLException {
                List<Map<String, Object>> items = new ArrayList<Map<String, Object>>();
                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT id, grade_code, name, designation_ref, min_ctc, max_ctc, version_no, effective_from, status " +
                        "FROM hrm.pay_grades WHERE tenant_id = ? ORDER BY grade_code, version_no DESC")) {
                    ps.setObject(1, ctx.getTenantId());
                    try (ResultSet rs = ps.executeQuery()) {
                        while (rs.next()) {
                            Map<String, Object> row = new LinkedHashMap<String, Object>();
                            row.put("id", rs.getObject("id").toString());
                            row.put("gradeCode", rs.getString("grade_code"));
                            row.put("name", rs.getString("name"));
                            row.put("designationRef", rs.getString("designation_ref"));
                            row.put("minCtc", ctx.isAuditor() ? "[MASKED]" : rs.getBigDecimal("min_ctc").toPlainString());
                            row.put("maxCtc", ctx.isAuditor() ? "[MASKED]" : rs.getBigDecimal("max_ctc").toPlainString());
                            row.put("versionNo", Integer.valueOf(rs.getInt("version_no")));
                            row.put("effectiveFrom", rs.getDate("effective_from").toString());
                            row.put("status", rs.getString("status"));
                            items.add(row);
                        }
                    }
                }
                return mapOf("items", items, "total", Integer.valueOf(items.size()));
            }
        });
    }

    public Map<String, Object> attachGradeTemplate(Hrm05SecurityContext ctx, final UUID gradeId, Map<String, Object> body) {
        requireHrManager(ctx);
        final List<Map<String, Object>> rawItems = JsonUtil.mapList(body, "items");
        if (rawItems.isEmpty()) {
            throw new ProblemJson.ApiException(422, "HRM05_EMPTY_TEMPLATE", "Unprocessable Entity", "Template must include at least one component.");
        }
        return execTx(ctx, new Hrm05Database.SqlWork<Map<String, Object>>() {
            @Override
            public Map<String, Object> apply(Connection conn) throws SQLException {
                List<PayCalculationEngine.ComponentInput> inputs = new ArrayList<PayCalculationEngine.ComponentInput>();
                int order = 1;
                for (Map<String, Object> item : rawItems) {
                    UUID compId = UUID.fromString(reqStr(item, "payComponentId"));
                    try (PreparedStatement ps = conn.prepareStatement(
                            "SELECT code, name, category, formula_type, depends_on_code, rounding_mode, rounding_scale " +
                            "FROM hrm.pay_components WHERE tenant_id = ? AND id = ? AND status = 'ACTIVE'")) {
                        ps.setObject(1, ctx.getTenantId());
                        ps.setObject(2, compId);
                        try (ResultSet rs = ps.executeQuery()) {
                            if (!rs.next()) {
                                throw new ProblemJson.ApiException(422, "HRM05_COMPONENT_INACTIVE", "Unprocessable Entity",
                                        "Pay component " + compId + " is missing or INACTIVE.");
                            }
                            BigDecimal defVal = JsonUtil.decimal(item, "defaultValue");
                            inputs.add(new PayCalculationEngine.ComponentInput(
                                    rs.getString("code"), rs.getString("name"), rs.getString("category"),
                                    rs.getString("formula_type"), rs.getString("depends_on_code"),
                                    defVal, rs.getString("rounding_mode"), rs.getInt("rounding_scale"), order++
                            ));
                        }
                    }
                }
                // Enforce DAG cycle detection (US-010)
                PayCalculationEngine.validateNoCycles(inputs);

                int idx = 1;
                for (Map<String, Object> item : rawItems) {
                    UUID compId = UUID.fromString(reqStr(item, "payComponentId"));
                    BigDecimal defVal = JsonUtil.decimal(item, "defaultValue");
                    if (defVal == null) defVal = BigDecimal.ZERO;
                    try (PreparedStatement ps = conn.prepareStatement(
                            "INSERT INTO hrm.pay_grade_templates (tenant_id, pay_grade_id, pay_component_id, display_order, default_value, is_mandatory, created_by) " +
                            "VALUES (?, ?, ?, ?, ?, ?, ?) " +
                            "ON CONFLICT (tenant_id, pay_grade_id, pay_component_id) DO UPDATE SET display_order = EXCLUDED.display_order, default_value = EXCLUDED.default_value, updated_at = now()")) {
                        ps.setObject(1, ctx.getTenantId());
                        ps.setObject(2, gradeId);
                        ps.setObject(3, compId);
                        ps.setInt(4, idx++);
                        ps.setBigDecimal(5, defVal);
                        ps.setBoolean(6, !Boolean.FALSE.equals(JsonUtil.bool(item, "isMandatory")));
                        ps.setObject(7, ctx.getUserId());
                        ps.executeUpdate();
                    }
                }
                writeAudit(conn, ctx, "HRM05_GRADE_TEMPLATE_UPDATED", "pay_grade_templates", gradeId.toString(),
                        mapOf("componentCount", Integer.valueOf(rawItems.size())));
                return mapOf("payGradeId", gradeId.toString(), "componentCount", Integer.valueOf(rawItems.size()), "cycleCheck", "PASSED");
            }
        });
    }

    public Map<String, Object> createStatutorySlab(Hrm05SecurityContext ctx, Map<String, Object> body) {
        requireHrManager(ctx);
        final String slabType = reqStr(body, "slabType").toUpperCase();
        final String stateCode = JsonUtil.str(body, "stateCode");
        if ("PT".equals(slabType) && (stateCode == null || stateCode.isEmpty())) {
            throw new ProblemJson.ApiException(422, "HRM05_PT_STATE_REQUIRED", "Unprocessable Entity",
                    "stateCode is mandatory for Professional Tax (PT) slabs (HRM05-OD-01).");
        }
        final String slabVersion = reqStr(body, "slabVersion");
        final LocalDate effFrom = parseDateOr(JsonUtil.str(body, "effectiveFrom"), LocalDate.now());
        final String rulesJson = JsonUtil.toJson(body.get("rules") != null ? body.get("rules") : new LinkedHashMap<String, Object>());

        return execTx(ctx, new Hrm05Database.SqlWork<Map<String, Object>>() {
            @Override
            public Map<String, Object> apply(Connection conn) throws SQLException {
                try (PreparedStatement ps = conn.prepareStatement(
                        "INSERT INTO hrm.statutory_slabs (tenant_id, slab_type, state_code, slab_version, effective_from, rules_json, status, created_by) " +
                        "VALUES (?, ?, ?, ?, ?, ?::jsonb, 'ACTIVE', ?) RETURNING id")) {
                    ps.setObject(1, ctx.getTenantId());
                    ps.setString(2, slabType);
                    ps.setString(3, stateCode);
                    ps.setString(4, slabVersion);
                    ps.setDate(5, Date.valueOf(effFrom));
                    ps.setString(6, rulesJson);
                    ps.setObject(7, ctx.getUserId());
                    try (ResultSet rs = ps.executeQuery()) {
                        rs.next();
                        UUID id = (UUID) rs.getObject("id");
                        writeAudit(conn, ctx, "HRM05_STATUTORY_SLAB_CREATED", "statutory_slabs", id.toString(),
                                mapOf("slabType", slabType, "stateCode", stateCode, "slabVersion", slabVersion));
                        return mapOf("id", id.toString(), "slabType", slabType, "stateCode", stateCode, "slabVersion", slabVersion, "status", "ACTIVE");
                    }
                }
            }
        });
    }

    public Map<String, Object> listStatutorySlabs(Hrm05SecurityContext ctx) {
        requireCatalogReader(ctx);
        return execTx(ctx, new Hrm05Database.SqlWork<Map<String, Object>>() {
            @Override
            public Map<String, Object> apply(Connection conn) throws SQLException {
                List<Map<String, Object>> items = new ArrayList<Map<String, Object>>();
                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT id, slab_type, state_code, slab_version, effective_from, rules_json, status " +
                        "FROM hrm.statutory_slabs WHERE tenant_id = ? ORDER BY slab_type, state_code NULLS FIRST, effective_from DESC")) {
                    ps.setObject(1, ctx.getTenantId());
                    try (ResultSet rs = ps.executeQuery()) {
                        while (rs.next()) {
                            Map<String, Object> row = new LinkedHashMap<String, Object>();
                            row.put("id", rs.getObject("id").toString());
                            row.put("slabType", rs.getString("slab_type"));
                            row.put("stateCode", rs.getString("state_code"));
                            row.put("slabVersion", rs.getString("slab_version"));
                            row.put("effectiveFrom", rs.getDate("effective_from").toString());
                            row.put("rules", JsonUtil.parseAny(rs.getString("rules_json")));
                            row.put("status", rs.getString("status"));
                            items.add(row);
                        }
                    }
                }
                return mapOf("items", items, "total", Integer.valueOf(items.size()));
            }
        });
    }

    public Map<String, Object> createIncrementPolicy(Hrm05SecurityContext ctx, Map<String, Object> body) {
        requireHrManager(ctx);
        final String cycleRef = reqStr(body, "appraisalCycleRef");
        final String ratingBand = reqStr(body, "ratingBand");
        final UUID payGradeId = optUuid(JsonUtil.str(body, "payGradeId"));
        final String mode = JsonUtil.strOr(body, "incrementMode", "PERCENTAGE").toUpperCase();
        final BigDecimal minVal = reqDecimal(body, "minPct");
        final BigDecimal defVal = reqDecimal(body, "defaultPct");
        final BigDecimal maxVal = reqDecimal(body, "maxPct");
        final LocalDate effFrom = parseDateOr(JsonUtil.str(body, "effectiveFrom"), LocalDate.now());

        return execTx(ctx, new Hrm05Database.SqlWork<Map<String, Object>>() {
            @Override
            public Map<String, Object> apply(Connection conn) throws SQLException {
                try (PreparedStatement ps = conn.prepareStatement(
                        "INSERT INTO hrm.increment_policies (tenant_id, appraisal_cycle_ref, rating_band, pay_grade_id, increment_mode, min_value, default_value, max_value, effective_from, created_by) " +
                        "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?) RETURNING id")) {
                    ps.setObject(1, ctx.getTenantId());
                    ps.setString(2, cycleRef);
                    ps.setString(3, ratingBand);
                    ps.setObject(4, payGradeId);
                    ps.setString(5, mode);
                    ps.setBigDecimal(6, minVal);
                    ps.setBigDecimal(7, defVal);
                    ps.setBigDecimal(8, maxVal);
                    ps.setDate(9, Date.valueOf(effFrom));
                    ps.setObject(10, ctx.getUserId());
                    try (ResultSet rs = ps.executeQuery()) {
                        rs.next();
                        UUID id = (UUID) rs.getObject("id");
                        writeAudit(conn, ctx, "HRM05_INCREMENT_POLICY_CREATED", "increment_policies", id.toString(),
                                mapOf("appraisalCycleRef", cycleRef, "ratingBand", ratingBand));
                        return mapOf("id", id.toString(), "appraisalCycleRef", cycleRef, "ratingBand", ratingBand, "defaultValue", defVal.toPlainString());
                    }
                }
            }
        });
    }

    // =========================================================================
    // 2. Salary Fixations, Preview, 2-Stage SoD Approval, Delegation & Reversal (US-015..029)
    // =========================================================================

    public Map<String, Object> previewFixation(Hrm05SecurityContext ctx, Map<String, Object> body) {
        requireHrWriter(ctx);
        List<PayCalculationEngine.ComponentInput> inputs = parseComponentInputs(body);
        PayCalculationEngine.CalculationResult calc = PayCalculationEngine.calculate(inputs);
        List<Map<String, Object>> lineMaps = new ArrayList<Map<String, Object>>();
        for (PayCalculationEngine.CalculatedLine line : calc.lines) {
            lineMaps.add(line.toMap());
        }
        Map<String, Object> res = new LinkedHashMap<String, Object>();
        res.put("previewOnly", Boolean.TRUE);
        res.put("grossMonthly", calc.grossMonthly.toPlainString());
        res.put("totalCtcMonthly", calc.totalCtcMonthly.toPlainString());
        res.put("totalCtcAnnual", calc.totalCtcAnnual.toPlainString());
        res.put("items", lineMaps);
        res.put("note", "Gross & Total CTC structure preview only; proration, monthly statutory deductions, and net pay are executed by FIN-06 (HRM05-OD-13).");
        return res;
    }

    public Map<String, Object> draftFixation(Hrm05SecurityContext ctx, Map<String, Object> body) {
        requireHrWriter(ctx);
        final UUID employeeId = UUID.fromString(reqStr(body, "employeeId"));
        checkNoSelfModification(ctx, employeeId, "DRAFT_FIXATION");
        final UUID campusId = optUuid(JsonUtil.str(body, "campusId")) != null ? optUuid(JsonUtil.str(body, "campusId")) : ctx.getCollegeId();
        final UUID payGradeId = UUID.fromString(reqStr(body, "payGradeId"));
        final String designationRef = reqStr(body, "designationRef");
        final String reason = JsonUtil.strOr(body, "fixationReason", "NEW_HIRE").toUpperCase();
        final LocalDate effFrom = LocalDate.parse(reqStr(body, "effectiveFrom"));
        final LocalDate effTo = JsonUtil.str(body, "effectiveTo") != null ? LocalDate.parse(JsonUtil.str(body, "effectiveTo")) : null;
        final boolean exceptionFlag = Boolean.TRUE.equals(JsonUtil.bool(body, "exceptionFlag"));
        final String exceptionJustification = JsonUtil.str(body, "exceptionJustification");
        final UUID priorFixationId = optUuid(JsonUtil.str(body, "priorFixationId"));
        final UUID bulkRunId = optUuid(JsonUtil.str(body, "bulkRunId"));

        final List<PayCalculationEngine.ComponentInput> inputs = parseComponentInputs(body);
        final PayCalculationEngine.CalculationResult calc = PayCalculationEngine.calculate(inputs);

        return execTx(ctx, new Hrm05Database.SqlWork<Map<String, Object>>() {
            @Override
            public Map<String, Object> apply(Connection conn) throws SQLException {
                // Validate pay grade designation match & Total CTC bounds (US-015, US-018, HRM05-OD-03/08)
                BigDecimal minCtc;
                BigDecimal maxCtc;
                String gradeDesignation;
                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT designation_ref, min_ctc, max_ctc FROM hrm.pay_grades WHERE tenant_id = ? AND id = ? AND status = 'ACTIVE'")) {
                    ps.setObject(1, ctx.getTenantId());
                    ps.setObject(2, payGradeId);
                    try (ResultSet rs = ps.executeQuery()) {
                        if (!rs.next()) {
                            throw new ProblemJson.ApiException(404, "HRM05_GRADE_NOT_FOUND", "Not Found", "Active pay grade not found.");
                        }
                        gradeDesignation = rs.getString("designation_ref");
                        minCtc = rs.getBigDecimal("min_ctc");
                        maxCtc = rs.getBigDecimal("max_ctc");
                    }
                }
                if (!gradeDesignation.equalsIgnoreCase(designationRef) && !exceptionFlag) {
                    throw new ProblemJson.ApiException(422, "HRM05_DESIGNATION_MISMATCH", "Unprocessable Entity",
                            "Employee designation does not match pay grade designationRef (set exceptionFlag=true with justification for R05 approval).");
                }
                boolean outOfBand = calc.totalCtcAnnual.compareTo(minCtc) < 0 || calc.totalCtcAnnual.compareTo(maxCtc) > 0;
                if (outOfBand && (!exceptionFlag || exceptionJustification == null || exceptionJustification.isEmpty())) {
                    throw new ProblemJson.ApiException(422, "HRM05_OUT_OF_BAND", "Unprocessable Entity",
                            "Proposed Total CTC is outside pay grade [minCtc, maxCtc] bounds; explicit exceptionFlag=true and exceptionJustification required (HRM05-OD-03).");
                }

                UUID fixationId;
                try (PreparedStatement ps = conn.prepareStatement(
                        "INSERT INTO hrm.salary_fixations " +
                        "(tenant_id, employee_id, campus_id, pay_grade_id, designation_ref, fixation_reason, effective_from, effective_to, " +
                        "gross_monthly, total_ctc_monthly, total_ctc_annual, exception_flag, exception_justification, status, drafter_id, prior_fixation_id, bulk_run_id, created_by) " +
                        "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'DRAFT', ?, ?, ?, ?) RETURNING id")) {
                    ps.setObject(1, ctx.getTenantId());
                    ps.setObject(2, employeeId);
                    ps.setObject(3, campusId);
                    ps.setObject(4, payGradeId);
                    ps.setString(5, designationRef);
                    ps.setString(6, reason);
                    ps.setDate(7, Date.valueOf(effFrom));
                    ps.setDate(8, effTo != null ? Date.valueOf(effTo) : null);
                    ps.setBigDecimal(9, calc.grossMonthly);
                    ps.setBigDecimal(10, calc.totalCtcMonthly);
                    ps.setBigDecimal(11, calc.totalCtcAnnual);
                    ps.setBoolean(12, exceptionFlag || outOfBand);
                    ps.setString(13, exceptionJustification);
                    ps.setObject(14, ctx.getUserId());
                    ps.setObject(15, priorFixationId);
                    ps.setObject(16, bulkRunId);
                    ps.setObject(17, ctx.getUserId());
                    try (ResultSet rs = ps.executeQuery()) {
                        rs.next();
                        fixationId = (UUID) rs.getObject("id");
                    }
                }
                insertFixationItems(conn, ctx, fixationId, calc.lines);
                writeAudit(conn, ctx, "HRM05_FIXATION_DRAFTED", "salary_fixations", fixationId.toString(),
                        mapOf("employeeRef", employeeId.toString(), "reason", reason, "effectiveFrom", effFrom.toString(), "status", "DRAFT"));
                return loadFixation(conn, ctx, fixationId, false);
            }
        });
    }

    public Map<String, Object> editFixation(Hrm05SecurityContext ctx, final UUID fixationId, final Integer expectedVersion, Map<String, Object> body) {
        requireHrWriter(ctx);
        final List<PayCalculationEngine.ComponentInput> inputs = parseComponentInputs(body);
        final PayCalculationEngine.CalculationResult calc = PayCalculationEngine.calculate(inputs);

        return execTx(ctx, new Hrm05Database.SqlWork<Map<String, Object>>() {
            @Override
            public Map<String, Object> apply(Connection conn) throws SQLException {
                UUID empId;
                String status;
                int currentVersion;
                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT employee_id, status, row_version FROM hrm.salary_fixations WHERE tenant_id = ? AND id = ? FOR UPDATE")) {
                    ps.setObject(1, ctx.getTenantId());
                    ps.setObject(2, fixationId);
                    try (ResultSet rs = ps.executeQuery()) {
                        if (!rs.next()) throw new ProblemJson.ApiException(404, "HRM05_NOT_FOUND", "Not Found", "Fixation not found.");
                        empId = (UUID) rs.getObject("employee_id");
                        status = rs.getString("status");
                        currentVersion = rs.getInt("row_version");
                    }
                }
                checkNoSelfModification(ctx, empId, "EDIT_FIXATION");
                if (!"DRAFT".equals(status) && !"REJECTED".equals(status)) {
                    throw new ProblemJson.ApiException(409, "HRM05_INVALID_STATE", "Conflict", "Only DRAFT or REJECTED fixations may be edited.");
                }
                if (expectedVersion != null && expectedVersion.intValue() != currentVersion) {
                    throw new ProblemJson.ApiException(409, "HRM05_VERSION_CONFLICT", "Conflict",
                            "Optimistic concurrency version mismatch (expected " + expectedVersion + ", actual " + currentVersion + ").");
                }
                try (PreparedStatement ps = conn.prepareStatement(
                        "UPDATE hrm.salary_fixations SET gross_monthly = ?, total_ctc_monthly = ?, total_ctc_annual = ?, " +
                        "last_edited_by = ?, status = 'DRAFT', updated_at = now(), updated_by = ?, row_version = row_version + 1 " +
                        "WHERE tenant_id = ? AND id = ?")) {
                    ps.setBigDecimal(1, calc.grossMonthly);
                    ps.setBigDecimal(2, calc.totalCtcMonthly);
                    ps.setBigDecimal(3, calc.totalCtcAnnual);
                    ps.setObject(4, ctx.getUserId());
                    ps.setObject(5, ctx.getUserId());
                    ps.setObject(6, ctx.getTenantId());
                    ps.setObject(7, fixationId);
                    ps.executeUpdate();
                }
                try (PreparedStatement del = conn.prepareStatement("DELETE FROM hrm.salary_fixation_items WHERE tenant_id = ? AND fixation_id = ?")) {
                    del.setObject(1, ctx.getTenantId());
                    del.setObject(2, fixationId);
                    del.executeUpdate();
                }
                insertFixationItems(conn, ctx, fixationId, calc.lines);
                writeAudit(conn, ctx, "HRM05_FIXATION_EDITED", "salary_fixations", fixationId.toString(),
                        mapOf("employeeRef", empId.toString(), "newVersion", Integer.valueOf(currentVersion + 1)));
                return loadFixation(conn, ctx, fixationId, false);
            }
        });
    }

    /**
     * Stage-1 Submit (HRM05-OD-11): R18 DRAFT -> PENDING_HR_REVIEW; small-team R17 DRAFT -> PENDING_APPROVAL.
     */
    public Map<String, Object> submitFixation(Hrm05SecurityContext ctx, final UUID fixationId) {
        requireHrWriter(ctx);
        return execTx(ctx, new Hrm05Database.SqlWork<Map<String, Object>>() {
            @Override
            public Map<String, Object> apply(Connection conn) throws SQLException {
                UUID empId;
                String status;
                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT employee_id, status FROM hrm.salary_fixations WHERE tenant_id = ? AND id = ? FOR UPDATE")) {
                    ps.setObject(1, ctx.getTenantId());
                    ps.setObject(2, fixationId);
                    try (ResultSet rs = ps.executeQuery()) {
                        if (!rs.next()) throw new ProblemJson.ApiException(404, "HRM05_NOT_FOUND", "Not Found", "Fixation not found.");
                        empId = (UUID) rs.getObject("employee_id");
                        status = rs.getString("status");
                    }
                }
                checkNoSelfModification(ctx, empId, "SUBMIT_FIXATION");
                if (!"DRAFT".equals(status)) {
                    throw new ProblemJson.ApiException(409, "HRM05_INVALID_STATE", "Conflict", "Only DRAFT fixations can be submitted.");
                }
                String nextStatus = ctx.isHrManager() ? "PENDING_APPROVAL" : "PENDING_HR_REVIEW";
                try (PreparedStatement ps = conn.prepareStatement(
                        "UPDATE hrm.salary_fixations SET status = ?, submitted_by = ?, updated_at = now(), updated_by = ?, row_version = row_version + 1 " +
                        "WHERE tenant_id = ? AND id = ?")) {
                    ps.setString(1, nextStatus);
                    ps.setObject(2, ctx.getUserId());
                    ps.setObject(3, ctx.getUserId());
                    ps.setObject(4, ctx.getTenantId());
                    ps.setObject(5, fixationId);
                    ps.executeUpdate();
                }
                writeAudit(conn, ctx, "HRM05_FIXATION_SUBMITTED", "salary_fixations", fixationId.toString(),
                        mapOf("employeeRef", empId.toString(), "status", nextStatus));
                upstream.emitNotification(ctx, "HRM05_SUBMITTED", fixationId.toString(), nextStatus);
                return loadFixation(conn, ctx, fixationId, false);
            }
        });
    }

    /**
     * Stage-1 HR Manager Review (HRM05-OD-11): R17 (!= drafter/editor/submitter) PENDING_HR_REVIEW -> PENDING_APPROVAL.
     */
    public Map<String, Object> hrReviewFixation(Hrm05SecurityContext ctx, final UUID fixationId) {
        requireHrManager(ctx);
        return execTx(ctx, new Hrm05Database.SqlWork<Map<String, Object>>() {
            @Override
            public Map<String, Object> apply(Connection conn) throws SQLException {
                UUID empId, drafterId, editorId, submitterId;
                String status;
                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT employee_id, status, drafter_id, last_edited_by, submitted_by FROM hrm.salary_fixations WHERE tenant_id = ? AND id = ? FOR UPDATE")) {
                    ps.setObject(1, ctx.getTenantId());
                    ps.setObject(2, fixationId);
                    try (ResultSet rs = ps.executeQuery()) {
                        if (!rs.next()) throw new ProblemJson.ApiException(404, "HRM05_NOT_FOUND", "Not Found", "Fixation not found.");
                        empId = (UUID) rs.getObject("employee_id");
                        status = rs.getString("status");
                        drafterId = (UUID) rs.getObject("drafter_id");
                        editorId = (UUID) rs.getObject("last_edited_by");
                        submitterId = (UUID) rs.getObject("submitted_by");
                    }
                }
                checkNoSelfModification(ctx, empId, "HR_REVIEW_FIXATION");
                if (ctx.getUserId().equals(drafterId) || ctx.getUserId().equals(editorId) || ctx.getUserId().equals(submitterId)) {
                    recordRefusedSecurityAudit(ctx, "HRM05_SOD_REFUSED", fixationId, "HR_REVIEW_BY_DRAFTER_EDITOR_SUBMITTER");
                    throw new ProblemJson.ApiException(403, "SOD_VIOLATION", "Forbidden",
                            "SoD violation: drafter, editor, or submitter cannot perform Stage-1 HR review.");
                }
                if (!"PENDING_HR_REVIEW".equals(status)) {
                    throw new ProblemJson.ApiException(409, "HRM05_INVALID_STATE", "Conflict", "Fixation is not in PENDING_HR_REVIEW.");
                }
                try (PreparedStatement ps = conn.prepareStatement(
                        "UPDATE hrm.salary_fixations SET status = 'PENDING_APPROVAL', hr_reviewed_by = ?, hr_reviewed_at = now(), updated_at = now(), updated_by = ?, row_version = row_version + 1 " +
                        "WHERE tenant_id = ? AND id = ?")) {
                    ps.setObject(1, ctx.getUserId());
                    ps.setObject(2, ctx.getUserId());
                    ps.setObject(3, ctx.getTenantId());
                    ps.setObject(4, fixationId);
                    ps.executeUpdate();
                }
                writeAudit(conn, ctx, "HRM05_FIXATION_HR_REVIEWED", "salary_fixations", fixationId.toString(),
                        mapOf("employeeRef", empId.toString(), "status", "PENDING_APPROVAL"));
                return loadFixation(conn, ctx, fixationId, false);
            }
        });
    }

    /**
     * Stage-2 Principal (R05 or active R05 delegate) Approval (US-019, US-025, US-026, US-029).
     * Non-destructive effective-dated history: closes prior open-ended APPROVED fixation at effective_from - 1.
     */
    public Map<String, Object> approveFixation(Hrm05SecurityContext ctx, final UUID fixationId, final String idempotencyKey) {
        return execTx(ctx, new Hrm05Database.SqlWork<Map<String, Object>>() {
            @Override
            public Map<String, Object> apply(Connection conn) throws SQLException {
                UUID delegationId = verifyApproverOrDelegate(conn, ctx);
                UUID empId, drafterId, editorId, submitterId, reviewerId;
                String status, reason, gradeCode = "";
                LocalDate effFrom;
                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT sf.employee_id, sf.status, sf.fixation_reason, sf.effective_from, sf.drafter_id, sf.last_edited_by, sf.submitted_by, sf.hr_reviewed_by, sf.idempotency_key, pg.grade_code " +
                        "FROM hrm.salary_fixations sf JOIN hrm.pay_grades pg ON pg.id = sf.pay_grade_id " +
                        "WHERE sf.tenant_id = ? AND sf.id = ? FOR UPDATE OF sf")) {
                    ps.setObject(1, ctx.getTenantId());
                    ps.setObject(2, fixationId);
                    try (ResultSet rs = ps.executeQuery()) {
                        if (!rs.next()) throw new ProblemJson.ApiException(404, "HRM05_NOT_FOUND", "Not Found", "Fixation not found.");
                        empId = (UUID) rs.getObject("employee_id");
                        status = rs.getString("status");
                        reason = rs.getString("fixation_reason");
                        effFrom = rs.getDate("effective_from").toLocalDate();
                        drafterId = (UUID) rs.getObject("drafter_id");
                        editorId = (UUID) rs.getObject("last_edited_by");
                        submitterId = (UUID) rs.getObject("submitted_by");
                        reviewerId = (UUID) rs.getObject("hr_reviewed_by");
                        gradeCode = rs.getString("grade_code");
                        if ("APPROVED".equals(status) && idempotencyKey != null && idempotencyKey.equals(rs.getString("idempotency_key"))) {
                            return loadFixation(conn, ctx, fixationId, false);
                        }
                    }
                }
                checkNoSelfModification(ctx, empId, "APPROVE_FIXATION");
                if (ctx.getUserId().equals(drafterId) || ctx.getUserId().equals(editorId)
                        || ctx.getUserId().equals(submitterId) || ctx.getUserId().equals(reviewerId)) {
                    recordRefusedSecurityAudit(ctx, "HRM05_SOD_REFUSED", fixationId, "APPROVE_BY_PRIOR_ACTOR");
                    throw new ProblemJson.ApiException(403, "SOD_VIOLATION", "Forbidden",
                            "SoD violation (D-RBAC-M13): drafter, editor, submitter, or reviewer cannot approve this fixation.");
                }
                if (!"PENDING_APPROVAL".equals(status)) {
                    throw new ProblemJson.ApiException(409, "HRM05_INVALID_STATE", "Conflict", "Fixation must be in PENDING_APPROVAL.");
                }

                // Effective-date non-destructive closure of prior open-ended APPROVED fixation (US-019)
                closePriorOpenEndedFixation(conn, ctx, empId, fixationId, effFrom);

                UUID letterDocRef = UUID.randomUUID(); // Governed STM-06 fixation letter ref (US-029)
                try (PreparedStatement ps = conn.prepareStatement(
                        "UPDATE hrm.salary_fixations SET status = 'APPROVED', approved_by = ?, approved_at = now(), " +
                        "delegation_id = ?, letter_document_ref = ?, idempotency_key = COALESCE(?, idempotency_key), " +
                        "updated_at = now(), updated_by = ?, row_version = row_version + 1 " +
                        "WHERE tenant_id = ? AND id = ?")) {
                    ps.setObject(1, ctx.getUserId());
                    ps.setObject(2, delegationId);
                    ps.setObject(3, letterDocRef);
                    ps.setString(4, idempotencyKey);
                    ps.setObject(5, ctx.getUserId());
                    ps.setObject(6, ctx.getTenantId());
                    ps.setObject(7, fixationId);
                    ps.executeUpdate();
                }

                Map<String, Object> evtData = new LinkedHashMap<String, Object>();
                evtData.put("tenantId", ctx.getTenantId().toString());
                evtData.put("employeeRef", empId.toString());
                evtData.put("fixationId", fixationId.toString());
                evtData.put("fixationReason", reason);
                evtData.put("effectiveFrom", effFrom.toString());
                evtData.put("payGradeCode", gradeCode);
                evtData.put("status", "APPROVED");
                evtData.put("approvedByActorRef", ctx.getUserId().toString());
                writeAudit(conn, ctx, "HRM05_FIXATION_APPROVED", "salary_fixations", fixationId.toString(), evtData);
                writeOutbox(conn, ctx, "PayrollFixationApproved", "salary_fixations", fixationId, evtData);
                upstream.emitNotification(ctx, "HRM05_APPROVED", fixationId.toString(), "APPROVED");
                return loadFixation(conn, ctx, fixationId, false);
            }
        });
    }

    /**
     * Top-of-Chain External Trust/Board Approval for Principal's own fixation (US-027).
     */
    public Map<String, Object> recordBoardApproval(Hrm05SecurityContext ctx, final UUID fixationId, Map<String, Object> body) {
        requireHrManager(ctx);
        final String extRef = reqStr(body, "externalApprovalRef");
        final LocalDate resDate = LocalDate.parse(reqStr(body, "boardResolutionDate"));
        final UUID docRef = UUID.fromString(reqStr(body, "documentRef"));

        return execTx(ctx, new Hrm05Database.SqlWork<Map<String, Object>>() {
            @Override
            public Map<String, Object> apply(Connection conn) throws SQLException {
                UUID empId, drafterId, editorId;
                LocalDate effFrom;
                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT employee_id, drafter_id, last_edited_by, effective_from FROM hrm.salary_fixations WHERE tenant_id = ? AND id = ? FOR UPDATE")) {
                    ps.setObject(1, ctx.getTenantId());
                    ps.setObject(2, fixationId);
                    try (ResultSet rs = ps.executeQuery()) {
                        if (!rs.next()) throw new ProblemJson.ApiException(404, "HRM05_NOT_FOUND", "Not Found", "Fixation not found.");
                        empId = (UUID) rs.getObject("employee_id");
                        drafterId = (UUID) rs.getObject("drafter_id");
                        editorId = (UUID) rs.getObject("last_edited_by");
                        effFrom = rs.getDate("effective_from").toLocalDate();
                    }
                }
                checkNoSelfModification(ctx, empId, "RECORD_BOARD_APPROVAL");
                if (ctx.getUserId().equals(drafterId) || ctx.getUserId().equals(editorId)) {
                    recordRefusedSecurityAudit(ctx, "HRM05_SOD_REFUSED", fixationId, "BOARD_APPROVAL_BY_DRAFTER");
                    throw new ProblemJson.ApiException(403, "SOD_VIOLATION", "Forbidden",
                            "Top-of-chain SoD: HR Manager recording Board approval must not be the drafter or editor.");
                }
                closePriorOpenEndedFixation(conn, ctx, empId, fixationId, effFrom);
                try (PreparedStatement ps = conn.prepareStatement(
                        "UPDATE hrm.salary_fixations SET status = 'APPROVED', approved_by = ?, approved_at = now(), " +
                        "external_approval_ref = ?, board_resolution_date = ?, board_document_ref = ?, updated_at = now(), updated_by = ?, row_version = row_version + 1 " +
                        "WHERE tenant_id = ? AND id = ?")) {
                    ps.setObject(1, ctx.getUserId());
                    ps.setString(2, extRef);
                    ps.setDate(3, Date.valueOf(resDate));
                    ps.setObject(4, docRef);
                    ps.setObject(5, ctx.getUserId());
                    ps.setObject(6, ctx.getTenantId());
                    ps.setObject(7, fixationId);
                    ps.executeUpdate();
                }
                writeAudit(conn, ctx, "HRM05_BOARD_APPROVAL_RECORDED", "salary_fixations", fixationId.toString(),
                        mapOf("employeeRef", empId.toString(), "externalApprovalRef", extRef, "boardDocumentRef", docRef.toString()));
                return loadFixation(conn, ctx, fixationId, false);
            }
        });
    }

    public Map<String, Object> rejectFixation(Hrm05SecurityContext ctx, final UUID fixationId, Map<String, Object> body) {
        final String reason = JsonUtil.str(body, "rejectionReason");
        if (reason == null || reason.isEmpty()) {
            throw new ProblemJson.ApiException(422, "HRM05_REJECTION_REASON_REQUIRED", "Unprocessable Entity", "rejectionReason is mandatory.");
        }
        return execTx(ctx, new Hrm05Database.SqlWork<Map<String, Object>>() {
            @Override
            public Map<String, Object> apply(Connection conn) throws SQLException {
                if (!ctx.isHrManager()) verifyApproverOrDelegate(conn, ctx);
                try (PreparedStatement ps = conn.prepareStatement(
                        "UPDATE hrm.salary_fixations SET status = 'REJECTED', rejection_reason = ?, updated_at = now(), updated_by = ?, row_version = row_version + 1 " +
                        "WHERE tenant_id = ? AND id = ? AND status IN ('PENDING_HR_REVIEW','PENDING_APPROVAL') RETURNING employee_id")) {
                    ps.setString(1, reason);
                    ps.setObject(2, ctx.getUserId());
                    ps.setObject(3, ctx.getTenantId());
                    ps.setObject(4, fixationId);
                    try (ResultSet rs = ps.executeQuery()) {
                        if (!rs.next()) throw new ProblemJson.ApiException(409, "HRM05_INVALID_STATE", "Conflict", "Fixation cannot be rejected in its current state.");
                        writeAudit(conn, ctx, "HRM05_FIXATION_REJECTED", "salary_fixations", fixationId.toString(),
                                mapOf("employeeRef", rs.getObject("employee_id").toString(), "reason", SecurityMasker.mask(reason)));
                        return loadFixation(conn, ctx, fixationId, false);
                    }
                }
            }
        });
    }

    public Map<String, Object> withdrawFixation(Hrm05SecurityContext ctx, final UUID fixationId) {
        requireHrWriter(ctx);
        return execTx(ctx, new Hrm05Database.SqlWork<Map<String, Object>>() {
            @Override
            public Map<String, Object> apply(Connection conn) throws SQLException {
                try (PreparedStatement ps = conn.prepareStatement(
                        "UPDATE hrm.salary_fixations SET status = 'WITHDRAWN', updated_at = now(), updated_by = ?, row_version = row_version + 1 " +
                        "WHERE tenant_id = ? AND id = ? AND status IN ('DRAFT','PENDING_HR_REVIEW','PENDING_APPROVAL') RETURNING id")) {
                    ps.setObject(1, ctx.getUserId());
                    ps.setObject(2, ctx.getTenantId());
                    ps.setObject(3, fixationId);
                    try (ResultSet rs = ps.executeQuery()) {
                        if (!rs.next()) throw new ProblemJson.ApiException(409, "HRM05_INVALID_STATE", "Conflict", "Only DRAFT/PENDING fixations can be withdrawn.");
                        writeAudit(conn, ctx, "HRM05_FIXATION_WITHDRAWN", "salary_fixations", fixationId.toString(), mapOf("status", "WITHDRAWN"));
                        return loadFixation(conn, ctx, fixationId, false);
                    }
                }
            }
        });
    }

    public Map<String, Object> reverseFixation(Hrm05SecurityContext ctx, final UUID fixationId, Map<String, Object> body) {
        final String reason = reqStr(body, "reversalReason");
        return execTx(ctx, new Hrm05Database.SqlWork<Map<String, Object>>() {
            @Override
            public Map<String, Object> apply(Connection conn) throws SQLException {
                verifyApproverOrDelegate(conn, ctx);
                // Block reversal if referenced in any sealed snapshot (US-020)
                try (PreparedStatement chk = conn.prepareStatement(
                        "SELECT 1 FROM hrm.fixation_snapshots WHERE tenant_id = ? AND fixation_id = ? LIMIT 1")) {
                    chk.setObject(1, ctx.getTenantId());
                    chk.setObject(2, fixationId);
                    try (ResultSet rs = chk.executeQuery()) {
                        if (rs.next()) {
                            throw new ProblemJson.ApiException(409, "HRM05_ALREADY_SEALED", "Conflict",
                                    "Cannot reverse a fixation already sealed in hrm.fixation_snapshots.");
                        }
                    }
                }
                try (PreparedStatement ps = conn.prepareStatement(
                        "UPDATE hrm.salary_fixations SET status = 'REVERSED', reversal_reason = ?, updated_at = now(), updated_by = ?, row_version = row_version + 1 " +
                        "WHERE tenant_id = ? AND id = ? AND status = 'APPROVED' RETURNING employee_id")) {
                    ps.setString(1, reason);
                    ps.setObject(2, ctx.getUserId());
                    ps.setObject(3, ctx.getTenantId());
                    ps.setObject(4, fixationId);
                    try (ResultSet rs = ps.executeQuery()) {
                        if (!rs.next()) throw new ProblemJson.ApiException(409, "HRM05_INVALID_STATE", "Conflict", "Only unsealed APPROVED fixations can be reversed.");
                        writeAudit(conn, ctx, "HRM05_FIXATION_REVERSED", "salary_fixations", fixationId.toString(),
                                mapOf("employeeRef", rs.getObject("employee_id").toString(), "reason", SecurityMasker.mask(reason)));
                        return loadFixation(conn, ctx, fixationId, false);
                    }
                }
            }
        });
    }

    public Map<String, Object> createDelegation(Hrm05SecurityContext ctx, Map<String, Object> body) {
        denyAdminForR04R08(ctx);
        if (!ctx.isPrincipal()) {
            throw new ProblemJson.ApiException(403, "HRM05_DELEGATION_R05_ONLY", "Forbidden",
                    "Only Principal (R05) may configure approval delegations (US-028).");
        }
        final UUID delegateUserId = UUID.fromString(reqStr(body, "delegateUserId"));
        final String delegateRole = reqStr(body, "delegateRole").toUpperCase();
        if ("HR_MANAGER".equals(delegateRole) || "HR_OFFICER".equals(delegateRole) || "R17".equals(delegateRole)
                || "R18".equals(delegateRole) || "COLLEGE_ADMIN".equals(delegateRole) || "R04".equals(delegateRole)
                || "HOD".equals(delegateRole) || "R08".equals(delegateRole)) {
            throw new ProblemJson.ApiException(422, "HRM05_INELIGIBLE_DELEGATE", "Unprocessable Entity",
                    "HR, College Admin (R04), and HOD (R08) roles are ineligible as Principal approval delegates.");
        }
        final LocalDate validFrom = LocalDate.parse(reqStr(body, "validFrom"));
        final LocalDate validTo = LocalDate.parse(reqStr(body, "validTo"));
        if (validTo.isBefore(validFrom)) {
            throw new ProblemJson.ApiException(422, "HRM05_INVALID_DATES", "Unprocessable Entity", "validFrom must be <= validTo.");
        }
        final String reason = reqStr(body, "reason");

        return execTx(ctx, new Hrm05Database.SqlWork<Map<String, Object>>() {
            @Override
            public Map<String, Object> apply(Connection conn) throws SQLException {
                try (PreparedStatement ps = conn.prepareStatement(
                        "INSERT INTO hrm.approval_delegations (tenant_id, delegator_user_id, delegator_role, delegate_user_id, delegate_role, campus_id, valid_from, valid_to, reason, created_by) " +
                        "VALUES (?, ?, 'PRINCIPAL', ?, ?, ?, ?, ?, ?, ?) RETURNING id")) {
                    ps.setObject(1, ctx.getTenantId());
                    ps.setObject(2, ctx.getUserId());
                    ps.setObject(3, delegateUserId);
                    ps.setString(4, delegateRole);
                    ps.setObject(5, ctx.getCollegeId());
                    ps.setDate(6, Date.valueOf(validFrom));
                    ps.setDate(7, Date.valueOf(validTo));
                    ps.setString(8, reason);
                    ps.setObject(9, ctx.getUserId());
                    try (ResultSet rs = ps.executeQuery()) {
                        rs.next();
                        UUID id = (UUID) rs.getObject("id");
                        writeAudit(conn, ctx, "HRM05_DELEGATION_CREATED", "approval_delegations", id.toString(),
                                mapOf("delegateUserId", delegateUserId.toString(), "delegateRole", delegateRole, "validFrom", validFrom.toString(), "validTo", validTo.toString()));
                        return mapOf("id", id.toString(), "delegateUserId", delegateUserId.toString(), "delegateRole", delegateRole, "validFrom", validFrom.toString(), "validTo", validTo.toString(), "isActive", Boolean.TRUE);
                    }
                }
            }
        });
    }

    public Map<String, Object> listFixations(Hrm05SecurityContext ctx, final String statusFilter) {
        requireFixationReader(ctx);
        return execTx(ctx, new Hrm05Database.SqlWork<Map<String, Object>>() {
            @Override
            public Map<String, Object> apply(Connection conn) throws SQLException {
                List<Map<String, Object>> items = new ArrayList<Map<String, Object>>();
                String sql = "SELECT id, employee_id, pay_grade_id, designation_ref, fixation_reason, effective_from, effective_to, gross_monthly, total_ctc_monthly, total_ctc_annual, exception_flag, salary_hold_flag, status, row_version " +
                             "FROM hrm.salary_fixations WHERE tenant_id = ?" +
                             (statusFilter != null && !statusFilter.isEmpty() ? " AND status = ?" : "") +
                             " ORDER BY created_at DESC LIMIT 200";
                try (PreparedStatement ps = conn.prepareStatement(sql)) {
                    ps.setObject(1, ctx.getTenantId());
                    if (statusFilter != null && !statusFilter.isEmpty()) ps.setString(2, statusFilter);
                    try (ResultSet rs = ps.executeQuery()) {
                        while (rs.next()) {
                            Map<String, Object> m = new LinkedHashMap<String, Object>();
                            m.put("id", rs.getObject("id").toString());
                            m.put("employeeId", rs.getObject("employee_id").toString());
                            m.put("payGradeId", rs.getObject("pay_grade_id").toString());
                            m.put("designationRef", rs.getString("designation_ref"));
                            m.put("fixationReason", rs.getString("fixation_reason"));
                            m.put("effectiveFrom", rs.getDate("effective_from").toString());
                            m.put("effectiveTo", rs.getDate("effective_to") != null ? rs.getDate("effective_to").toString() : null);
                            m.put("grossMonthly", rs.getBigDecimal("gross_monthly").toPlainString());
                            m.put("totalCtcMonthly", rs.getBigDecimal("total_ctc_monthly").toPlainString());
                            m.put("totalCtcAnnual", rs.getBigDecimal("total_ctc_annual").toPlainString());
                            m.put("exceptionFlag", Boolean.valueOf(rs.getBoolean("exception_flag")));
                            m.put("salaryHoldFlag", Boolean.valueOf(rs.getBoolean("salary_hold_flag")));
                            m.put("status", rs.getString("status"));
                            m.put("version", Integer.valueOf(rs.getInt("row_version")));
                            items.add(m);
                        }
                    }
                }
                writeAudit(conn, ctx, "HRM05_FIXATIONS_LIST_READ", "salary_fixations", "LIST", mapOf("count", Integer.valueOf(items.size())));
                return mapOf("items", items, "total", Integer.valueOf(items.size()));
            }
        });
    }

    public Map<String, Object> getEmployeeFixations(Hrm05SecurityContext ctx, final UUID employeeId, final LocalDate asOfDate) {
        requireFixationReader(ctx);
        return execTx(ctx, new Hrm05Database.SqlWork<Map<String, Object>>() {
            @Override
            public Map<String, Object> apply(Connection conn) throws SQLException {
                List<Map<String, Object>> timeline = new ArrayList<Map<String, Object>>();
                Map<String, Object> activeAsOf = null;
                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT id, effective_from, effective_to, status FROM hrm.salary_fixations " +
                        "WHERE tenant_id = ? AND employee_id = ? ORDER BY effective_from DESC, created_at DESC")) {
                    ps.setObject(1, ctx.getTenantId());
                    ps.setObject(2, employeeId);
                    try (ResultSet rs = ps.executeQuery()) {
                        while (rs.next()) {
                            UUID id = (UUID) rs.getObject("id");
                            Map<String, Object> fix = loadFixation(conn, ctx, id, false);
                            timeline.add(fix);
                            LocalDate ef = rs.getDate("effective_from").toLocalDate();
                            LocalDate et = rs.getDate("effective_to") != null ? rs.getDate("effective_to").toLocalDate() : null;
                            if (activeAsOf == null && "APPROVED".equals(rs.getString("status"))
                                    && !ef.isAfter(asOfDate) && (et == null || !et.isBefore(asOfDate))) {
                                activeAsOf = fix;
                            }
                        }
                    }
                }
                writeAudit(conn, ctx, "HRM05_SALARY_READ", "salary_fixations", employeeId.toString(),
                        mapOf("employeeRef", employeeId.toString(), "asOfDate", asOfDate.toString()));
                Map<String, Object> res = new LinkedHashMap<String, Object>();
                res.put("employeeId", employeeId.toString());
                res.put("asOfDate", asOfDate.toString());
                res.put("activeFixation", activeAsOf);
                res.put("timeline", timeline);
                return res;
            }
        });
    }

    // =========================================================================
    // 3. Statutory Profiles (F4 Encrypted/Masked, Zero PAN/Bank) & Tax Declarations (US-030..034)
    // =========================================================================

    public Map<String, Object> createStatutoryProfile(Hrm05SecurityContext ctx, final UUID employeeId, Map<String, Object> body) {
        requireHrWriter(ctx);
        checkNoSelfModification(ctx, employeeId, "STATUTORY_PROFILE_WRITE");
        if (body.containsKey("pan") || body.containsKey("panNumber") || body.containsKey("bankAccount") || body.containsKey("bankAccountNumber") || body.containsKey("ifsc")) {
            throw new ProblemJson.ApiException(422, "HRM05_OWNED_BY_HRM01", "Unprocessable Entity",
                    "PAN and bank account master data are owned exclusively by HRM-01 (HRM05-OD-12) and are rejected by HRM-05.");
        }
        final LocalDate effFrom = parseDateOr(JsonUtil.str(body, "effectiveFrom"), LocalDate.now());
        final String rawUan = JsonUtil.str(body, "uan");
        final String rawEsic = JsonUtil.str(body, "esic");
        final String uanEnc = SecurityMasker.encryptF4(rawUan);
        final String uanMask = SecurityMasker.maskIdentifier(rawUan);
        final String esicEnc = SecurityMasker.encryptF4(rawEsic);
        final String esicMask = SecurityMasker.maskIdentifier(rawEsic);

        return execTx(ctx, new Hrm05Database.SqlWork<Map<String, Object>>() {
            @Override
            public Map<String, Object> apply(Connection conn) throws SQLException {
                int nextVer = 1;
                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT COALESCE(MAX(version_no), 0) + 1 FROM hrm.statutory_profiles WHERE tenant_id = ? AND employee_id = ?")) {
                    ps.setObject(1, ctx.getTenantId());
                    ps.setObject(2, employeeId);
                    try (ResultSet rs = ps.executeQuery()) { if (rs.next()) nextVer = rs.getInt(1); }
                }
                try (PreparedStatement ps = conn.prepareStatement(
                        "INSERT INTO hrm.statutory_profiles " +
                        "(tenant_id, employee_id, version_no, effective_from, epf_applicable, esi_applicable, pt_applicable, pt_state_code, lwf_applicable, nps_applicable, uan_encrypted, uan_masked, esic_encrypted, esic_masked, created_by) " +
                        "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?) RETURNING id")) {
                    ps.setObject(1, ctx.getTenantId());
                    ps.setObject(2, employeeId);
                    ps.setInt(3, nextVer);
                    ps.setDate(4, Date.valueOf(effFrom));
                    ps.setBoolean(5, !Boolean.FALSE.equals(JsonUtil.bool(body, "epfApplicable")));
                    ps.setBoolean(6, Boolean.TRUE.equals(JsonUtil.bool(body, "esiApplicable")));
                    ps.setBoolean(7, !Boolean.FALSE.equals(JsonUtil.bool(body, "ptApplicable")));
                    ps.setString(8, JsonUtil.str(body, "ptStateCode"));
                    ps.setBoolean(9, Boolean.TRUE.equals(JsonUtil.bool(body, "lwfApplicable")));
                    ps.setBoolean(10, Boolean.TRUE.equals(JsonUtil.bool(body, "npsApplicable")));
                    ps.setString(11, uanEnc);
                    ps.setString(12, uanMask);
                    ps.setString(13, esicEnc);
                    ps.setString(14, esicMask);
                    ps.setObject(15, ctx.getUserId());
                    try (ResultSet rs = ps.executeQuery()) {
                        rs.next();
                        UUID id = (UUID) rs.getObject("id");
                        writeAudit(conn, ctx, "HRM05_STATUTORY_PROFILE_CREATED", "statutory_profiles", id.toString(),
                                mapOf("employeeRef", employeeId.toString(), "versionNo", Integer.valueOf(nextVer)));
                        Map<String, Object> res = new LinkedHashMap<String, Object>();
                        res.put("id", id.toString());
                        res.put("employeeId", employeeId.toString());
                        res.put("versionNo", Integer.valueOf(nextVer));
                        res.put("effectiveFrom", effFrom.toString());
                        res.put("uanMasked", uanMask);
                        res.put("esicMasked", esicMask);
                        return res;
                    }
                }
            }
        });
    }

    public Map<String, Object> unmaskStatutoryProfile(Hrm05SecurityContext ctx, final UUID employeeId, Map<String, Object> body) {
        denyAdminForR04R08(ctx);
        if (!ctx.isHrManager() && !ctx.isAuditor()) {
            throw new ProblemJson.ApiException(403, "HRM05_UNMASK_FORBIDDEN", "Forbidden", "Requires hrm05.f4.unmask (R17 / scoped R28).");
        }
        final String reason = reqStr(body, "reason");
        return execTx(ctx, new Hrm05Database.SqlWork<Map<String, Object>>() {
            @Override
            public Map<String, Object> apply(Connection conn) throws SQLException {
                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT id, uan_encrypted, esic_encrypted FROM hrm.statutory_profiles " +
                        "WHERE tenant_id = ? AND employee_id = ? ORDER BY version_no DESC LIMIT 1")) {
                    ps.setObject(1, ctx.getTenantId());
                    ps.setObject(2, employeeId);
                    try (ResultSet rs = ps.executeQuery()) {
                        if (!rs.next()) throw new ProblemJson.ApiException(404, "HRM05_NOT_FOUND", "Not Found", "Statutory profile not found.");
                        UUID id = (UUID) rs.getObject("id");
                        writeAudit(conn, ctx, "HRM05_F4_UNMASK", "statutory_profiles", id.toString(),
                                mapOf("employeeRef", employeeId.toString(), "reason", SecurityMasker.mask(reason)));
                        Map<String, Object> res = new LinkedHashMap<String, Object>();
                        res.put("employeeId", employeeId.toString());
                        res.put("uan", SecurityMasker.decryptF4(rs.getString("uan_encrypted")));
                        res.put("esic", SecurityMasker.decryptF4(rs.getString("esic_encrypted")));
                        res.put("audited", Boolean.TRUE);
                        return res;
                    }
                }
            }
        });
    }

    public Map<String, Object> createTaxWindow(Hrm05SecurityContext ctx, Map<String, Object> body) {
        requireHrManager(ctx);
        final String fy = reqStr(body, "financialYear");
        final Instant openAt = Instant.parse(reqStr(body, "submissionOpenAt"));
        final Instant closeAt = Instant.parse(reqStr(body, "submissionCloseAt"));
        return execTx(ctx, new Hrm05Database.SqlWork<Map<String, Object>>() {
            @Override
            public Map<String, Object> apply(Connection conn) throws SQLException {
                try (PreparedStatement ps = conn.prepareStatement(
                        "INSERT INTO hrm.tax_declaration_windows (tenant_id, financial_year, submission_open_at, submission_close_at, status, created_by) " +
                        "VALUES (?, ?, ?, ?, 'OPEN', ?) " +
                        "ON CONFLICT (tenant_id, financial_year) DO UPDATE SET submission_open_at = EXCLUDED.submission_open_at, submission_close_at = EXCLUDED.submission_close_at, status = 'OPEN', updated_at = now() RETURNING id")) {
                    ps.setObject(1, ctx.getTenantId());
                    ps.setString(2, fy);
                    ps.setTimestamp(3, Timestamp.from(openAt));
                    ps.setTimestamp(4, Timestamp.from(closeAt));
                    ps.setObject(5, ctx.getUserId());
                    try (ResultSet rs = ps.executeQuery()) {
                        rs.next();
                        UUID id = (UUID) rs.getObject("id");
                        writeAudit(conn, ctx, "HRM05_TAX_WINDOW_CONFIGURED", "tax_declaration_windows", id.toString(), mapOf("financialYear", fy));
                        return mapOf("id", id.toString(), "financialYear", fy, "status", "OPEN");
                    }
                }
            }
        });
    }

    public Map<String, Object> verifyTaxDeclaration(Hrm05SecurityContext ctx, final UUID declId, final boolean approve, Map<String, Object> body) {
        requireHrWriter(ctx);
        final BigDecimal verifiedAmt = JsonUtil.decimal(body, "verifiedAmount");
        final String remarks = JsonUtil.strOr(body, "remarks", "");
        return execTx(ctx, new Hrm05Database.SqlWork<Map<String, Object>>() {
            @Override
            public Map<String, Object> apply(Connection conn) throws SQLException {
                UUID empId;
                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT employee_id FROM hrm.tax_declarations WHERE tenant_id = ? AND id = ? FOR UPDATE")) {
                    ps.setObject(1, ctx.getTenantId());
                    ps.setObject(2, declId);
                    try (ResultSet rs = ps.executeQuery()) {
                        if (!rs.next()) throw new ProblemJson.ApiException(404, "HRM05_NOT_FOUND", "Not Found", "Tax declaration not found.");
                        empId = (UUID) rs.getObject("employee_id");
                    }
                }
                checkNoSelfModification(ctx, empId, "VERIFY_TAX_DECLARATION");
                String nextStatus = approve ? "VERIFIED" : "REJECTED";
                try (PreparedStatement ps = conn.prepareStatement(
                        "UPDATE hrm.tax_declarations SET status = ?, verified_total = COALESCE(?, declared_total), verified_by = ?, verified_at = now(), verification_remarks = ?, updated_at = now(), row_version = row_version + 1 " +
                        "WHERE tenant_id = ? AND id = ?")) {
                    ps.setString(1, nextStatus);
                    ps.setBigDecimal(2, verifiedAmt);
                    ps.setObject(3, ctx.getUserId());
                    ps.setString(4, remarks);
                    ps.setObject(5, ctx.getTenantId());
                    ps.setObject(6, declId);
                    ps.executeUpdate();
                }
                writeAudit(conn, ctx, "HRM05_TAX_DECLARATION_" + nextStatus, "tax_declarations", declId.toString(),
                        mapOf("employeeRef", empId.toString(), "status", nextStatus));
                if (approve) {
                    writeOutbox(conn, ctx, "TaxDeclarationVerified", "tax_declarations", declId,
                            mapOf("employeeRef", empId.toString(), "declarationId", declId.toString(), "status", "VERIFIED"));
                }
                return mapOf("id", declId.toString(), "status", nextStatus);
            }
        });
    }

    // =========================================================================
    // 4. Adjustments, Salary Hold, Batches, Sealing, FIN-06 Handoff & Analytics (US-038..046)
    // =========================================================================

    public Map<String, Object> createAdjustment(Hrm05SecurityContext ctx, Map<String, Object> body) {
        requireHrWriter(ctx);
        final UUID empId = UUID.fromString(reqStr(body, "employeeId"));
        checkNoSelfModification(ctx, empId, "PAY_ADJUSTMENT");
        final String payPeriod = reqStr(body, "payPeriod");
        final String adjType = reqStr(body, "adjustmentType").toUpperCase();
        final BigDecimal amount = reqDecimal(body, "amount");
        final String reason = reqStr(body, "reason");

        return execTx(ctx, new Hrm05Database.SqlWork<Map<String, Object>>() {
            @Override
            public Map<String, Object> apply(Connection conn) throws SQLException {
                try (PreparedStatement ps = conn.prepareStatement(
                        "INSERT INTO hrm.pay_adjustments (tenant_id, employee_id, campus_id, pay_period, adjustment_type, amount, reason, status, drafter_id, created_by) " +
                        "VALUES (?, ?, ?, ?, ?, ?, ?, 'DRAFT', ?, ?) RETURNING id")) {
                    ps.setObject(1, ctx.getTenantId());
                    ps.setObject(2, empId);
                    ps.setObject(3, ctx.getCollegeId());
                    ps.setString(4, payPeriod);
                    ps.setString(5, adjType);
                    ps.setBigDecimal(6, amount.setScale(2, RoundingMode.HALF_UP));
                    ps.setString(7, reason);
                    ps.setObject(8, ctx.getUserId());
                    ps.setObject(9, ctx.getUserId());
                    try (ResultSet rs = ps.executeQuery()) {
                        rs.next();
                        UUID id = (UUID) rs.getObject("id");
                        writeAudit(conn, ctx, "HRM05_ADJUSTMENT_CREATED", "pay_adjustments", id.toString(),
                                mapOf("employeeRef", empId.toString(), "payPeriod", payPeriod, "adjustmentType", adjType));
                        return mapOf("id", id.toString(), "status", "DRAFT", "adjustmentType", adjType, "payPeriod", payPeriod);
                    }
                }
            }
        });
    }

    public Map<String, Object> setSalaryHold(Hrm05SecurityContext ctx, Map<String, Object> body) {
        final UUID fixationId = UUID.fromString(reqStr(body, "fixationId"));
        final boolean hold = Boolean.TRUE.equals(JsonUtil.bool(body, "salaryHoldFlag"));
        final String reason = reqStr(body, "reason");
        return execTx(ctx, new Hrm05Database.SqlWork<Map<String, Object>>() {
            @Override
            public Map<String, Object> apply(Connection conn) throws SQLException {
                verifyApproverOrDelegate(conn, ctx);
                try (PreparedStatement ps = conn.prepareStatement(
                        "UPDATE hrm.salary_fixations SET salary_hold_flag = ?, salary_hold_reason = ?, updated_at = now(), updated_by = ?, row_version = row_version + 1 " +
                        "WHERE tenant_id = ? AND id = ? RETURNING employee_id")) {
                    ps.setBoolean(1, hold);
                    ps.setString(2, reason);
                    ps.setObject(3, ctx.getUserId());
                    ps.setObject(4, ctx.getTenantId());
                    ps.setObject(5, fixationId);
                    try (ResultSet rs = ps.executeQuery()) {
                        if (!rs.next()) throw new ProblemJson.ApiException(404, "HRM05_NOT_FOUND", "Not Found", "Fixation not found.");
                        checkNoSelfModification(ctx, (UUID) rs.getObject("employee_id"), "SALARY_HOLD");
                        writeAudit(conn, ctx, "HRM05_SALARY_HOLD_UPDATED", "salary_fixations", fixationId.toString(),
                                mapOf("salaryHoldFlag", Boolean.valueOf(hold)));
                        return mapOf("fixationId", fixationId.toString(), "salaryHoldFlag", Boolean.valueOf(hold));
                    }
                }
            }
        });
    }

    public Map<String, Object> createBatch(Hrm05SecurityContext ctx, Map<String, Object> body) {
        requireHrWriter(ctx);
        final UUID campusId = UUID.fromString(reqStr(body, "campusId"));
        final String payPeriod = reqStr(body, "payPeriod");
        final String batchType = JsonUtil.strOr(body, "batchType", "REGULAR").toUpperCase();
        return execTx(ctx, new Hrm05Database.SqlWork<Map<String, Object>>() {
            @Override
            public Map<String, Object> apply(Connection conn) throws SQLException {
                int nextSeq = 1;
                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT COALESCE(MAX(sequence_no), 0) + 1 FROM hrm.payroll_fixation_batches " +
                        "WHERE tenant_id = ? AND campus_id = ? AND pay_period = ? AND batch_type = ?")) {
                    ps.setObject(1, ctx.getTenantId());
                    ps.setObject(2, campusId);
                    ps.setString(3, payPeriod);
                    ps.setString(4, batchType);
                    try (ResultSet rs = ps.executeQuery()) { if (rs.next()) nextSeq = rs.getInt(1); }
                }
                try (PreparedStatement ps = conn.prepareStatement(
                        "INSERT INTO hrm.payroll_fixation_batches (tenant_id, campus_id, pay_period, batch_type, sequence_no, status, created_by) " +
                        "VALUES (?, ?, ?, ?, ?, 'DRAFT', ?) RETURNING id")) {
                    ps.setObject(1, ctx.getTenantId());
                    ps.setObject(2, campusId);
                    ps.setString(3, payPeriod);
                    ps.setString(4, batchType);
                    ps.setInt(5, nextSeq);
                    ps.setObject(6, ctx.getUserId());
                    try (ResultSet rs = ps.executeQuery()) {
                        rs.next();
                        UUID id = (UUID) rs.getObject("id");
                        writeAudit(conn, ctx, "HRM05_BATCH_CREATED", "payroll_fixation_batches", id.toString(),
                                mapOf("campusId", campusId.toString(), "payPeriod", payPeriod, "batchType", batchType, "sequenceNo", Integer.valueOf(nextSeq)));
                        return mapOf("id", id.toString(), "campusId", campusId.toString(), "payPeriod", payPeriod, "batchType", batchType, "sequenceNo", Integer.valueOf(nextSeq), "status", "DRAFT");
                    }
                }
            }
        });
    }

    public Map<String, Object> listBatches(Hrm05SecurityContext ctx) {
        requireFixationReader(ctx);
        return execTx(ctx, new Hrm05Database.SqlWork<Map<String, Object>>() {
            @Override
            public Map<String, Object> apply(Connection conn) throws SQLException {
                List<Map<String, Object>> items = new ArrayList<Map<String, Object>>();
                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT id, campus_id, pay_period, batch_type, sequence_no, status, employee_count, canonical_sha256, sealed_at " +
                        "FROM hrm.payroll_fixation_batches WHERE tenant_id = ? ORDER BY pay_period DESC, sequence_no DESC LIMIT 100")) {
                    ps.setObject(1, ctx.getTenantId());
                    try (ResultSet rs = ps.executeQuery()) {
                        while (rs.next()) {
                            Map<String, Object> m = new LinkedHashMap<String, Object>();
                            m.put("id", rs.getObject("id").toString());
                            m.put("campusId", rs.getObject("campus_id").toString());
                            m.put("payPeriod", rs.getString("pay_period"));
                            m.put("batchType", rs.getString("batch_type"));
                            m.put("sequenceNo", Integer.valueOf(rs.getInt("sequence_no")));
                            m.put("status", rs.getString("status"));
                            m.put("employeeCount", Integer.valueOf(rs.getInt("employee_count")));
                            m.put("canonicalSha256", rs.getString("canonical_sha256"));
                            m.put("sealedAt", rs.getTimestamp("sealed_at") != null ? rs.getTimestamp("sealed_at").toInstant().toString() : null);
                            items.add(m);
                        }
                    }
                }
                return mapOf("items", items, "total", Integer.valueOf(items.size()));
            }
        });
    }

    /**
     * Consolidates & seals a batch into append-only hrm.fixation_snapshots with RFC 8785 JCS SHA-256 (US-041, US-042).
     */
    public Map<String, Object> sealBatch(Hrm05SecurityContext ctx, final UUID batchId, final String idempotencyKey) {
        requireHrManager(ctx);
        return execTx(ctx, new Hrm05Database.SqlWork<Map<String, Object>>() {
            @Override
            public Map<String, Object> apply(Connection conn) throws SQLException {
                UUID campusId;
                String payPeriod, batchType, status;
                int seqNo;
                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT campus_id, pay_period, batch_type, sequence_no, status, canonical_sha256, employee_count, idempotency_key " +
                        "FROM hrm.payroll_fixation_batches WHERE tenant_id = ? AND id = ? FOR UPDATE")) {
                    ps.setObject(1, ctx.getTenantId());
                    ps.setObject(2, batchId);
                    try (ResultSet rs = ps.executeQuery()) {
                        if (!rs.next()) throw new ProblemJson.ApiException(404, "HRM05_NOT_FOUND", "Not Found", "Batch not found.");
                        campusId = (UUID) rs.getObject("campus_id");
                        payPeriod = rs.getString("pay_period");
                        batchType = rs.getString("batch_type");
                        seqNo = rs.getInt("sequence_no");
                        status = rs.getString("status");
                        if ("SEALED".equals(status) && idempotencyKey != null && idempotencyKey.equals(rs.getString("idempotency_key"))) {
                            return mapOf("batchId", batchId.toString(), "status", "SEALED", "employeeCount", Integer.valueOf(rs.getInt("employee_count")), "canonicalSha256", rs.getString("canonical_sha256"));
                        }
                    }
                }
                if ("SEALED".equals(status)) {
                    throw new ProblemJson.ApiException(409, "HRM05_BATCH_ALREADY_SEALED", "Conflict", "Batch is already SEALED.");
                }
                // Seal precondition: block if any PENDING unapproved fixation exists in campus scope (US-041)
                try (PreparedStatement chk = conn.prepareStatement(
                        "SELECT COUNT(*) FROM hrm.salary_fixations " +
                        "WHERE tenant_id = ? AND campus_id = ? AND status IN ('PENDING_HR_REVIEW','PENDING_APPROVAL') AND salary_hold_flag = false")) {
                    chk.setObject(1, ctx.getTenantId());
                    chk.setObject(2, campusId);
                    try (ResultSet rs = chk.executeQuery()) {
                        if (rs.next() && rs.getInt(1) > 0) {
                            throw new ProblemJson.ApiException(422, "HRM05_PENDING_FIXATIONS_BLOCK_SEAL", "Unprocessable Entity",
                                    "Cannot seal batch while pending unapproved fixations exist in campus scope (unless on approved SALARY_HOLD).");
                        }
                    }
                }
                // Snapshot active statutory slabs
                List<Map<String, Object>> activeSlabs = new ArrayList<Map<String, Object>>();
                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT slab_type, state_code, slab_version, rules_json FROM hrm.statutory_slabs WHERE tenant_id = ? AND status = 'ACTIVE'")) {
                    ps.setObject(1, ctx.getTenantId());
                    try (ResultSet rs = ps.executeQuery()) {
                        while (rs.next()) {
                            Map<String, Object> sm = new LinkedHashMap<String, Object>();
                            sm.put("slabType", rs.getString("slab_type"));
                            sm.put("stateCode", rs.getString("state_code"));
                            sm.put("slabVersion", rs.getString("slab_version"));
                            sm.put("rules", JsonUtil.parseAny(rs.getString("rules_json")));
                            activeSlabs.add(sm);
                        }
                    }
                }
                String slabsJson = JsonUtil.toCanonicalJson(activeSlabs);

                // Collect active APPROVED fixations for campus as of payPeriod end
                LocalDate periodDate = LocalDate.parse(payPeriod + "-01").withDayOfMonth(1);
                List<Map<String, Object>> snapshotLines = new ArrayList<Map<String, Object>>();
                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT id, employee_id, designation_ref, fixation_reason, effective_from, gross_monthly, total_ctc_monthly, total_ctc_annual, salary_hold_flag, prior_fixation_id " +
                        "FROM hrm.salary_fixations WHERE tenant_id = ? AND campus_id = ? AND status = 'APPROVED' " +
                        "AND effective_from <= ? AND (effective_to IS NULL OR effective_to >= ?) ORDER BY employee_id")) {
                    ps.setObject(1, ctx.getTenantId());
                    ps.setObject(2, campusId);
                    ps.setDate(3, Date.valueOf(periodDate.withDayOfMonth(periodDate.lengthOfMonth())));
                    ps.setDate(4, Date.valueOf(periodDate));
                    try (ResultSet rs = ps.executeQuery()) {
                        while (rs.next()) {
                            UUID fixId = (UUID) rs.getObject("id");
                            UUID empId = (UUID) rs.getObject("employee_id");
                            boolean hold = rs.getBoolean("salary_hold_flag");
                            LocalDate effFrom = rs.getDate("effective_from").toLocalDate();

                            Map<String, Object> struct = new LinkedHashMap<String, Object>();
                            struct.put("fixationId", fixId.toString());
                            struct.put("designationRef", rs.getString("designation_ref"));
                            struct.put("grossMonthly", rs.getBigDecimal("gross_monthly").toPlainString());
                            struct.put("totalCtcMonthly", rs.getBigDecimal("total_ctc_monthly").toPlainString());
                            struct.put("totalCtcAnnual", rs.getBigDecimal("total_ctc_annual").toPlainString());

                            Map<String, Object> arrearMeta = null;
                            if (effFrom.isBefore(periodDate) && rs.getObject("prior_fixation_id") != null) {
                                arrearMeta = mapOf("effectiveFrom", effFrom.toString(),
                                        "priorFixationId", rs.getObject("prior_fixation_id").toString(),
                                        "revisedFixationId", fixId.toString(),
                                        "arrearEligible", Boolean.TRUE);
                            }

                            Map<String, Object> lineObj = new LinkedHashMap<String, Object>();
                            lineObj.put("employeeId", empId.toString());
                            lineObj.put("fixationId", fixId.toString());
                            lineObj.put("payPeriod", payPeriod);
                            lineObj.put("salaryHoldFlag", Boolean.valueOf(hold));
                            lineObj.put("structure", struct);
                            String lineSha = PayCalculationEngine.canonicalSha256(lineObj);
                            lineObj.put("lineSha256", lineSha);
                            snapshotLines.add(lineObj);

                            try (PreparedStatement ins = conn.prepareStatement(
                                    "INSERT INTO hrm.fixation_snapshots " +
                                    "(tenant_id, batch_id, employee_id, fixation_id, pay_period, batch_type, sequence_no, salary_hold_flag, " +
                                    "effective_structure_json, statutory_slab_version_json, arrear_metadata_json, line_sha256, sealed_by, created_by) " +
                                    "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?::jsonb, ?::jsonb, ?::jsonb, ?, ?, ?)")) {
                                ins.setObject(1, ctx.getTenantId());
                                ins.setObject(2, batchId);
                                ins.setObject(3, empId);
                                ins.setObject(4, fixId);
                                ins.setString(5, payPeriod);
                                ins.setString(6, batchType);
                                ins.setInt(7, seqNo);
                                ins.setBoolean(8, hold);
                                ins.setString(9, JsonUtil.toCanonicalJson(struct));
                                ins.setString(10, slabsJson);
                                ins.setString(11, arrearMeta != null ? JsonUtil.toCanonicalJson(arrearMeta) : null);
                                ins.setString(12, lineSha);
                                ins.setObject(13, ctx.getUserId());
                                ins.setObject(14, ctx.getUserId());
                                ins.executeUpdate();
                            }
                        }
                    }
                }
                String batchSha = PayCalculationEngine.canonicalSha256(snapshotLines);
                try (PreparedStatement upd = conn.prepareStatement(
                        "UPDATE hrm.payroll_fixation_batches SET status = 'SEALED', employee_count = ?, canonical_sha256 = ?, " +
                        "sealed_by = ?, sealed_at = now(), idempotency_key = COALESCE(?, idempotency_key), updated_at = now(), row_version = row_version + 1 " +
                        "WHERE tenant_id = ? AND id = ?")) {
                    upd.setInt(1, snapshotLines.size());
                    upd.setString(2, batchSha);
                    upd.setObject(3, ctx.getUserId());
                    upd.setString(4, idempotencyKey);
                    upd.setObject(5, ctx.getTenantId());
                    upd.setObject(6, batchId);
                    upd.executeUpdate();
                }
                Map<String, Object> evt = mapOf("batchId", batchId.toString(), "campusId", campusId.toString(),
                        "payPeriod", payPeriod, "batchType", batchType, "employeeCount", Integer.valueOf(snapshotLines.size()), "canonicalSha256", batchSha);
                writeAudit(conn, ctx, "HRM05_BATCH_SEALED", "payroll_fixation_batches", batchId.toString(), evt);
                writeOutbox(conn, ctx, "PayrollFixationBatchSealed", "payroll_fixation_batches", batchId, evt);
                upstream.emitNotification(ctx, "HRM05_BATCH_SEALED", batchId.toString(), "SEALED");
                return mapOf("batchId", batchId.toString(), "status", "SEALED", "employeeCount", Integer.valueOf(snapshotLines.size()), "canonicalSha256", batchSha);
            }
        });
    }

    public Map<String, Object> reopenBatch(Hrm05SecurityContext ctx, final UUID batchId, Map<String, Object> body) {
        requireHrManager(ctx);
        final String reason = reqStr(body, "reason");
        return execTx(ctx, new Hrm05Database.SqlWork<Map<String, Object>>() {
            @Override
            public Map<String, Object> apply(Connection conn) throws SQLException {
                try (PreparedStatement chk = conn.prepareStatement(
                        "SELECT 1 FROM hrm.batch_acknowledgements WHERE tenant_id = ? AND batch_id = ? AND ack_status = 'ACCEPTED' LIMIT 1")) {
                    chk.setObject(1, ctx.getTenantId());
                    chk.setObject(2, batchId);
                    try (ResultSet rs = chk.executeQuery()) {
                        if (rs.next()) {
                            throw new ProblemJson.ApiException(409, "HRM05_FIN06_ALREADY_ACCEPTED", "Conflict",
                                    "Cannot reopen a batch after FIN-06 has posted ACCEPTED; issue a SUPPLEMENTARY batch instead (HRM05-OD-14).");
                        }
                    }
                }
                try (PreparedStatement ps = conn.prepareStatement(
                        "UPDATE hrm.payroll_fixation_batches SET status = 'REOPENED', reopened_by = ?, reopened_at = now(), reopen_reason = ?, updated_at = now(), row_version = row_version + 1 " +
                        "WHERE tenant_id = ? AND id = ? AND status = 'SEALED' RETURNING id")) {
                    ps.setObject(1, ctx.getUserId());
                    ps.setString(2, reason);
                    ps.setObject(3, ctx.getTenantId());
                    ps.setObject(4, batchId);
                    try (ResultSet rs = ps.executeQuery()) {
                        if (!rs.next()) throw new ProblemJson.ApiException(409, "HRM05_INVALID_STATE", "Conflict", "Only SEALED batches can be reopened.");
                        writeAudit(conn, ctx, "HRM05_BATCH_REOPENED", "payroll_fixation_batches", batchId.toString(), mapOf("reason", SecurityMasker.mask(reason)));
                        return mapOf("batchId", batchId.toString(), "status", "REOPENED");
                    }
                }
            }
        });
    }

    public Map<String, Object> getFin06PaginatedBatch(Hrm05SecurityContext ctx, final String payPeriod,
                                                      final UUID campusId, final String batchType, final int page, final int size) {
        requireFin06Consumer(ctx, false);
        final int safeSize = Math.min(Math.max(size, 1), 200);
        final int offset = Math.max(page, 0) * safeSize;
        return execTx(ctx, new Hrm05Database.SqlWork<Map<String, Object>>() {
            @Override
            public Map<String, Object> apply(Connection conn) throws SQLException {
                List<Map<String, Object>> snapshots = new ArrayList<Map<String, Object>>();
                String sql = "SELECT fs.id, fs.batch_id, fs.employee_id, fs.fixation_id, fs.salary_hold_flag, " +
                             "fs.effective_structure_json, fs.statutory_slab_version_json, fs.arrear_metadata_json, fs.line_sha256, b.canonical_sha256 " +
                             "FROM hrm.fixation_snapshots fs JOIN hrm.payroll_fixation_batches b ON b.id = fs.batch_id " +
                             "WHERE fs.tenant_id = ? AND fs.pay_period = ? AND b.status = 'SEALED' " +
                             (campusId != null ? "AND b.campus_id = ? " : "") +
                             (batchType != null && !batchType.isEmpty() ? "AND fs.batch_type = ? " : "") +
                             "ORDER BY fs.employee_id LIMIT ? OFFSET ?";
                try (PreparedStatement ps = conn.prepareStatement(sql)) {
                    int i = 1;
                    ps.setObject(i++, ctx.getTenantId());
                    ps.setString(i++, payPeriod);
                    if (campusId != null) ps.setObject(i++, campusId);
                    if (batchType != null && !batchType.isEmpty()) ps.setString(i++, batchType.toUpperCase());
                    ps.setInt(i++, safeSize);
                    ps.setInt(i++, offset);
                    try (ResultSet rs = ps.executeQuery()) {
                        while (rs.next()) {
                            Map<String, Object> row = new LinkedHashMap<String, Object>();
                            row.put("snapshotId", rs.getObject("id").toString());
                            row.put("batchId", rs.getObject("batch_id").toString());
                            row.put("employeeId", rs.getObject("employee_id").toString());
                            row.put("fixationId", rs.getObject("fixation_id").toString());
                            row.put("salaryHoldFlag", Boolean.valueOf(rs.getBoolean("salary_hold_flag")));
                            row.put("effectiveStructure", JsonUtil.parseAny(rs.getString("effective_structure_json")));
                            row.put("statutorySlabs", JsonUtil.parseAny(rs.getString("statutory_slab_version_json")));
                            row.put("arrearMetadata", JsonUtil.parseAny(rs.getString("arrear_metadata_json")));
                            row.put("lineSha256", rs.getString("line_sha256"));
                            row.put("batchCanonicalSha256", rs.getString("canonical_sha256"));
                            snapshots.add(row);
                        }
                    }
                }
                return mapOf("payPeriod", payPeriod, "page", Integer.valueOf(page), "size", Integer.valueOf(safeSize),
                        "count", Integer.valueOf(snapshots.size()), "snapshots", snapshots);
            }
        });
    }

    public Map<String, Object> postFin06Ack(Hrm05SecurityContext ctx, final UUID batchId, final String idempotencyKey, Map<String, Object> body) {
        requireFin06Consumer(ctx, true);
        final String ackStatus = reqStr(body, "ackStatus").toUpperCase();
        final String runRef = reqStr(body, "fin06RunRef");
        final String idem = (idempotencyKey != null && !idempotencyKey.isEmpty()) ? idempotencyKey : runRef;
        final String discJson = body.get("discrepancyDetails") != null ? JsonUtil.toJson(body.get("discrepancyDetails")) : null;

        return execTx(ctx, new Hrm05Database.SqlWork<Map<String, Object>>() {
            @Override
            public Map<String, Object> apply(Connection conn) throws SQLException {
                try (PreparedStatement ps = conn.prepareStatement(
                        "INSERT INTO hrm.batch_acknowledgements (tenant_id, batch_id, ack_status, fin06_run_ref, discrepancy_details_json, acknowledged_by_actor, idempotency_key, created_by) " +
                        "VALUES (?, ?, ?, ?, ?::jsonb, ?, ?, ?) " +
                        "ON CONFLICT (tenant_id, batch_id, idempotency_key) DO NOTHING RETURNING id")) {
                    ps.setObject(1, ctx.getTenantId());
                    ps.setObject(2, batchId);
                    ps.setString(3, ackStatus);
                    ps.setString(4, runRef);
                    ps.setString(5, discJson);
                    ps.setString(6, ctx.getUserId().toString());
                    ps.setString(7, idem);
                    ps.setObject(8, ctx.getUserId());
                    try (ResultSet rs = ps.executeQuery()) {
                        boolean inserted = rs.next();
                        writeAudit(conn, ctx, "HRM05_FIN06_ACK_" + ackStatus, "batch_acknowledgements", batchId.toString(),
                                mapOf("fin06RunRef", runRef, "idempotentReplay", Boolean.valueOf(!inserted)));
                        return mapOf("batchId", batchId.toString(), "ackStatus", ackStatus, "fin06RunRef", runRef, "idempotentReplay", Boolean.valueOf(!inserted));
                    }
                }
            }
        });
    }

    /**
     * k-Anonymized (k >= 3) compensation summary for HRM-08 Analytics (US-045).
     */
    public Map<String, Object> getAnalyticsSummary(Hrm05SecurityContext ctx) {
        denyAdminForR04R08(ctx);
        if (!ctx.isServiceClient() && !ctx.isHrManager()) {
            throw new ProblemJson.ApiException(403, "HRM05_ANALYTICS_FORBIDDEN", "Forbidden", "Requires hrm05.analytics.read.");
        }
        return execTx(ctx, new Hrm05Database.SqlWork<Map<String, Object>>() {
            @Override
            public Map<String, Object> apply(Connection conn) throws SQLException {
                List<Map<String, Object>> groups = new ArrayList<Map<String, Object>>();
                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT pg.grade_code, COUNT(*) AS headcount, MIN(sf.total_ctc_annual) AS min_ctc, " +
                        "ROUND(AVG(sf.total_ctc_annual), 2) AS avg_ctc, MAX(sf.total_ctc_annual) AS max_ctc, SUM(sf.total_ctc_annual) AS total_ctc " +
                        "FROM hrm.salary_fixations sf JOIN hrm.pay_grades pg ON pg.id = sf.pay_grade_id " +
                        "WHERE sf.tenant_id = ? AND sf.status = 'APPROVED' AND sf.effective_to IS NULL " +
                        "GROUP BY pg.grade_code HAVING COUNT(*) >= 3 ORDER BY pg.grade_code")) {
                    ps.setObject(1, ctx.getTenantId());
                    try (ResultSet rs = ps.executeQuery()) {
                        while (rs.next()) {
                            Map<String, Object> g = new LinkedHashMap<String, Object>();
                            g.put("gradeCode", rs.getString("grade_code"));
                            g.put("headcount", Integer.valueOf(rs.getInt("headcount")));
                            g.put("minCtc", rs.getBigDecimal("min_ctc").toPlainString());
                            g.put("avgCtc", rs.getBigDecimal("avg_ctc").toPlainString());
                            g.put("maxCtc", rs.getBigDecimal("max_ctc").toPlainString());
                            g.put("totalCtc", rs.getBigDecimal("total_ctc").toPlainString());
                            groups.add(g);
                        }
                    }
                }
                return mapOf("kAnonymityThreshold", Integer.valueOf(3), "groups", groups);
            }
        });
    }

    // =========================================================================
    // 5. Employee Self-Service (/my/* — Incl. R04/R08 Own Record ONLY per HRM05-OD-09) & R28 Audit
    // =========================================================================

    public Map<String, Object> getMyFixations(Hrm05SecurityContext ctx) {
        final UUID selfEmpId = ctx.getEmployeeId();
        return execTx(ctx, new Hrm05Database.SqlWork<Map<String, Object>>() {
            @Override
            public Map<String, Object> apply(Connection conn) throws SQLException {
                List<Map<String, Object>> approved = new ArrayList<Map<String, Object>>();
                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT id FROM hrm.salary_fixations WHERE tenant_id = ? AND employee_id = ? AND status = 'APPROVED' ORDER BY effective_from DESC")) {
                    ps.setObject(1, ctx.getTenantId());
                    ps.setObject(2, selfEmpId);
                    try (ResultSet rs = ps.executeQuery()) {
                        while (rs.next()) {
                            approved.add(loadFixation(conn, ctx, (UUID) rs.getObject("id"), false));
                        }
                    }
                }
                Map<String, Object> statProfile = null;
                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT version_no, effective_from, epf_applicable, esi_applicable, pt_applicable, pt_state_code, nps_applicable, uan_masked, esic_masked " +
                        "FROM hrm.statutory_profiles WHERE tenant_id = ? AND employee_id = ? ORDER BY version_no DESC LIMIT 1")) {
                    ps.setObject(1, ctx.getTenantId());
                    ps.setObject(2, selfEmpId);
                    try (ResultSet rs = ps.executeQuery()) {
                        if (rs.next()) {
                            statProfile = new LinkedHashMap<String, Object>();
                            statProfile.put("versionNo", Integer.valueOf(rs.getInt("version_no")));
                            statProfile.put("effectiveFrom", rs.getDate("effective_from").toString());
                            statProfile.put("epfApplicable", Boolean.valueOf(rs.getBoolean("epf_applicable")));
                            statProfile.put("esiApplicable", Boolean.valueOf(rs.getBoolean("esi_applicable")));
                            statProfile.put("ptApplicable", Boolean.valueOf(rs.getBoolean("pt_applicable")));
                            statProfile.put("ptStateCode", rs.getString("pt_state_code"));
                            statProfile.put("npsApplicable", Boolean.valueOf(rs.getBoolean("nps_applicable")));
                            statProfile.put("uanMasked", rs.getString("uan_masked"));
                            statProfile.put("esicMasked", rs.getString("esic_masked"));
                        }
                    }
                }
                return mapOf("employeeId", selfEmpId.toString(),
                        "currentFixation", approved.isEmpty() ? null : approved.get(0),
                        "history", approved,
                        "statutoryProfile", statProfile);
            }
        });
    }

    public Map<String, Object> submitMyTaxDeclaration(Hrm05SecurityContext ctx, Map<String, Object> body) {
        final UUID selfEmpId = ctx.getEmployeeId();
        final String targetOverride = JsonUtil.str(body, "employeeId");
        if (targetOverride != null && !targetOverride.isEmpty() && !selfEmpId.toString().equals(targetOverride)) {
            throw new ProblemJson.ApiException(403, "HRM05_SELF_ONLY", "Forbidden", "Cannot submit tax declaration for another employee.");
        }
        final String fy = reqStr(body, "financialYear");
        final String regime = JsonUtil.strOr(body, "taxRegime", "NEW").toUpperCase();
        final BigDecimal declaredTotal = reqDecimal(body, "declaredTotal");
        final String exemptionsJson = JsonUtil.toJson(body.get("declaredExemptions") != null ? body.get("declaredExemptions") : new LinkedHashMap<String, Object>());
        final String proofsJson = JsonUtil.toJson(body.get("proofDocumentRefs") != null ? body.get("proofDocumentRefs") : new ArrayList<String>());

        return execTx(ctx, new Hrm05Database.SqlWork<Map<String, Object>>() {
            @Override
            public Map<String, Object> apply(Connection conn) throws SQLException {
                // Verify active open window (US-032)
                try (PreparedStatement w = conn.prepareStatement(
                        "SELECT 1 FROM hrm.tax_declaration_windows " +
                        "WHERE tenant_id = ? AND financial_year = ? AND status = 'OPEN' " +
                        "AND now() BETWEEN submission_open_at AND submission_close_at LIMIT 1")) {
                    w.setObject(1, ctx.getTenantId());
                    w.setString(2, fy);
                    try (ResultSet rs = w.executeQuery()) {
                        if (!rs.next()) {
                            throw new ProblemJson.ApiException(422, "WINDOW_CLOSED", "Unprocessable Entity",
                                    "Tax declaration window for " + fy + " is not currently open.");
                        }
                    }
                }
                int nextVer = 1;
                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT COALESCE(MAX(version_no), 0) + 1 FROM hrm.tax_declarations WHERE tenant_id = ? AND employee_id = ? AND financial_year = ?")) {
                    ps.setObject(1, ctx.getTenantId());
                    ps.setObject(2, selfEmpId);
                    ps.setString(3, fy);
                    try (ResultSet rs = ps.executeQuery()) { if (rs.next()) nextVer = rs.getInt(1); }
                }
                try (PreparedStatement ps = conn.prepareStatement(
                        "INSERT INTO hrm.tax_declarations (tenant_id, employee_id, financial_year, version_no, tax_regime, declared_exemptions_json, declared_total, proof_document_refs, status, created_by) " +
                        "VALUES (?, ?, ?, ?, ?, ?::jsonb, ?, ?::jsonb, 'PENDING', ?) RETURNING id")) {
                    ps.setObject(1, ctx.getTenantId());
                    ps.setObject(2, selfEmpId);
                    ps.setString(3, fy);
                    ps.setInt(4, nextVer);
                    ps.setString(5, regime);
                    ps.setString(6, exemptionsJson);
                    ps.setBigDecimal(7, declaredTotal.setScale(2, RoundingMode.HALF_UP));
                    ps.setString(8, proofsJson);
                    ps.setObject(9, ctx.getUserId());
                    try (ResultSet rs = ps.executeQuery()) {
                        rs.next();
                        UUID id = (UUID) rs.getObject("id");
                        writeAudit(conn, ctx, "HRM05_TAX_DECLARATION_SUBMITTED", "tax_declarations", id.toString(),
                                mapOf("financialYear", fy, "versionNo", Integer.valueOf(nextVer), "taxRegime", regime));
                        return mapOf("id", id.toString(), "financialYear", fy, "versionNo", Integer.valueOf(nextVer), "taxRegime", regime, "status", "PENDING");
                    }
                }
            }
        });
    }

    /**
     * R28 Auditor & R17 read-only audit trail — amounts masked by default per HRM05-OD-10 (US-054).
     */
    public Map<String, Object> getAuditTrail(Hrm05SecurityContext ctx) {
        denyAdminForR04R08(ctx);
        if (!ctx.isAuditor() && !ctx.isHrManager()) {
            throw new ProblemJson.ApiException(403, "HRM05_AUDIT_FORBIDDEN", "Forbidden", "Requires hrm05.audit.read (R28 / R17).");
        }
        return execTx(ctx, new Hrm05Database.SqlWork<Map<String, Object>>() {
            @Override
            public Map<String, Object> apply(Connection conn) throws SQLException {
                List<Map<String, Object>> events = new ArrayList<Map<String, Object>>();
                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT id, action, resource_type, resource_id, principal_id, created_at, detail " +
                        "FROM audit.events WHERE tenant_id = ? AND action LIKE 'HRM05_%' ORDER BY created_at DESC LIMIT 100")) {
                    ps.setObject(1, ctx.getTenantId());
                    try (ResultSet rs = ps.executeQuery()) {
                        while (rs.next()) {
                            Map<String, Object> row = new LinkedHashMap<String, Object>();
                            row.put("id", rs.getObject("id").toString());
                            row.put("action", rs.getString("action"));
                            row.put("entityType", rs.getString("resource_type"));
                            row.put("entityId", rs.getObject("resource_id") != null ? rs.getObject("resource_id").toString() : null);
                            row.put("actorUserId", rs.getObject("principal_id") != null ? rs.getObject("principal_id").toString() : null);
                            row.put("createdAt", rs.getTimestamp("created_at").toInstant().toString());
                            row.put("amountsMasked", Boolean.TRUE);
                            row.put("metadata", JsonUtil.parseAny(SecurityMasker.mask(rs.getString("detail"))));
                            events.add(row);
                        }
                    }
                } catch (SQLException ex) {
                    logger.warn("Audit read query warning [corr={}]: {}", ctx.getCorrelationId(), SecurityMasker.mask(ex.getMessage()));
                }
                return mapOf("amountsMaskedByDefault", Boolean.TRUE, "items", events, "total", Integer.valueOf(events.size()));
            }
        });
    }

    // =========================================================================
    // Helpers (Effective-Date Closure, Audit, Outbox, Parsing)
    // =========================================================================

    private void closePriorOpenEndedFixation(Connection conn, Hrm05SecurityContext ctx, UUID empId, UUID newFixId, LocalDate newEffFrom) throws SQLException {
        // Check for overlapping closed or future ranges
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT id, effective_from, effective_to FROM hrm.salary_fixations " +
                "WHERE tenant_id = ? AND employee_id = ? AND id <> ? AND status = 'APPROVED' FOR UPDATE")) {
            ps.setObject(1, ctx.getTenantId());
            ps.setObject(2, empId);
            ps.setObject(3, newFixId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    UUID priorId = (UUID) rs.getObject("id");
                    LocalDate pFrom = rs.getDate("effective_from").toLocalDate();
                    Date pToRaw = rs.getDate("effective_to");
                    if (pToRaw == null && pFrom.isBefore(newEffFrom)) {
                        try (PreparedStatement upd = conn.prepareStatement(
                                "UPDATE hrm.salary_fixations SET effective_to = ?, updated_at = now(), row_version = row_version + 1 WHERE tenant_id = ? AND id = ?")) {
                            upd.setDate(1, Date.valueOf(newEffFrom.minusDays(1)));
                            upd.setObject(2, ctx.getTenantId());
                            upd.setObject(3, priorId);
                            upd.executeUpdate();
                        }
                    } else if (pFrom.equals(newEffFrom)) {
                        throw new ProblemJson.ApiException(409, "HRM05_EFFECTIVE_DATE_OVERLAP", "Conflict",
                                "An APPROVED fixation already exists with identical effective_from=" + newEffFrom);
                    }
                }
            }
        }
    }

    private void insertFixationItems(Connection conn, Hrm05SecurityContext ctx, UUID fixationId, List<PayCalculationEngine.CalculatedLine> lines) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO hrm.salary_fixation_items " +
                "(tenant_id, fixation_id, component_code, component_name, category, monthly_amount, annual_amount, rounding_applied, display_order, created_by) " +
                "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)")) {
            for (PayCalculationEngine.CalculatedLine l : lines) {
                ps.setObject(1, ctx.getTenantId());
                ps.setObject(2, fixationId);
                ps.setString(3, l.code);
                ps.setString(4, l.name);
                ps.setString(5, l.category);
                ps.setBigDecimal(6, l.monthlyAmount);
                ps.setBigDecimal(7, l.annualAmount);
                ps.setString(8, l.roundingApplied);
                ps.setInt(9, l.displayOrder);
                ps.setObject(10, ctx.getUserId());
                ps.addBatch();
            }
            ps.executeBatch();
        }
    }

    private Map<String, Object> loadFixation(Connection conn, Hrm05SecurityContext ctx, UUID fixationId, boolean maskAmounts) throws SQLException {
        Map<String, Object> m = new LinkedHashMap<String, Object>();
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT id, employee_id, campus_id, pay_grade_id, designation_ref, fixation_reason, effective_from, effective_to, " +
                "gross_monthly, total_ctc_monthly, total_ctc_annual, exception_flag, exception_justification, salary_hold_flag, status, " +
                "drafter_id, last_edited_by, submitted_by, hr_reviewed_by, approved_by, letter_document_ref, external_approval_ref, row_version " +
                "FROM hrm.salary_fixations WHERE tenant_id = ? AND id = ?")) {
            ps.setObject(1, ctx.getTenantId());
            ps.setObject(2, fixationId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) throw new ProblemJson.ApiException(404, "HRM05_NOT_FOUND", "Not Found", "Fixation not found.");
                m.put("id", rs.getObject("id").toString());
                m.put("employeeId", rs.getObject("employee_id").toString());
                m.put("campusId", rs.getObject("campus_id") != null ? rs.getObject("campus_id").toString() : null);
                m.put("payGradeId", rs.getObject("pay_grade_id").toString());
                m.put("designationRef", rs.getString("designation_ref"));
                m.put("fixationReason", rs.getString("fixation_reason"));
                m.put("effectiveFrom", rs.getDate("effective_from").toString());
                m.put("effectiveTo", rs.getDate("effective_to") != null ? rs.getDate("effective_to").toString() : null);
                m.put("grossMonthly", maskAmounts ? "[MASKED]" : rs.getBigDecimal("gross_monthly").toPlainString());
                m.put("totalCtcMonthly", maskAmounts ? "[MASKED]" : rs.getBigDecimal("total_ctc_monthly").toPlainString());
                m.put("totalCtcAnnual", maskAmounts ? "[MASKED]" : rs.getBigDecimal("total_ctc_annual").toPlainString());
                m.put("exceptionFlag", Boolean.valueOf(rs.getBoolean("exception_flag")));
                m.put("salaryHoldFlag", Boolean.valueOf(rs.getBoolean("salary_hold_flag")));
                m.put("status", rs.getString("status"));
                m.put("letterDocumentRef", rs.getObject("letter_document_ref") != null ? rs.getObject("letter_document_ref").toString() : null);
                m.put("externalApprovalRef", rs.getString("external_approval_ref"));
                m.put("version", Integer.valueOf(rs.getInt("row_version")));
            }
        }
        List<Map<String, Object>> items = new ArrayList<Map<String, Object>>();
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT component_code, component_name, category, monthly_amount, annual_amount, rounding_applied, display_order " +
                "FROM hrm.salary_fixation_items WHERE tenant_id = ? AND fixation_id = ? ORDER BY display_order")) {
            ps.setObject(1, ctx.getTenantId());
            ps.setObject(2, fixationId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Map<String, Object> line = new LinkedHashMap<String, Object>();
                    line.put("componentCode", rs.getString("component_code"));
                    line.put("componentName", rs.getString("component_name"));
                    line.put("category", rs.getString("category"));
                    line.put("monthlyAmount", maskAmounts ? "[MASKED]" : rs.getBigDecimal("monthly_amount").toPlainString());
                    line.put("annualAmount", maskAmounts ? "[MASKED]" : rs.getBigDecimal("annual_amount").toPlainString());
                    line.put("roundingApplied", rs.getString("rounding_applied"));
                    items.add(line);
                }
            }
        }
        m.put("items", items);
        return m;
    }

    private void recordRefusedSecurityAudit(Hrm05SecurityContext ctx, String action, UUID entityId, String detail) {
        try {
            db.withTenantTransaction(ctx, new Hrm05Database.SqlWork<Void>() {
                @Override
                public Void apply(Connection conn) throws SQLException {
                    writeAudit(conn, ctx, action, "security", entityId != null ? entityId.toString() : "N/A",
                            mapOf("detail", SecurityMasker.mask(detail), "role", ctx.getRoleCode()));
                    return null;
                }
            });
        } catch (Exception ignored) {
            logger.warn("Refused security event [action={}, role={}, corr={}]", action, ctx.getRoleCode(), ctx.getCorrelationId());
        }
    }

    private void writeAudit(Connection conn, Hrm05SecurityContext ctx, String action, String entityType, String entityId, Map<String, Object> meta) {
        java.sql.Savepoint sp = null;
        try {
            sp = conn.setSavepoint();
            UUID resUuid = null;
            try { if (entityId != null) resUuid = UUID.fromString(entityId); } catch (IllegalArgumentException ignored) {}
            try (PreparedStatement ps = conn.prepareStatement(
                    "INSERT INTO audit.events (tenant_id, college_id, action, principal_id, principal_type, resource_type, resource_id, status, severity, correlation_id, detail, created_by) " +
                    "VALUES (?, ?, ?, ?, ?, ?, ?, 'SUCCESS', 'INFO', ?, ?::jsonb, ?)")) {
                ps.setObject(1, ctx.getTenantId());
                ps.setObject(2, ctx.getCollegeId());
                ps.setString(3, action);
                ps.setObject(4, ctx.getUserId());
                ps.setString(5, ctx.getRoleCode());
                ps.setString(6, entityType);
                ps.setObject(7, resUuid);
                ps.setString(8, ctx.getCorrelationId());
                ps.setString(9, SecurityMasker.mask(JsonUtil.toJson(meta)));
                ps.setObject(10, ctx.getUserId());
                ps.executeUpdate();
            }
            conn.releaseSavepoint(sp);
        } catch (SQLException ex) {
            if (sp != null) { try { conn.rollback(sp); } catch (SQLException ignored) {} }
            logger.warn("Audit insert deferred [action={}, corr={}]: {}", action, ctx.getCorrelationId(), SecurityMasker.mask(ex.getMessage()));
        }
    }

    private void writeOutbox(Connection conn, Hrm05SecurityContext ctx, String eventType, String aggregateType, UUID aggregateId, Map<String, Object> data) {
        Map<String, Object> envelope = new LinkedHashMap<String, Object>();
        envelope.put("eventId", "EVT-HRM05-" + UUID.randomUUID().toString().substring(0, 8));
        envelope.put("eventType", eventType);
        envelope.put("timestamp", Instant.now().toString());
        envelope.put("source", "HRM-05");
        envelope.put("correlationId", ctx.getCorrelationId());
        envelope.put("data", data);
        String payload = SecurityMasker.mask(JsonUtil.toJson(envelope));
        java.sql.Savepoint sp = null;
        try {
            sp = conn.setSavepoint();
            try (PreparedStatement ps = conn.prepareStatement(
                    "INSERT INTO sys.outbox_events (tenant_id, service, aggregate_type, aggregate_id, event_type, payload, status, attempts) " +
                    "VALUES (?, 'HRM-05', ?, ?, ?, ?::jsonb, 'PENDING', 0)")) {
                ps.setObject(1, ctx.getTenantId());
                ps.setString(2, aggregateType);
                ps.setObject(3, aggregateId);
                ps.setString(4, eventType);
                ps.setString(5, payload);
                ps.executeUpdate();
            }
            conn.releaseSavepoint(sp);
        } catch (SQLException ex) {
            if (sp != null) { try { conn.rollback(sp); } catch (SQLException ignored) {} }
            logger.warn("Outbox insert warning [eventType={}, corr={}]: {}", eventType, ctx.getCorrelationId(), SecurityMasker.mask(ex.getMessage()));
        }
    }

    private List<PayCalculationEngine.ComponentInput> parseComponentInputs(Map<String, Object> body) {
        List<Map<String, Object>> raw = JsonUtil.mapList(body, "items");
        if (raw.isEmpty()) {
            throw new ProblemJson.ApiException(422, "HRM05_EMPTY_ITEMS", "Unprocessable Entity", "At least one pay component item is required.");
        }
        List<PayCalculationEngine.ComponentInput> list = new ArrayList<PayCalculationEngine.ComponentInput>();
        int idx = 1;
        for (Map<String, Object> m : raw) {
            list.add(new PayCalculationEngine.ComponentInput(
                    reqStr(m, "componentCode").toUpperCase(),
                    JsonUtil.strOr(m, "componentName", reqStr(m, "componentCode")),
                    JsonUtil.strOr(m, "category", "EARNING").toUpperCase(),
                    JsonUtil.strOr(m, "formulaType", "FIXED").toUpperCase(),
                    JsonUtil.str(m, "dependsOnCode"),
                    reqDecimal(m, "value"),
                    JsonUtil.strOr(m, "roundingMode", "HALF_UP").toUpperCase(),
                    JsonUtil.integer(m, "roundingScale") != null ? JsonUtil.integer(m, "roundingScale").intValue() : 2,
                    idx++
            ));
        }
        return list;
    }

    private <T> T execTx(Hrm05SecurityContext ctx, Hrm05Database.SqlWork<T> work) {
        try {
            return db.withTenantTransaction(ctx, work);
        } catch (ProblemJson.ApiException ex) {
            throw ex;
        } catch (SQLException ex) {
            String state = ex.getSQLState();
            if ("23505".equals(state)) {
                throw new ProblemJson.ApiException(409, "HRM05_CONFLICT", "Conflict", "Duplicate record violates uniqueness invariant.");
            }
            if ("23514".equals(state) || "22P02".equals(state)) {
                throw new ProblemJson.ApiException(422, "HRM05_CONSTRAINT_VIOLATION", "Unprocessable Entity", "Data constraint violation.");
            }
            if ("42501".equals(state)) {
                throw new ProblemJson.ApiException(403, "HRM05_RLS_OR_IMMUTABLE_DENIED", "Forbidden", "Database RLS or append-only policy rejected operation.");
            }
            throw new ProblemJson.ApiException(500, "HRM05_DB_ERROR", "Internal Server Error", "Database operation failed.");
        }
    }

    private static String reqStr(Map<String, Object> m, String key) {
        String v = JsonUtil.str(m, key);
        if (v == null || v.isEmpty()) {
            throw new ProblemJson.ApiException(422, "HRM05_MISSING_FIELD", "Unprocessable Entity", "Missing required field: " + key);
        }
        return v;
    }

    private static BigDecimal reqDecimal(Map<String, Object> m, String key) {
        BigDecimal d = JsonUtil.decimal(m, key);
        if (d == null) {
            throw new ProblemJson.ApiException(422, "HRM05_MISSING_FIELD", "Unprocessable Entity", "Missing numeric field: " + key);
        }
        return d;
    }

    private static LocalDate parseDateOr(String s, LocalDate def) {
        return (s == null || s.isEmpty()) ? def : LocalDate.parse(s);
    }

    private static UUID optUuid(String s) {
        if (s == null || s.isEmpty()) return null;
        return UUID.fromString(s);
    }

    private static Map<String, Object> mapOf(Object... kv) {
        Map<String, Object> m = new LinkedHashMap<String, Object>();
        for (int i = 0; i + 1 < kv.length; i += 2) {
            m.put(String.valueOf(kv[i]), kv[i + 1]);
        }
        return m;
    }
}
