package com.campx.hrm.analytics;

import com.campx.hrm.analytics.integration.Hrm08UpstreamClient;
import com.campx.hrm.analytics.persistence.Hrm08Database;
import com.campx.hrm.analytics.security.Hrm08SecurityContext;
import com.campx.hrm.analytics.security.Hrm08SecurityMasker;
import com.campx.hrm.analytics.server.Hrm08Server;
import com.campx.hrm.analytics.service.Hrm08IntegrationService;
import com.campx.hrm.analytics.service.Hrm08WorkflowService;
import com.campx.hrm.analytics.util.ProblemJson;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.Assume;
import org.junit.Test;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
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
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

/**
 * Live DEV Supabase Gate G5 integration test covering:
 * US-011..014, US-026, US-027, US-029..031, US-037, US-046, US-047.
 * Targets DEV azulbaxszsqxymqmlwfe ONLY.
 */
public class Hrm08GateG5LiveIntegrationTest {

    private static final UUID DEV_TENANT_ID = UUID.fromString("a0000000-0000-0000-0000-000000000001");
    private static final UUID R17_USER = UUID.fromString("55555555-5555-4555-8555-000000000117");
    private static final UUID R05_USER = UUID.fromString("55555555-5555-4555-8555-000000000105");
    private static final UUID R27_INTEL_USER = UUID.fromString("55555555-5555-4555-8555-000000000227");
    private static final UUID R27_CADM_USER = UUID.fromString("55555555-5555-4555-8555-000000000327");
    private static final UUID R27_IADM_USER = UUID.fromString("55555555-5555-4555-8555-000000000427");
    private static final UUID DEPT_OLD = UUID.fromString("d1000000-0000-0000-0000-000000000001");
    private static final UUID DEPT_NEW = UUID.fromString("d1000000-0000-0000-0000-000000000002");

    @Test
    @SuppressWarnings("unchecked")
    public void liveDevGateG5IntegrationsSyncBackfillStm06SchedulesAndOutbox() throws Exception {
        String dbUrl = System.getenv("SUPABASE_JDBC_URL");
        String dbUser = System.getenv("SUPABASE_USER");
        Assume.assumeTrue("Skipping live DEV G5 test: DEV azulbaxszsqxymqmlwfe not configured",
                dbUrl != null && ((dbUrl + " " + (dbUser == null ? "" : dbUser)).contains("azulbaxszsqxymqmlwfe")));

        final String prevHmac = System.getProperty("CAMPX_GATEWAY_HMAC_SECRET");
        System.setProperty("CAMPX_GATEWAY_HMAC_SECRET", "test-g5-hmac-secret-key");
        final String suffix = String.valueOf(System.currentTimeMillis() % 100000L);
        final UUID stm06DocId = UUID.randomUUID();
        final UUID intelProjId = UUID.randomUUID();
        final UUID testEmpId = UUID.randomUUID();
        final String testPeriod = "G5-AY-" + suffix;

        // Spin up an ephemeral local HTTP server for HRM-01 + STM-06 (while HRM-09 remains offline -> UNAVAILABLE)
        HttpServer mockUpstream = HttpServer.create(new InetSocketAddress(0), 0);
        int mockPort = mockUpstream.getAddress().getPort();
        mockUpstream.createContext("/api/v1/hrm/01/analytics/workforce", exchange ->
                writeJson(exchange, 200, "{\"activeHeadcount\":50,\"total\":50}"));
        mockUpstream.createContext("/api/v1/documents/hrm08/exports", exchange ->
                writeJson(exchange, 201, "{\"documentId\":\"" + stm06DocId + "\",\"encryptedAtRest\":true}"));
        mockUpstream.createContext("/api/v1/documents/hrm08/download-token", exchange ->
                writeJson(exchange, 200, "{\"downloadUrl\":\"https://stm06.live/signed/" + stm06DocId + "?ttl=300\"}"));
        mockUpstream.start();

        String mockBase = "http://localhost:" + mockPort;
        String deadUrl = "http://127.0.0.1:19999";
        Hrm08UpstreamClient upstreamClient = new Hrm08UpstreamClient(
                mockBase, deadUrl, deadUrl, deadUrl, deadUrl, deadUrl, deadUrl, deadUrl, mockBase, 500, 1000);

        Hrm08Database db = new Hrm08Database();
        Hrm08Server server = new Hrm08Server(8122, db, upstreamClient);
        Hrm08IntegrationService integ = server.getIntegrationService();
        Hrm08WorkflowService wf = server.getWorkflowService();

        Hrm08SecurityContext r17 = new Hrm08SecurityContext(DEV_TENANT_ID, R17_USER, null, null, null, "HR_MANAGER", "", "g5-r17");
        Hrm08SecurityContext r27Intel = new Hrm08SecurityContext(DEV_TENANT_ID, R27_INTEL_USER, null, null, null, "SERVICE_CLIENT", "INTELLIGENCE", "g5-intel");
        Hrm08SecurityContext r27Cadm = new Hrm08SecurityContext(DEV_TENANT_ID, R27_CADM_USER, null, null, null, "SERVICE_CLIENT", "CADM_06", "g5-cadm");
        Hrm08SecurityContext r27Iadm = new Hrm08SecurityContext(DEV_TENANT_ID, R27_IADM_USER, null, null, null, "SERVICE_CLIENT", "IADM_06", "g5-iadm");
        Hrm08SecurityContext svcCtx = Hrm08SecurityContext.forServiceScheduler(DEV_TENANT_ID, "g5-seed");

        String createdScheduleId = null;
        try {
            // Seed an anonymized Intelligence projection row (cohort_size >= 5)
            db.withTenantTransaction(svcCtx, new Hrm08Database.SqlWork<Void>() {
                @Override
                public Void apply(Connection conn) throws SQLException {
                    try (PreparedStatement ps = conn.prepareStatement(
                            "INSERT INTO hrm.analytics_intelligence_projections " +
                            "(id, tenant_id, projection_type, period_key, as_of_date, cohort_size, payload) " +
                            "VALUES (?, ?, 'WORKFORCE_TREND', ?, CURRENT_DATE, 25, '{\"attritionRiskPct\":4.1}'::jsonb)")) {
                        ps.setObject(1, intelProjId);
                        ps.setObject(2, DEV_TENANT_ID);
                        ps.setString(3, testPeriod);
                        ps.executeUpdate();
                    }
                    return null;
                }
            });

            // 1. US-011..014 & US-047: Live R27 sync refresh + HRM-09 graceful UNAVAILABLE + HRM-01 variance drift
            Map<String, Object> syncReq = new LinkedHashMap<String, Object>();
            syncReq.put("runType", "MANUAL");
            syncReq.put("snapshotHeadcount", Integer.valueOf(48)); // vs HRM-01 live 50 -> variance -2 -> drift alert
            Map<String, Object> syncRes = integ.triggerSyncRefresh(r17, syncReq, "idem-sync-" + suffix);
            assertEquals("DEGRADED", syncRes.get("status"));
            assertEquals(Integer.valueOf(-2), syncRes.get("reconciliationVariance"));
            assertEquals(Boolean.TRUE, syncRes.get("driftAlertEmitted"));
            Map<String, Object> srcMap = (Map<String, Object>) syncRes.get("sourceStatus");
            assertEquals("SUCCESS", srcMap.get("HRM-01"));
            assertEquals("UNAVAILABLE", srcMap.get("HRM-09"));

            Map<String, Object> runs = integ.listSyncRuns(r17);
            assertTrue(((Number) runs.get("total")).intValue() >= 1);

            // 2. US-046: Historical backfill preserving as-of department attribution across transfer date
            LocalDate transferDate = LocalDate.of(2026, 6, 1);
            Map<String, Object> recBefore = new LinkedHashMap<String, Object>();
            recBefore.put("employeeId", testEmpId.toString());
            recBefore.put("asOfDate", "2026-05-15");
            recBefore.put("transferEffectiveDate", transferDate.toString());
            recBefore.put("priorDepartmentId", DEPT_OLD.toString());
            recBefore.put("newDepartmentId", DEPT_NEW.toString());

            Map<String, Object> recAfter = new LinkedHashMap<String, Object>();
            recAfter.put("employeeId", testEmpId.toString());
            recAfter.put("asOfDate", "2026-06-15");
            recAfter.put("transferEffectiveDate", transferDate.toString());
            recAfter.put("priorDepartmentId", DEPT_OLD.toString());
            recAfter.put("newDepartmentId", DEPT_NEW.toString());

            Map<String, Object> bfBody = new LinkedHashMap<String, Object>();
            bfBody.put("fromPeriod", "AY-2025-26");
            bfBody.put("toPeriod", "AY-2026-27");
            bfBody.put("records", Arrays.asList(recBefore, recAfter));
            Map<String, Object> bfRes = integ.triggerHistoricalBackfill(r17, Collections.<String, String>emptyMap(), bfBody);
            assertEquals(Integer.valueOf(2), bfRes.get("recordsProcessed"));

            // Verify exact as-of department attribution in service-only workforce_snapshots
            final String token = Hrm08SecurityMasker.deriveSubjectToken(DEV_TENANT_ID, testEmpId);
            db.withTenantTransaction(svcCtx, new Hrm08Database.SqlWork<Void>() {
                @Override
                public Void apply(Connection conn) throws SQLException {
                    try (PreparedStatement ps = conn.prepareStatement(
                            "SELECT as_of_date, department_id FROM hrm.analytics_workforce_snapshots " +
                            "WHERE tenant_id = ? AND subject_token = ? ORDER BY as_of_date ASC")) {
                        ps.setObject(1, DEV_TENANT_ID);
                        ps.setString(2, token);
                        try (ResultSet rs = ps.executeQuery()) {
                            assertTrue(rs.next());
                            assertEquals(DEPT_OLD, rs.getObject("department_id"));
                            assertTrue(rs.next());
                            assertEquals(DEPT_NEW, rs.getObject("department_id"));
                        }
                    }
                    return null;
                }
            });

            // 3. US-026: Live STM-06 export upload & signed download URL (LIVE_STM06) + outbox event
            Map<String, Object> expReq = new LinkedHashMap<String, Object>();
            expReq.put("templateCode", "OPERATIONAL_WORKFORCE_KPI");
            expReq.put("sensitivityTier", "A1");
            expReq.put("outputFormat", "CSV");
            Map<String, Object> expJob = wf.createExportJob(r17, expReq, "idem-g5-exp-" + suffix);
            assertEquals("COMPLETED", expJob.get("status"));
            assertEquals(stm06DocId.toString(), expJob.get("stm06DocumentId"));

            Map<String, Object> dlRes = wf.downloadExportJob(r17, (String) expJob.get("exportId"), null);
            assertEquals("LIVE_STM06", dlRes.get("stm06Mode"));
            assertTrue(String.valueOf(dlRes.get("downloadUrl")).contains(stm06DocId.toString()));

            // 4. US-027: Link-only scheduled reports (A4 purpose+SoD guard, per-run recipient role re-check, 0 attachments)
            Map<String, Object> badA4Sched = new LinkedHashMap<String, Object>();
            badA4Sched.put("name", "Bad A4 Schedule");
            badA4Sched.put("reportCode", "STATUTORY_AISHE_FACULTY");
            badA4Sched.put("cronExpression", "0 6 * * 1");
            badA4Sched.put("purposeCode", "STATUTORY_AISHE");
            badA4Sched.put("secondApproverId", R17_USER.toString()); // self-approval forbidden
            assertApiError(403, "SOD_VIOLATION", () -> {
                try { integ.createOrUpdateSchedule(r17, null, badA4Sched); }
                catch (SQLException e) { throw new RuntimeException(e); }
            });

            Map<String, Object> okSched = new LinkedHashMap<String, Object>();
            okSched.put("name", "Weekly KPI Link Digest " + suffix);
            okSched.put("reportCode", "OPERATIONAL_WORKFORCE_KPI");
            okSched.put("cronExpression", "0 7 * * 1");
            okSched.put("outputFormat", "PDF");
            okSched.put("recipientUserIds", Arrays.asList(R05_USER.toString(), "99999999-9999-4999-8999-000000000999"));
            Map<String, Object> createdSched = integ.createOrUpdateSchedule(r17, null, okSched);
            createdScheduleId = (String) createdSched.get("scheduleId");
            assertEquals("LINK_ONLY", createdSched.get("deliveryMode"));
            assertEquals(Boolean.FALSE, createdSched.get("attachmentsAllowed"));

            System.setProperty("hrm08.allowTestRoleOverrides", "true");
            Map<String, Object> roleOverrides = new LinkedHashMap<String, Object>();
            roleOverrides.put(R05_USER.toString(), "PRINCIPAL");
            roleOverrides.put("99999999-9999-4999-8999-000000000999", "AUDITOR"); // revoked/ineligible
            Map<String, Object> runRes = integ.executeScheduledRun(r17, createdScheduleId,
                    Collections.<String, Object>singletonMap("recipientRoles", roleOverrides));
            System.clearProperty("hrm08.allowTestRoleOverrides");
            assertEquals("COMPLETED", runRes.get("status"));
            assertEquals(Integer.valueOf(0), runRes.get("attachmentsCount"));
            assertEquals(1, ((List<?>) runRes.get("eligibleRecipients")).size());
            assertEquals(1, ((List<?>) runRes.get("deniedRecipients")).size());

            // 5. US-029 & US-030: Per-client R27 INTELLIGENCE vs CADM_06 isolation (IADM_06 denied)
            Map<String, Object> intelFeed = integ.getIntelligenceProjections(r27Intel,
                    Collections.singletonMap("period", testPeriod));
            assertEquals("INTELLIGENCE", intelFeed.get("clientScope"));
            assertEquals(Boolean.FALSE, intelFeed.get("piiIncluded"));
            assertEquals(Integer.valueOf(1), intelFeed.get("total"));

            // CADM_06 cannot read INTELLIGENCE feed
            assertApiError(403, "TIER_VIOLATION", () -> {
                try { integ.getIntelligenceProjections(r27Cadm, Collections.<String, String>emptyMap()); }
                catch (SQLException e) { throw new RuntimeException(e); }
            });
            // INTELLIGENCE cannot read CADM_06 feed
            assertApiError(403, "TIER_VIOLATION", () -> {
                try { integ.getInstitutionalReportingStaffingSummary(r27Intel, Collections.<String, String>emptyMap()); }
                catch (SQLException e) { throw new RuntimeException(e); }
            });
            // IADM_06 permanently excluded
            assertApiError(403, "TIER_VIOLATION", () -> {
                try { integ.getInstitutionalReportingStaffingSummary(r27Iadm, Collections.<String, String>emptyMap()); }
                catch (SQLException e) { throw new RuntimeException(e); }
            });
            // CADM_06 succeeds on A1 staffing summary
            Map<String, Object> cadmFeed = integ.getInstitutionalReportingStaffingSummary(r27Cadm, Collections.<String, String>emptyMap());
            assertEquals("A1", cadmFeed.get("sensitivityTier"));

            // 6. US-031: Shared sys.outbox_events per-client R27 pending & ack relay
            Map<String, Object> intelOutbox = integ.pollOutboxPending(r27Intel, 20);
            List<Map<String, Object>> intelEvts = (List<Map<String, Object>>) intelOutbox.get("items");
            assertTrue("Expected WorkforceSnapshotRefreshed in INTELLIGENCE outbox", intelEvts.size() >= 1);
            String evtId = (String) intelEvts.get(0).get("eventId");

            // CADM_06 cannot ack INTELLIGENCE's outbox event
            assertApiError(404, "HRM08_OUTBOX_EVENT_NOT_FOUND", () -> {
                try { integ.ackOutboxEvent(r27Cadm, evtId); }
                catch (SQLException e) { throw new RuntimeException(e); }
            });
            // INTELLIGENCE acks its own event -> DISPATCHED
            Map<String, Object> acked = integ.ackOutboxEvent(r27Intel, evtId);
            assertEquals("DISPATCHED", acked.get("status"));
        } finally {
            final String schedIdToClean = createdScheduleId;
            try {
                db.withTenantTransaction(svcCtx, new Hrm08Database.SqlWork<Void>() {
                    @Override
                    public Void apply(Connection conn) throws SQLException {
                        try (PreparedStatement ps = conn.prepareStatement(
                                "DELETE FROM hrm.analytics_intelligence_projections WHERE id = ? AND tenant_id = ?")) {
                            ps.setObject(1, intelProjId);
                            ps.setObject(2, DEV_TENANT_ID);
                            ps.executeUpdate();
                        }
                        try (PreparedStatement ps = conn.prepareStatement(
                                "DELETE FROM hrm.analytics_workforce_snapshots WHERE tenant_id = ? AND subject_token = ?")) {
                            ps.setObject(1, DEV_TENANT_ID);
                            ps.setString(2, Hrm08SecurityMasker.deriveSubjectToken(DEV_TENANT_ID, testEmpId));
                            ps.executeUpdate();
                        }
                        if (schedIdToClean != null) {
                            try (PreparedStatement ps = conn.prepareStatement(
                                    "DELETE FROM hrm.analytics_scheduled_reports WHERE id = ? AND tenant_id = ?")) {
                                ps.setObject(1, UUID.fromString(schedIdToClean));
                                ps.setObject(2, DEV_TENANT_ID);
                                ps.executeUpdate();
                            }
                        }
                        return null;
                    }
                });
            } catch (Exception ignored) {}
            mockUpstream.stop(0);
            server.stop();
            if (prevHmac == null) System.clearProperty("CAMPX_GATEWAY_HMAC_SECRET");
            else System.setProperty("CAMPX_GATEWAY_HMAC_SECRET", prevHmac);
        }
    }

    private static void writeJson(HttpExchange exchange, int status, String json) throws IOException {
        byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
        exchange.sendResponseHeaders(status, bytes.length);
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(bytes);
        }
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
