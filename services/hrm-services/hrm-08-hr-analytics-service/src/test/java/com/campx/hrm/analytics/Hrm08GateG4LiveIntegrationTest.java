package com.campx.hrm.analytics;

import com.campx.hrm.analytics.persistence.Hrm08Database;
import com.campx.hrm.analytics.security.Hrm08SecurityContext;
import com.campx.hrm.analytics.server.Hrm08Server;
import com.campx.hrm.analytics.service.Hrm08WorkflowService;
import com.campx.hrm.analytics.util.ProblemJson;
import org.junit.Assume;
import org.junit.Test;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

/**
 * Live DEV Supabase fixture-backed Gate G4 integration test covering all 11 Gate G4 stories:
 * US-017, US-018, US-019, US-020, US-021, US-022, US-023, US-024, US-025, US-028, US-049.
 * Targets DEV azulbaxszsqxymqmlwfe ONLY.
 */
public class Hrm08GateG4LiveIntegrationTest {

    private static final UUID DEV_TENANT_ID = UUID.fromString("a0000000-0000-0000-0000-000000000001");
    private static final UUID COLLEGE_A = UUID.fromString("c0000000-0000-0000-0000-000000000001");
    private static final UUID COLLEGE_B = UUID.fromString("c0000000-0000-0000-0000-000000000002");
    private static final UUID DEPT_A = UUID.fromString("d0000000-0000-0000-0000-000000000001");
    private static final UUID DEPT_B = UUID.fromString("d0000000-0000-0000-0000-000000000002");

    private static final UUID R17_USER = UUID.fromString("44444444-4444-4444-8444-000000000117");
    private static final UUID R18_USER = UUID.fromString("44444444-4444-4444-8444-000000000118");
    private static final UUID R05_INST_USER = UUID.fromString("44444444-4444-4444-8444-000000000105");
    private static final UUID R05_COL_A_USER = UUID.fromString("44444444-4444-4444-8444-000000000205");
    private static final UUID R04_COL_A_USER = UUID.fromString("44444444-4444-4444-8444-000000000104");
    private static final UUID R08_DEPT_A_USER = UUID.fromString("44444444-4444-4444-8444-000000000108");
    private static final UUID R29_COL_A_USER = UUID.fromString("44444444-4444-4444-8444-000000000129");
    private static final UUID R28_AUDITOR_USER = UUID.fromString("44444444-4444-4444-8444-000000000128");
    private static final UUID SELF_FACULTY_USER = UUID.fromString("44444444-4444-4444-8444-000000000110");

    @Test
    @SuppressWarnings("unchecked")
    public void liveDevGateG4AllElevenStoriesFixtureBacked() throws Exception {
        String dbUrl = System.getenv("SUPABASE_JDBC_URL");
        String dbUser = System.getenv("SUPABASE_USER");
        Assume.assumeTrue("Skipping live DEV G4 test: DEV azulbaxszsqxymqmlwfe not configured",
                dbUrl != null && ((dbUrl + " " + (dbUser == null ? "" : dbUser)).contains("azulbaxszsqxymqmlwfe")));

        final String prevAuth = System.getProperty("CAMPX_INTERNAL_AUTH_ENABLED");
        System.setProperty("CAMPX_INTERNAL_AUTH_ENABLED", "false");
        final String suffix = String.valueOf(System.currentTimeMillis() % 100000L);
        final String periodKey = "G4-AY-" + suffix;
        final LocalDate today = LocalDate.now();

        Hrm08Database db = new Hrm08Database();
        Hrm08Server server = new Hrm08Server(8122, db);
        Hrm08WorkflowService wf = server.getWorkflowService();
        Hrm08SecurityContext svcCtx = Hrm08SecurityContext.forServiceScheduler(DEV_TENANT_ID, "g4-seed");

        final UUID[] realEmployeeIdHolder = new UUID[1];
        final UUID[] realCollegeA = new UUID[] { COLLEGE_A };

        try {
            // Seed deterministic golden fixtures in DEV (cleaned up in finally)
            db.withTenantTransaction(svcCtx, new Hrm08Database.SqlWork<Void>() {
                @Override
                public Void apply(Connection conn) throws SQLException {
                    // Find a real college & employee in DEV tenant so FK constraints & hrm08_current_employee_id() resolve cleanly
                    try (PreparedStatement ps = conn.prepareStatement(
                            "SELECT id FROM core.colleges WHERE tenant_id = ? AND deleted_at IS NULL LIMIT 1")) {
                        ps.setObject(1, DEV_TENANT_ID);
                        try (ResultSet rs = ps.executeQuery()) {
                            if (rs.next()) realCollegeA[0] = (UUID) rs.getObject("id");
                        }
                    }
                    try (PreparedStatement ps = conn.prepareStatement(
                            "SELECT id FROM hrm.employees WHERE tenant_id = ? AND deleted_at IS NULL LIMIT 1")) {
                        ps.setObject(1, DEV_TENANT_ID);
                        try (ResultSet rs = ps.executeQuery()) {
                            if (rs.next()) realEmployeeIdHolder[0] = (UUID) rs.getObject("id");
                        }
                    }

                    // Fresh sync run with HRM-09 UNAVAILABLE
                    try (PreparedStatement ps = conn.prepareStatement(
                            "INSERT INTO hrm.analytics_sync_runs (id, tenant_id, run_type, as_of_date, status, source_statuses, records_processed, completed_at) " +
                            "VALUES (?, ?, 'MANUAL', ?, 'DEGRADED', '{\"HRM-01\":\"SUCCESS\",\"HRM-09\":\"UNAVAILABLE\"}'::jsonb, 42, now())")) {
                        ps.setObject(1, UUID.randomUUID());
                        ps.setObject(2, DEV_TENANT_ID);
                        ps.setDate(3, Date.valueOf(today));
                        ps.executeUpdate();
                    }

                    // Executive & College A1 aggregates
                    insertAgg(conn, null, null, "INSTITUTION", periodKey, today, "HEADCOUNT_ACTIVE", "A1", "ALL", "ALL", 120, new BigDecimal("120"), "VISIBLE");
                    insertAgg(conn, realCollegeA[0], null, "COLLEGE", periodKey, today, "HEADCOUNT_ACTIVE", "A1", "ALL", "ALL", 60, new BigDecimal("60"), "VISIBLE");
                    insertAgg(conn, realCollegeA[0], null, "COLLEGE", periodKey, today, "ATTRITION_RATE_ANNUAL", "A1", "ALL", "ALL", 60, new BigDecimal("4.50"), "VISIBLE");
                    insertAgg(conn, COLLEGE_B, null, "COLLEGE", periodKey, today, "HEADCOUNT_ACTIVE", "A1", "ALL", "ALL", 60, new BigDecimal("60"), "VISIBLE");

                    // Department A (R08 own-dept) operational + own-dept appraisal (OD-07 & OD-10)
                    insertAgg(conn, realCollegeA[0], DEPT_A, "DEPARTMENT", periodKey, today, "HEADCOUNT_ACTIVE", "A1", "ALL", "ALL", 4, new BigDecimal("4"), "VISIBLE");
                    insertAgg(conn, realCollegeA[0], DEPT_A, "DEPARTMENT", periodKey, today, "LEAVE_UTILIZATION_PCT", "A2", "ALL", "ALL", 4, new BigDecimal("42.00"), "VISIBLE");
                    insertAgg(conn, realCollegeA[0], DEPT_A, "DEPARTMENT", periodKey, today, "APPRAISAL_COMPLETION_PCT", "A2", "ALL", "ALL", 15, new BigDecimal("86.67"), "VISIBLE");
                    insertAgg(conn, realCollegeA[0], DEPT_A, "DEPARTMENT", periodKey, today, "APPRAISAL_RATING_DIST", "A2", "ratingBand", "EXCEEDS", 3, new BigDecimal("20.00"), "VISIBLE");
                    insertAgg(conn, realCollegeA[0], DEPT_A, "DEPARTMENT", periodKey, today, "APPRAISAL_RATING_DIST", "A2", "ratingBand", "MEETS", 12, new BigDecimal("80.00"), "VISIBLE");

                    // Sensitive A3 fixtures: compensation-bands, institution appraisal, exit reasons (l-diversity), dept attrition
                    insertAgg(conn, null, null, "INSTITUTION", periodKey, today, "COMPENSATION_COST_BAND", "A3", "compBand", "BAND_A", 20, new BigDecimal("20"), "VISIBLE");
                    insertAgg(conn, null, null, "INSTITUTION", periodKey, today, "COMPENSATION_COST_BAND", "A3", "compBand", "BAND_B", 15, new BigDecimal("15"), "VISIBLE");
                    insertAgg(conn, null, null, "INSTITUTION", periodKey, today, "COMPENSATION_COST_BAND", "A3", "compBand", "BAND_C", 2, new BigDecimal("2"), "VISIBLE");

                    // Exit reasons failing l-diversity (>= 90% single reason) -> must be L_SUPPRESSED
                    insertAgg(conn, null, null, "INSTITUTION", periodKey, today, "EXIT_REASON_DIST", "A3", "exitReasonCategory", "BETTER_OFFER", 19, new BigDecimal("95.00"), "VISIBLE");
                    insertAgg(conn, null, null, "INSTITUTION", periodKey, today, "EXIT_REASON_DIST", "A3", "exitReasonCategory", "RELOCATION", 1, new BigDecimal("5.00"), "VISIBLE");

                    // Department attrition (A3) with 1 small cell + 1 large cell -> triggers PARENT_TOTAL_FALLBACK
                    insertAgg(conn, realCollegeA[0], DEPT_A, "DEPARTMENT", periodKey, today, "ATTRITION_RATE_ANNUAL", "A3", "departmentId", DEPT_A.toString(), 3, new BigDecimal("5.00"), "VISIBLE");
                    insertAgg(conn, realCollegeA[0], DEPT_B, "DEPARTMENT", periodKey, today, "ATTRITION_RATE_ANNUAL", "A3", "departmentId", DEPT_B.toString(), 10, new BigDecimal("6.00"), "VISIBLE");

                    // Self summary row (US-021)
                    if (realEmployeeIdHolder[0] != null) {
                        try (PreparedStatement ps = conn.prepareStatement(
                                "INSERT INTO hrm.analytics_self_summaries " +
                                "(tenant_id, employee_id, college_id, department_id, period_key, as_of_date, " +
                                " attendance_pct, leave_entitled_days, leave_utilized_days, leave_remaining_days, appraisal_cycle_status) " +
                                "VALUES (?, ?, ?, ?, ?, ?, 96.50, 20.00, 6.00, 14.00, 'COMPLETED') " +
                                "ON CONFLICT (tenant_id, employee_id, period_key) DO NOTHING")) {
                            ps.setObject(1, DEV_TENANT_ID);
                            ps.setObject(2, realEmployeeIdHolder[0]);
                            ps.setObject(3, realCollegeA[0]);
                            ps.setObject(4, DEPT_A);
                            ps.setString(5, periodKey);
                            ps.setDate(6, Date.valueOf(today));
                            ps.executeUpdate();
                        }
                    }
                    return null;
                }
            });

            final UUID colA = realCollegeA[0];
            Hrm08SecurityContext r17 = new Hrm08SecurityContext(DEV_TENANT_ID, R17_USER, null, null, null, "HR_MANAGER", "", "g4-r17");
            Hrm08SecurityContext r18 = new Hrm08SecurityContext(DEV_TENANT_ID, R18_USER, null, null, null, "HR_OFFICER", "", "g4-r18");
            Hrm08SecurityContext r05Inst = new Hrm08SecurityContext(DEV_TENANT_ID, R05_INST_USER, null, null, null, "PRINCIPAL", "", "g4-r05-inst");
            Hrm08SecurityContext r05ColA = new Hrm08SecurityContext(DEV_TENANT_ID, R05_COL_A_USER, null, colA, null, "PRINCIPAL", "", "g4-r05-cola");
            Hrm08SecurityContext r04ColA = new Hrm08SecurityContext(DEV_TENANT_ID, R04_COL_A_USER, null, colA, null, "COLLEGE_ADMIN", "", "g4-r04");
            Hrm08SecurityContext r08DeptA = new Hrm08SecurityContext(DEV_TENANT_ID, R08_DEPT_A_USER, null, colA, DEPT_A, "HOD", "", "g4-r08");
            Hrm08SecurityContext r29ColA = new Hrm08SecurityContext(DEV_TENANT_ID, R29_COL_A_USER, null, colA, null, "REPORT_USER", "", "g4-r29");
            Hrm08SecurityContext r28Aud = new Hrm08SecurityContext(DEV_TENANT_ID, R28_AUDITOR_USER, null, null, null, "AUDITOR", "", "g4-r28");

            // --- US-018: Executive dashboard with freshness & HRM-09 UNAVAILABLE ---
            Map<String, Object> exec = wf.getExecutiveDashboard(r17, Collections.singletonMap("periodKey", periodKey));
            assertEquals("EXECUTIVE", exec.get("dashboard"));
            assertNotNull(exec.get("lastRefreshedAt"));
            assertEquals(Boolean.FALSE, exec.get("isStale"));
            Map<String, Object> srcStatus = (Map<String, Object>) exec.get("sourceStatus");
            assertEquals("UNAVAILABLE", srcStatus.get("HRM-09"));
            assertTrue(((Number) exec.get("total")).intValue() >= 3);

            // --- US-019: HOD (R08) exact own-dept headcount/leave (OD-10) + own-dept appraisal k>=5 (OD-07) ---
            Map<String, Object> deptDash = wf.getDepartmentDashboard(r08DeptA, Collections.singletonMap("periodKey", periodKey));
            assertEquals(DEPT_A.toString(), deptDash.get("departmentId"));
            List<Map<String, Object>> opMetrics = (List<Map<String, Object>>) deptDash.get("operationalMetrics");
            assertTrue("Expected exact own-dept headcount even when < k", opMetrics.size() >= 2);
            Map<String, Object> ownAppr = (Map<String, Object>) deptDash.get("ownDepartmentAppraisal");
            assertEquals(Boolean.FALSE, ownAppr.get("commentTextIncluded"));
            assertEquals("PARENT_TOTAL_FALLBACK", ownAppr.get("parentTotalStatus"));
            // HOD blocked on other dept, compensation (D_RBAC_M12) & dept attrition (TIER_VIOLATION)
            assertApiError(403, "D_RBAC_M12_VIOLATION", () -> {
                try { wf.getDepartmentDashboard(r08DeptA, Collections.singletonMap("departmentId", DEPT_B.toString())); }
                catch (SQLException e) { throw new RuntimeException(e); }
            });
            assertApiError(403, "TIER_VIOLATION", () -> {
                try { wf.getSensitiveDashboard(r08DeptA, "department-attrition", Collections.singletonMap("periodKey", periodKey)); }
                catch (SQLException e) { throw new RuntimeException(e); }
            });

            // --- US-020: College Admin (R04) A1 readiness incl. overall college attrition (OD-16) ---
            Map<String, Object> colDash = wf.getCollegeReadinessDashboard(r04ColA, Collections.singletonMap("periodKey", periodKey));
            assertEquals("A1", colDash.get("sensitivityTier"));
            assertEquals(colA.toString(), colDash.get("collegeId"));
            assertTrue(((Number) colDash.get("total")).intValue() >= 2);
            assertApiError(403, "D_RBAC_M12_VIOLATION", () -> {
                try { wf.getSensitiveDashboard(r04ColA, "compensation-bands", Collections.singletonMap("periodKey", periodKey)); }
                catch (SQLException e) { throw new RuntimeException(e); }
            });
            assertApiError(403, "TIER_VIOLATION", () -> {
                try { wf.getSensitiveDashboard(r04ColA, "attrition-reasons", Collections.singletonMap("periodKey", periodKey)); }
                catch (SQLException e) { throw new RuntimeException(e); }
            });

            // --- US-021: Employee self-summary strictly from analytics_self_summaries ---
            if (realEmployeeIdHolder[0] != null) {
                Hrm08SecurityContext selfCtx = new Hrm08SecurityContext(DEV_TENANT_ID, SELF_FACULTY_USER,
                        realEmployeeIdHolder[0], colA, DEPT_A, "FACULTY", "", "g4-self");
                Map<String, Object> mySum = wf.getMySummary(selfCtx, Collections.singletonMap("periodKey", periodKey));
                assertEquals("SELF", mySum.get("scope"));
                assertEquals(Integer.valueOf(1), mySum.get("total"));
                assertApiError(403, "TIER_VIOLATION", () -> {
                    try { wf.getExecutiveDashboard(selfCtx, Collections.<String, String>emptyMap()); }
                    catch (SQLException e) { throw new RuntimeException(e); }
                });
            }

            // --- US-022: Sensitive A3 dashboards (R17/R18/R05 ONLY; k>=5 + l-diversity + complementary + PARENT_TOTAL_FALLBACK) ---
            Map<String, Object> comp = wf.getSensitiveDashboard(r17, "compensation-bands", Collections.singletonMap("periodKey", periodKey));
            List<Map<String, Object>> compCells = (List<Map<String, Object>>) comp.get("cells");
            assertEquals(3, compCells.size());
            // BAND_C (2 < 5) -> K_SUPPRESSED; BAND_B (15, smallest visible) -> COMPLEMENTARY_SUPPRESSED
            assertEquals("VISIBLE", compCells.get(0).get("suppressionStatus"));
            assertEquals("COMPLEMENTARY_SUPPRESSED", compCells.get(1).get("suppressionStatus"));
            assertEquals("K_SUPPRESSED", compCells.get(2).get("suppressionStatus"));

            Map<String, Object> exitReasons = wf.getSensitiveDashboard(r17, "attrition-reasons", Collections.singletonMap("periodKey", periodKey));
            assertEquals("L_SUPPRESSED", exitReasons.get("parentTotalStatus"));

            Map<String, Object> deptAttr = wf.getSensitiveDashboard(r17, "department-attrition", Collections.singletonMap("periodKey", periodKey));
            assertEquals("PARENT_TOTAL_FALLBACK", deptAttr.get("parentTotalStatus"));
            assertNull(deptAttr.get("parentTotalCohort"));

            // --- US-023: R29 ABAC-scoped A1/A2 operational (explicitly blocked from appraisal at any level, A3, A4) ---
            Map<String, Object> r29Exec = wf.getExecutiveDashboard(r29ColA, Collections.singletonMap("periodKey", periodKey));
            assertTrue(((Number) r29Exec.get("total")).intValue() >= 2);
            assertApiError(403, "TIER_VIOLATION", () -> {
                try { wf.getBreakdown(r29ColA, mapOf("metric", "APPRAISAL_COMPLETION_PCT", "groupBy", "departmentId", "scopeLevel", "DEPARTMENT")); }
                catch (SQLException e) { throw new RuntimeException(e); }
            });
            assertApiError(403, "TIER_VIOLATION", () -> {
                try { wf.createExportJob(r29ColA, mapObj("templateCode", "A3_COMP", "sensitivityTier", "A3"), null); }
                catch (SQLException e) { throw new RuntimeException(e); }
            });

            // --- US-025: Bounded custom report query builder ---
            Map<String, Object> customReq = new LinkedHashMap<String, Object>();
            customReq.put("metrics", Arrays.asList("HEADCOUNT_ACTIVE", "ATTRITION_RATE_ANNUAL"));
            customReq.put("dimensions", Collections.<String>emptyList());
            customReq.put("periodKey", periodKey);
            Map<String, Object> customRes = wf.executeCustomQuery(r04ColA, customReq);
            assertEquals("CUSTOM_BOUNDED", customRes.get("queryType"));
            assertEquals(Boolean.TRUE, customRes.get("fixtureBacked"));

            // Reject negated NOT_IN filter (anti-differencing)
            Map<String, Object> badCustom = new LinkedHashMap<String, Object>(customReq);
            badCustom.put("filters", Collections.singletonMap("departmentId", "NOT_IN(dept1)"));
            assertApiError(422, "HRM08_DIFFERENCING_FILTER_DENIED", () -> {
                try { wf.executeCustomQuery(r17, badCustom); }
                catch (SQLException e) { throw new RuntimeException(e); }
            });

            // --- US-024 & US-049: Statutory A4 packs (PF/ESI/PT strictly R17 ONLY) + Scope-Matched Dual-Approval ---
            // R18 blocked from PF/ESI/PT via statutory endpoint AND blocked from bypassing via generic POST /exports
            assertApiError(403, "TIER_VIOLATION", () -> {
                try {
                    wf.runStatutoryPack(r18, "PF-ESI-PT", mapObj("asOfDate", today.toString(), "purposeCode", "STATUTORY_PF_ESI_PT"), null);
                } catch (SQLException e) { throw new RuntimeException(e); }
            });
            assertApiError(422, "HRM08_USE_STATUTORY_ENDPOINT", () -> {
                try {
                    wf.createExportJob(r18, mapObj("templateCode", "STATUTORY_PF_ESI_PT_SUMMARY", "sensitivityTier", "A4", "purposeCode", "STATUTORY_PF_ESI_PT"), null);
                } catch (SQLException e) { throw new RuntimeException(e); }
            });
            // Missing asOfDate -> 400
            assertApiError(400, "HRM08_AS_OF_DATE_REQUIRED", () -> {
                try {
                    wf.runStatutoryPack(r17, "AISHE", mapObj("purposeCode", "STATUTORY_AISHE"), null);
                } catch (SQLException e) { throw new RuntimeException(e); }
            });

            // R17 triggers institution-level PF/ESI/PT -> PENDING_APPROVAL
            Map<String, Object> pfJob = wf.runStatutoryPack(r17, "PF-ESI-PT",
                    mapObj("asOfDate", today.toString(), "purposeCode", "STATUTORY_PF_ESI_PT", "outputFormat", "CSV"),
                    "idem-pf-" + suffix);
            assertEquals("PENDING_APPROVAL", pfJob.get("status"));
            assertEquals("INSTITUTION", pfJob.get("approvalScope"));
            final String pfExportId = (String) pfJob.get("exportId");

            // Self-approval by R17 -> 403 SOD_VIOLATION
            assertApiError(403, "SOD_VIOLATION", () -> {
                try { wf.approveExportJob(r17, pfExportId, mapObj("approve", Boolean.TRUE)); }
                catch (SQLException e) { throw new RuntimeException(e); }
            });
            // Single-college R05 blocked on INSTITUTION export -> 403 SOD_VIOLATION (OD-14)
            assertApiError(403, "SOD_VIOLATION", () -> {
                try { wf.approveExportJob(r05ColA, pfExportId, mapObj("approve", Boolean.TRUE)); }
                catch (SQLException e) { throw new RuntimeException(e); }
            });
            // Institution-level R05 approves -> COMPLETED with durable filing record
            Map<String, Object> approvedPf = wf.approveExportJob(r05Inst, pfExportId, mapObj("approve", Boolean.TRUE));
            assertEquals("COMPLETED", approvedPf.get("status"));
            assertNotNull(approvedPf.get("fileSha256Hash"));
            assertNotNull(approvedPf.get("filingFinalizedAt"));

            // Non-statutory A4 export with NULL threshold fails closed -> PENDING_APPROVAL (US-049)
            Map<String, Object> colA4 = wf.createExportJob(r18,
                    mapObj("templateCode", "CUSTOM_A4_ROSTER", "sensitivityTier", "A4",
                            "purposeCode", "EXECUTIVE_GOVERNANCE", "collegeId", colA.toString(), "estimatedRowCount", Integer.valueOf(5)),
                    "idem-cola4-" + suffix);
            assertEquals("PENDING_APPROVAL", colA4.get("status"));
            assertEquals("COLLEGE", colA4.get("approvalScope"));
            // Single-college R05 CAN approve college-level A4 export for own college (OD-14)
            Map<String, Object> approvedColA4 = wf.approveExportJob(r05ColA, (String) colA4.get("exportId"), mapObj("approve", Boolean.TRUE));
            assertEquals("COMPLETED", approvedColA4.get("status"));

            // --- US-028: Own-job download isolation, R17 break-glass, R28 zero export, 410 GONE on EXPIRED ---
            // R28 Auditor blocked from creating or downloading exports
            assertApiError(403, "TIER_VIOLATION", () -> {
                try { wf.createExportJob(r28Aud, mapObj("templateCode", "OPERATIONAL_WORKFORCE_KPI", "sensitivityTier", "A1"), null); }
                catch (SQLException e) { throw new RuntimeException(e); }
            });
            assertApiError(403, "TIER_VIOLATION", () -> {
                try { wf.downloadExportJob(r28Aud, pfExportId, null); }
                catch (SQLException e) { throw new RuntimeException(e); }
            });

            // Owner R17 downloads own finalized export -> 200
            Map<String, Object> dlOwn = wf.downloadExportJob(r17, pfExportId, null);
            assertEquals(Boolean.FALSE, dlOwn.get("crossUserBreakGlass"));
            assertEquals(Integer.valueOf(1), dlOwn.get("downloadCount"));

            // Non-owner R18 blocked from downloading R17's export -> 403
            assertApiError(403, "HRM08_EXPORT_OWNERSHIP_VIOLATION", () -> {
                try { wf.downloadExportJob(r18, pfExportId, null); }
                catch (SQLException e) { throw new RuntimeException(e); }
            });

            // R17 blocked from downloading R18's export without breakGlassReason -> 403
            final String r18ExportId = (String) approvedColA4.get("exportId");
            assertApiError(403, "HRM08_BREAK_GLASS_REQUIRED", () -> {
                try { wf.downloadExportJob(r17, r18ExportId, null); }
                catch (SQLException e) { throw new RuntimeException(e); }
            });

            // R17 succeeds with explicit breakGlassReason -> 200 + EXPORT_CROSS_USER_DOWNLOAD audit
            Map<String, Object> dlBreakGlass = wf.downloadExportJob(r17, r18ExportId, "Compliance audit oversight verification");
            assertEquals(Boolean.TRUE, dlBreakGlass.get("crossUserBreakGlass"));

            // Transition job to EXPIRED (allowed by immutability trigger) -> download returns 410 GONE
            db.withTenantTransaction(svcCtx, new Hrm08Database.SqlWork<Void>() {
                @Override
                public Void apply(Connection conn) throws SQLException {
                    try (PreparedStatement ps = conn.prepareStatement(
                            "UPDATE hrm.analytics_export_jobs SET status = 'EXPIRED', updated_at = now() WHERE id = ? AND tenant_id = ?")) {
                        ps.setObject(1, UUID.fromString(r18ExportId));
                        ps.setObject(2, DEV_TENANT_ID);
                        ps.executeUpdate();
                    }
                    return null;
                }
            });
            assertApiError(410, "HRM08_EXPORT_EXPIRED", () -> {
                try { wf.downloadExportJob(r18, r18ExportId, null); }
                catch (SQLException e) { throw new RuntimeException(e); }
            });

            // Export job history lists jobs
            Map<String, Object> history = wf.listExportJobs(r17, Collections.<String, String>emptyMap());
            assertTrue(((Number) history.get("total")).intValue() >= 2);
        } finally {
            // Cleanup synthetic aggregate & self-summary fixtures (export_jobs are append-only by design)
            try {
                db.withTenantTransaction(svcCtx, new Hrm08Database.SqlWork<Void>() {
                    @Override
                    public Void apply(Connection conn) throws SQLException {
                        try (PreparedStatement ps = conn.prepareStatement(
                                "DELETE FROM hrm.analytics_dept_aggregates WHERE tenant_id = ? AND period_key = ?")) {
                            ps.setObject(1, DEV_TENANT_ID);
                            ps.setString(2, periodKey);
                            ps.executeUpdate();
                        }
                        try (PreparedStatement ps = conn.prepareStatement(
                                "DELETE FROM hrm.analytics_self_summaries WHERE tenant_id = ? AND period_key = ?")) {
                            ps.setObject(1, DEV_TENANT_ID);
                            ps.setString(2, periodKey);
                            ps.executeUpdate();
                        }
                        return null;
                    }
                });
            } catch (Exception ignored) {}
            server.stop();
            if (prevAuth == null) System.clearProperty("CAMPX_INTERNAL_AUTH_ENABLED");
            else System.setProperty("CAMPX_INTERNAL_AUTH_ENABLED", prevAuth);
        }
    }

    private static void insertAgg(Connection conn, UUID collegeId, UUID deptId, String scopeLevel,
                                  String periodKey, LocalDate asOfDate, String kpiCode, String tier,
                                  String dimKey, String dimVal, int cohort, BigDecimal val, String supp) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO hrm.analytics_dept_aggregates " +
                "(tenant_id, college_id, department_id, scope_level, period_type, period_key, as_of_date, " +
                " kpi_code, formula_version, sensitivity_tier, dimension_key, dimension_value, cohort_size, metric_value, suppression_status) " +
                "VALUES (?, ?, ?, ?, 'AY', ?, ?, ?, 1, ?, ?, ?, ?, ?, ?)")) {
            ps.setObject(1, DEV_TENANT_ID);
            if (collegeId != null) ps.setObject(2, collegeId); else ps.setNull(2, java.sql.Types.OTHER);
            if (deptId != null) ps.setObject(3, deptId); else ps.setNull(3, java.sql.Types.OTHER);
            ps.setString(4, scopeLevel);
            ps.setString(5, periodKey);
            ps.setDate(6, Date.valueOf(asOfDate));
            ps.setString(7, kpiCode);
            ps.setString(8, tier);
            ps.setString(9, dimKey);
            ps.setString(10, dimVal);
            ps.setInt(11, cohort);
            ps.setBigDecimal(12, val);
            ps.setString(13, supp);
            ps.executeUpdate();
        }
    }

    private static Map<String, String> mapOf(String... kv) {
        Map<String, String> m = new LinkedHashMap<String, String>();
        for (int i = 0; i + 1 < kv.length; i += 2) m.put(kv[i], kv[i + 1]);
        return m;
    }

    private static Map<String, Object> mapObj(Object... kv) {
        Map<String, Object> m = new LinkedHashMap<String, Object>();
        for (int i = 0; i + 1 < kv.length; i += 2) m.put(String.valueOf(kv[i]), kv[i + 1]);
        return m;
    }

    private static void assertApiError(int expectedStatus, String expectedCode, Runnable action) {
        try {
            action.run();
            fail("Expected ApiException " + expectedStatus + " " + expectedCode);
        } catch (ProblemJson.ApiException ex) {
            assertEquals(expectedStatus, ex.getStatus());
            assertEquals(expectedCode, ex.getCode());
        }
    }
}
