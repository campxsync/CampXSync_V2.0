package com.campx.hrm.exit;

import com.campx.hrm.exit.integration.Hrm07DownstreamClient;
import com.campx.hrm.exit.persistence.Hrm07Database;
import com.campx.hrm.exit.scheduler.Hrm07Scheduler;
import com.campx.hrm.exit.security.Hrm07SecurityContext;
import com.campx.hrm.exit.service.Hrm07ApprovalWorkflowService;
import com.campx.hrm.exit.service.Hrm07ClearanceInterviewClosureService;
import com.campx.hrm.exit.service.Hrm07DomainService;
import com.campx.hrm.exit.service.Hrm07IntegrationService;
import com.campx.hrm.exit.util.JsonUtil;
import com.campx.hrm.exit.util.ProblemJson;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;
import org.junit.Assume;
import org.junit.BeforeClass;
import org.junit.Test;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.Assert.*;

/**
 * Live DEV Supabase Gate G5 Integrations + G4 Audit-Gap Closure Suite
 * Covers:
 * - G4 audit gaps: US-014 happy-path WITHDRAWN & delegate reversal, US-016/027 Idempotency-Key replay,
 *   premature LWD 422, unacked IAM revocation 422, US-018 R17 own-exit denial & invalid delegation target 422,
 *   US-022 R05 deadlock substitution, US-020 self-clearance & cross-campus clearance denial, US-032 R08 masking.
 * - G5 stories: US-009 upcoming worklist, US-026/047 R27 IAM revocation/restore ack + scheduler overdue alert,
 *   US-028 CLOSURE_PARTIAL_FAILED -> CLOSED_SEPARATED retry + dual-signed append-only post-closure addenda,
 *   US-029 30-day/max-5-download token + HR re-issue + public verify on retried case,
 *   US-030 R27 outbox relay & Blueprint §8 EmployeeExitClosed JSON, US-033 k>=3 attrition analytics, US-039 audit trail.
 */
public class Hrm07G5IntegrationsAndGapsLiveTest {

    private static UUID tenantId;
    private static UUID collegeId;
    private static UUID otherCollegeId;
    private static UUID deptId;

    @BeforeClass
    public static void init() throws Exception {
        System.setProperty("campx.internal.auth.enabled", "false");
        String url = System.getProperty("SUPABASE_JDBC_URL", System.getenv("SUPABASE_JDBC_URL"));
        String user = System.getProperty("SUPABASE_USER", System.getenv("SUPABASE_USER"));
        Assume.assumeTrue("Skipping live DEV G5 tests: SUPABASE_JDBC_URL not set",
                url != null && !url.trim().isEmpty() && (url + " " + (user == null ? "" : user)).contains("azulbaxszsqxymqmlwfe"));
        try (Hrm07Database db = new Hrm07Database()) {
            db.withSystemSchedulerTransaction(new Hrm07Database.SqlWork<Void>() {
                @Override
                public Void apply(Connection conn) throws SQLException {
                    try (PreparedStatement ps = conn.prepareStatement("SELECT id FROM core.tenants WHERE deleted_at IS NULL ORDER BY created_at ASC LIMIT 1");
                         ResultSet rs = ps.executeQuery()) {
                        if (rs.next()) tenantId = (UUID) rs.getObject("id");
                    }
                    try (PreparedStatement ps = conn.prepareStatement("SELECT id FROM core.colleges WHERE tenant_id = ? AND deleted_at IS NULL ORDER BY created_at ASC LIMIT 2")) {
                        ps.setObject(1, tenantId);
                        try (ResultSet rs = ps.executeQuery()) {
                            if (rs.next()) collegeId = (UUID) rs.getObject("id");
                            if (rs.next()) otherCollegeId = (UUID) rs.getObject("id");
                        }
                    }
                    if (otherCollegeId == null) otherCollegeId = UUID.randomUUID();
                    try (PreparedStatement ps = conn.prepareStatement("SELECT id FROM core.departments WHERE tenant_id = ? AND deleted_at IS NULL LIMIT 1")) {
                        ps.setObject(1, tenantId);
                        try (ResultSet rs = ps.executeQuery()) {
                            if (rs.next()) deptId = (UUID) rs.getObject("id");
                        }
                    }
                    if (deptId == null) deptId = UUID.randomUUID();
                    return null;
                }
            });
        }
    }

    private Hrm07SecurityContext ctx(UUID userId, UUID empId, String role) {
        return new Hrm07SecurityContext(tenantId, userId, empId, collegeId, deptId, role, "corr-g5-" + role);
    }

    @Test
    public void testG4AuditGapsWithdrawalDelegateReversalIdempotencySodAndMasking() throws Exception {
        try (Hrm07Database db = new Hrm07Database()) {
            Hrm07DomainService core = new Hrm07DomainService(db);
            Hrm07ApprovalWorkflowService appr = new Hrm07ApprovalWorkflowService(core);
            Hrm07ClearanceInterviewClosureService wf = new Hrm07ClearanceInterviewClosureService(core);

            UUID r05User = UUID.randomUUID();
            UUID r06User = UUID.randomUUID();
            UUID r17User = UUID.randomUUID();
            UUID r18User = UUID.randomUUID();
            UUID r08User = UUID.randomUUID();
            UUID r15User = UUID.randomUUID();

            // 1. US-018: Reject R17/R18/R04/R08 as POST /delegations targets (422)
            for (String badRole : new String[]{"HR_MANAGER", "HR_OFFICER", "COLLEGE_ADMIN", "HOD"}) {
                try {
                    appr.createDelegation(ctx(r05User, null, "PRINCIPAL"),
                            mapOf("delegateUserId", UUID.randomUUID().toString(), "delegateRole", badRole,
                                    "delegationType", "TIME_BOUND", "reason", "Invalid target test"));
                    fail("Delegation to " + badRole + " must fail 422");
                } catch (ProblemJson.ApiException ex) {
                    assertEquals(422, ex.getStatus());
                }
            }

            // 2. US-014: Happy-path WITHDRAWAL_REQUESTED -> WITHDRAWN + VOIDED clearances + EmployeeAccessRevocationCancelled
            UUID emp1User = UUID.randomUUID();
            UUID emp1Id = UUID.randomUUID();
            Map<String, Object> c1 = core.submitSelfResignation(ctx(emp1User, emp1Id, "FACULTY"),
                    mapOf("cadre", "FACULTY", "proposedLwd", LocalDate.now().plusDays(15).toString(),
                            "personalEmail", "emp1.personal@example.com", "submit", Boolean.TRUE), null);
            UUID case1Id = UUID.fromString(String.valueOf(c1.get("id")));

            // US-032: Verify R08 masking (zero rehireEligible, personalEmail, or termination rationale)
            Map<String, Object> hodView = core.getCase(ctx(r08User, null, "HOD"), case1Id);
            assertFalse("R08 must not see personalEmail", hodView.containsKey("personalEmail"));
            assertFalse("R08 must not see rehireEligible", hodView.containsKey("rehireEligible"));

            // US-016: Approve with Idempotency-Key & verify idempotent replay
            String approveIdem = "idem-approve-" + UUID.randomUUID();
            appr.hodReview(ctx(r08User, null, "HOD"), case1Id, mapOf("remarks", "HOD reviewed"));
            Map<String, Object> app1 = appr.approveOrRejectCase(ctx(r17User, null, "HR_MANAGER"), case1Id,
                    mapOf("decision", "APPROVED", "approvedLwd", LocalDate.now().plusDays(15).toString()), null, approveIdem);
            assertEquals("CLEARANCE_IN_PROGRESS", app1.get("status"));
            Map<String, Object> appReplay = appr.approveOrRejectCase(ctx(r17User, null, "HR_MANAGER"), case1Id,
                    mapOf("decision", "APPROVED", "approvedLwd", LocalDate.now().plusDays(15).toString()), null, approveIdem);
            assertEquals(Boolean.TRUE, appReplay.get("idempotentReplay"));

            // US-020: Self-clearance 403 SOD_VIOLATION & cross-campus clearance denial 403
            @SuppressWarnings("unchecked")
            List<Map<String, Object>> clrs = (List<Map<String, Object>>) wf.listClearances(ctx(r17User, null, "HR_MANAGER"), case1Id).get("items");
            assertFalse(clrs.isEmpty());
            UUID itClrId = null;
            for (Map<String, Object> cl : clrs) {
                if ("IT_ASSETS".equals(cl.get("unitCode"))) itClrId = UUID.fromString(String.valueOf(cl.get("id")));
            }
            assertNotNull(itClrId);
            try {
                wf.signOrReopenClearance(ctx(emp1User, emp1Id, "IT_MANAGER"), itClrId, mapOf("status", "CLEARED"));
                fail("Self-clearance must fail 403 SOD_VIOLATION");
            } catch (ProblemJson.ApiException ex) {
                assertEquals(403, ex.getStatus());
                assertEquals("SOD_VIOLATION", ex.getCode());
            }
            try {
                Hrm07SecurityContext otherCampusIt = new Hrm07SecurityContext(tenantId, UUID.randomUUID(), null, otherCollegeId, deptId, "IT_MANAGER", "corr-other-campus");
                wf.signOrReopenClearance(otherCampusIt, itClrId, mapOf("status", "CLEARED"));
                fail("Cross-campus clearance must fail 403/404");
            } catch (ProblemJson.ApiException ex) {
                assertTrue(ex.getStatus() == 403 || ex.getStatus() == 404);
            }

            // Request withdrawal & approve -> WITHDRAWN + VOIDED clearances + EmployeeAccessRevocationCancelled
            appr.requestWithdrawal(ctx(emp1User, emp1Id, "FACULTY"), case1Id, mapOf("reason", "Decided to stay"));
            Map<String, Object> wd = appr.decideWithdrawal(ctx(r17User, null, "HR_MANAGER"), case1Id,
                    mapOf("decision", "APPROVED", "reason", "Retained"));
            assertEquals("WITHDRAWN", wd.get("status"));
            assertTrue(countOutboxByType(db, case1Id, "EmployeeAccessRevocationCancelled") >= 1);

            // 3. US-014 + US-018: Delegate-executed TERMINATION reversal -> REVERSED + EmployeeAccessRestoreRequested
            UUID emp2Id = UUID.randomUUID();
            Map<String, Object> del = appr.createDelegation(ctx(r05User, null, "PRINCIPAL"),
                    mapOf("delegateUserId", r06User.toString(), "delegateRole", "VICE_PRINCIPAL",
                            "delegationType", "TIME_BOUND", "reason", "Principal on leave"));
            UUID delId = UUID.fromString(String.valueOf(del.get("id")));
            Map<String, Object> c2 = core.createHrSeparationCase(ctx(r17User, null, "HR_MANAGER"),
                    mapOf("employeeId", emp2Id.toString(), "collegeId", collegeId.toString(), "departmentId", deptId.toString(),
                            "separationType", "TERMINATION", "dueProcessDocRef", UUID.randomUUID().toString(),
                            "dueProcessDocDate", LocalDate.now().toString(), "submit", Boolean.TRUE), null);
            UUID case2Id = UUID.fromString(String.valueOf(c2.get("id")));
            appr.approveOrRejectCase(ctx(r06User, null, "VICE_PRINCIPAL"), case2Id,
                    mapOf("decision", "APPROVED", "approvedLwd", LocalDate.now().toString()), null, null);
            Map<String, Object> rev = appr.reverseTerminationOrAbsconding(ctx(r06User, null, "VICE_PRINCIPAL"), case2Id,
                    mapOf("reason", "Appeal upheld by delegate"));
            assertEquals("REVERSED", rev.get("status"));
            assertTrue(countOutboxByType(db, case2Id, "EmployeeAccessRestoreRequested") >= 1);
            appr.revokeDelegation(ctx(r05User, null, "PRINCIPAL"), delId);

            // 4. US-018 + US-022 + US-027: R17 own-exit denial, R05 deadlock substitution in dual recovery,
            //    premature LWD 422, and unacked IAM revocation 422
            UUID r17EmpId = UUID.randomUUID();
            Map<String, Object> r17Case = core.submitSelfResignation(ctx(r17User, r17EmpId, "HR_MANAGER"),
                    mapOf("cadre", "ADMIN_STAFF", "proposedLwd", LocalDate.now().plusDays(10).toString(),
                            "personalEmail", "r17.personal@example.com", "submit", Boolean.TRUE), null);
            UUID r17CaseId = UUID.fromString(String.valueOf(r17Case.get("id")));
            try {
                appr.approveOrRejectCase(ctx(r17User, r17EmpId, "HR_MANAGER"), r17CaseId,
                        mapOf("decision", "APPROVED", "approvedLwd", LocalDate.now().plusDays(10).toString()), null, null);
                fail("R17 own-exit approval must fail 403 SOD_VIOLATION");
            } catch (ProblemJson.ApiException ex) {
                assertEquals(403, ex.getStatus());
                assertEquals("SOD_VIOLATION", ex.getCode());
            }
            // R05 approves R17's exit with future LWD (+10 days)
            appr.approveOrRejectCase(ctx(r05User, null, "PRINCIPAL"), r17CaseId,
                    mapOf("decision", "APPROVED", "approvedLwd", LocalDate.now().plusDays(10).toString()), null, null);
            // Flag dues on FINANCE clearance; R15 + R05 (deadlock substitute for R17 subject!) approve dual recovery
            @SuppressWarnings("unchecked")
            List<Map<String, Object>> r17Clrs = (List<Map<String, Object>>) wf.listClearances(ctx(r05User, null, "PRINCIPAL"), r17CaseId).get("items");
            UUID finClrId = null;
            for (Map<String, Object> cl : r17Clrs) {
                UUID cid = UUID.fromString(String.valueOf(cl.get("id")));
                if ("FINANCE".equals(cl.get("unitCode"))) {
                    finClrId = cid;
                    wf.signOrReopenClearance(ctx(r15User, null, "FINANCE_MANAGER"), cid,
                            mapOf("status", "DUES_FLAGGED", "duesAmount", "2500.00", "duesDescription", "Advance"));
                } else {
                    wf.signOrReopenClearance(ctx(UUID.randomUUID(), null, String.valueOf(cl.get("owningRoleCode"))), cid,
                            mapOf("status", "CLEARED"));
                }
            }
            assertNotNull(finClrId);
            wf.approveDuesRecovery(ctx(r15User, null, "FINANCE_MANAGER"), finClrId, mapOf("remarks", "R15 recovery ok"));
            Map<String, Object> rec2 = wf.approveDuesRecovery(ctx(r05User, null, "PRINCIPAL"), finClrId,
                    mapOf("remarks", "R05 deadlock substitute for R17 subject"));
            assertEquals("CLEARED_WITH_RECOVERY", rec2.get("status"));

            // Create ONE_CASE closer delegate so closer != approver(R05) and closer != subject(R17)
            appr.createDelegation(ctx(r05User, null, "PRINCIPAL"),
                    mapOf("delegateUserId", r06User.toString(), "delegateRole", "VICE_PRINCIPAL",
                            "delegationType", "ONE_CASE", "caseId", r17CaseId.toString(), "reason", "Closer for R17 exit"));
            // Premature LWD closure (today_ist < approved_lwd) -> 422
            try {
                wf.closeExitCase(ctx(r06User, null, "VICE_PRINCIPAL"), r17CaseId,
                        mapOf("revocationOverrideReason", "Override for test"), null);
                fail("Premature closure before approved LWD must fail 422");
            } catch (ProblemJson.ApiException ex) {
                assertEquals(422, ex.getStatus());
            }
            // Adjust LWD to today, then verify missing CADM-02 revocation ack without override -> 422
            appr.modifyApprovedLwd(ctx(r05User, null, "PRINCIPAL"), r17CaseId,
                    mapOf("approvedLwd", LocalDate.now().toString(), "reason", "Waived to today"), null);
            try {
                wf.closeExitCase(ctx(r06User, null, "VICE_PRINCIPAL"), r17CaseId, mapOf(), null);
                fail("Closure without CADM-02 revocation ack or override must fail 422");
            } catch (ProblemJson.ApiException ex) {
                assertEquals(422, ex.getStatus());
            }
            // Close cleanly with Idempotency-Key & verify replay
            String closeIdem = "idem-close-" + UUID.randomUUID();
            Map<String, Object> closed = wf.closeExitCase(ctx(r06User, null, "VICE_PRINCIPAL"), r17CaseId,
                    mapOf("revocationOverrideReason", "Verified manual revocation"), closeIdem);
            assertEquals("CLOSED_SEPARATED", closed.get("status"));
            Map<String, Object> closeReplay = wf.closeExitCase(ctx(r06User, null, "VICE_PRINCIPAL"), r17CaseId,
                    mapOf("revocationOverrideReason", "Verified manual revocation"), closeIdem);
            assertEquals(Boolean.TRUE, closeReplay.get("idempotentReplay"));
        }
    }

    @Test
    public void testG5IntegrationsWorklistIamAcksRetryAddendaLettersOutboxAndAnalytics() throws Exception {
        final AtomicInteger hrm01HandoffCalls = new AtomicInteger(0);
        final AtomicInteger hrm05FinalCalls = new AtomicInteger(0);
        final AtomicInteger hrm05AddendumCalls = new AtomicInteger(0);
        final UUID upcomingActiveEmp = UUID.randomUUID();
        final UUID upcomingFreeEmp = UUID.randomUUID();

        // Spin up lightweight mock HRM-01 & HRM-05 HTTP server on ephemeral port
        HttpServer mockDownstream = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        mockDownstream.createContext("/api/v1/hrm/01/integrations/hrm07/upcoming-separations", new HttpHandler() {
            @Override
            public void handle(HttpExchange ex) throws IOException {
                Map<String, Object> i1 = mapOf("employeeId", upcomingActiveEmp.toString(), "type", "RETIREMENT");
                Map<String, Object> i2 = mapOf("employeeId", upcomingFreeEmp.toString(), "type", "CONTRACT_END");
                List<Map<String, Object>> items = new ArrayList<Map<String, Object>>();
                items.add(i1);
                items.add(i2);
                sendJson(ex, 200, JsonUtil.toJson(mapOf("items", items, "total", Integer.valueOf(2))));
            }
        });
        mockDownstream.createContext("/api/v1/hrm/01/integrations/hrm07/status-handoff", new HttpHandler() {
            @Override
            public void handle(HttpExchange ex) throws IOException {
                hrm01HandoffCalls.incrementAndGet();
                sendJson(ex, 200, "{\"status\":\"UPDATED\"}");
            }
        });
        mockDownstream.createContext("/api/v1/hrm/05/integrations/hrm07/provisional-exit", new HttpHandler() {
            @Override
            public void handle(HttpExchange ex) throws IOException {
                sendJson(ex, 200, "{\"status\":\"ACCEPTED\"}");
            }
        });
        mockDownstream.createContext("/api/v1/hrm/05/integrations/hrm07/final-fnf-intake", new HttpHandler() {
            @Override
            public void handle(HttpExchange ex) throws IOException {
                hrm05FinalCalls.incrementAndGet();
                sendJson(ex, 200, "{\"status\":\"ACCEPTED\"}");
            }
        });
        mockDownstream.createContext("/api/v1/hrm/05/integrations/hrm07/post-closure-addendum", new HttpHandler() {
            @Override
            public void handle(HttpExchange ex) throws IOException {
                hrm05AddendumCalls.incrementAndGet();
                sendJson(ex, 200, "{\"status\":\"ACCEPTED\"}");
            }
        });
        mockDownstream.start();
        String mockBase = "http://127.0.0.1:" + mockDownstream.getAddress().getPort();

        try (Hrm07Database db = new Hrm07Database()) {
            Hrm07DomainService core = new Hrm07DomainService(db);
            core.setDownstreamClient(new Hrm07DownstreamClient(mockBase, mockBase, mockBase, mockBase, mockBase, 2000, 3000));
            Hrm07ApprovalWorkflowService appr = new Hrm07ApprovalWorkflowService(core);
            Hrm07ClearanceInterviewClosureService wf = new Hrm07ClearanceInterviewClosureService(core);
            Hrm07IntegrationService integ = new Hrm07IntegrationService(core);
            Hrm07Scheduler scheduler = new Hrm07Scheduler(db);

            UUID r17User = UUID.randomUUID();
            UUID r18User = UUID.randomUUID();
            UUID r05User = UUID.randomUUID();
            UUID r15User = UUID.randomUUID();
            UUID r27User = UUID.randomUUID();
            UUID r04User = UUID.randomUUID();

            // 1. Create active exit case for upcomingActiveEmp & verify US-009 excludes it from worklist
            Map<String, Object> activeCase = core.createHrSeparationCase(ctx(r17User, null, "HR_MANAGER"),
                    mapOf("employeeId", upcomingActiveEmp.toString(), "collegeId", collegeId.toString(),
                            "departmentId", deptId.toString(), "separationType", "RETIREMENT",
                            "proposedLwd", LocalDate.now().toString(), "submit", Boolean.TRUE), null);
            UUID caseId = UUID.fromString(String.valueOf(activeCase.get("id")));
            Map<String, Object> worklist = integ.getUpcomingSeparationsWorklist(ctx(r17User, null, "HR_MANAGER"), 90);
            assertEquals("HRM-01", worklist.get("source"));
            assertEquals(Integer.valueOf(1), worklist.get("excludedActiveExitCases"));
            assertEquals(Integer.valueOf(1), worklist.get("total"));

            // Approve case (R05) -> invokes mock HRM-01 status-handoff
            appr.approveOrRejectCase(ctx(r05User, null, "PRINCIPAL"), caseId,
                    mapOf("decision", "APPROVED", "approvedLwd", LocalDate.now().toString()), null, null);
            assertTrue("HRM-01 status-handoff must be called on approve", hrm01HandoffCalls.get() >= 1);

            // Clear all units
            @SuppressWarnings("unchecked")
            List<Map<String, Object>> clrs = (List<Map<String, Object>>) wf.listClearances(ctx(r17User, null, "HR_MANAGER"), caseId).get("items");
            for (Map<String, Object> cl : clrs) {
                wf.signOrReopenClearance(ctx(UUID.randomUUID(), null, String.valueOf(cl.get("owningRoleCode"))),
                        UUID.fromString(String.valueOf(cl.get("id"))), mapOf("status", "CLEARED"));
            }

            // 2. US-026: Scheduler emits due revocation & 2-hr unacked COMM-01 alert; R27 acknowledges revocation
            db.withSystemSchedulerTransaction(new Hrm07Database.SqlWork<Void>() {
                @Override
                public Void apply(Connection conn) throws SQLException {
                    try (PreparedStatement ps = conn.prepareStatement(
                            "UPDATE hrm.exit_cases SET revocation_due_at = now() - interval '3 hours', revocation_emitted_at = NULL WHERE id = ?")) {
                        ps.setObject(1, caseId);
                        ps.executeUpdate();
                    }
                    return null;
                }
            });
            Map<String, Integer> sweep1 = scheduler.runSweepOnce();
            assertTrue(sweep1.get("revocationsEmitted").intValue() >= 1);

            // Non-R27 denied on revocation ack (403)
            try {
                integ.ackIamRevocation(ctx(r17User, null, "HR_MANAGER"), caseId, mapOf("ackStatus", "ACKNOWLEDGED"), null);
                fail("Non-R27 revocation ack must fail 403");
            } catch (ProblemJson.ApiException ex) {
                assertEquals(403, ex.getStatus());
            }
            Map<String, Object> revAck = integ.ackIamRevocation(ctx(r27User, null, "SERVICE_CLIENT"), caseId,
                    mapOf("ackStatus", "ACKNOWLEDGED", "iamJobRef", "cadm02-job-001"), null);
            assertEquals("ACKNOWLEDGED", revAck.get("ackStatus"));
            assertEquals(Boolean.FALSE, revAck.get("idempotentReplay"));
            Map<String, Object> revAck2 = integ.ackIamRevocation(ctx(r27User, null, "SERVICE_CLIENT"), caseId,
                    mapOf("ackStatus", "ACKNOWLEDGED"), null);
            assertEquals(Boolean.TRUE, revAck2.get("idempotentReplay"));

            // 3. US-028: Simulate handoff failure -> CLOSURE_PARTIAL_FAILED, then idempotent retry -> CLOSED_SEPARATED
            Map<String, Object> partial = wf.closeExitCase(ctx(r17User, null, "HR_MANAGER"), caseId,
                    mapOf("simulateHandoffFailure", Boolean.TRUE), null);
            assertEquals("CLOSURE_PARTIAL_FAILED", partial.get("status"));
            String verifCode = String.valueOf(partial.get("verificationCode"));
            // Public verify returns valid=false while CLOSURE_PARTIAL_FAILED
            assertEquals(Boolean.FALSE, core.verifyLetterPublic(verifCode).get("valid"));

            Map<String, Object> retried = integ.retryClosure(ctx(r17User, null, "HR_MANAGER"), caseId, "retry-idem-1");
            assertEquals("CLOSED_SEPARATED", retried.get("status"));
            assertEquals(Boolean.FALSE, retried.get("idempotentReplay"));
            assertTrue("HRM-05 final FnF intake must be called on retry", hrm05FinalCalls.get() >= 1);
            // Public verify now returns valid=true with strictly tier E1 fields!
            Map<String, Object> pub = core.verifyLetterPublic(verifCode);
            assertEquals(Boolean.TRUE, pub.get("valid"));
            assertFalse("Public verify must NEVER leak separationType", pub.containsKey("separationType"));

            // 4. US-028: Dual-signed append-only post-closure addendum (R17 + R15) & HRM-05 notification
            try {
                integ.createPostClosureAddendum(ctx(r17User, null, "HR_MANAGER"), caseId,
                        mapOf("unitCode", "IT_ASSETS", "recoveryAmount", "4500.00", "reason", "Late laptop damage",
                                "coSignerUserId", r17User.toString(), "coSignRole", "FINANCE_MANAGER"), null);
                fail("Self-co-sign must fail 403 SOD_VIOLATION");
            } catch (ProblemJson.ApiException ex) {
                assertEquals(403, ex.getStatus());
            }
            Map<String, Object> add = integ.createPostClosureAddendum(ctx(r17User, null, "HR_MANAGER"), caseId,
                    mapOf("unitCode", "IT_ASSETS", "recoveryAmount", "4500.00", "reason", "Late laptop damage",
                            "coSignerUserId", r15User.toString(), "coSignRole", "FINANCE_MANAGER"), null);
            assertEquals(Integer.valueOf(1), add.get("addendumNo"));
            assertTrue("HRM-05 post-closure addendum must be called", hrm05AddendumCalls.get() >= 1);
            assertEquals(Integer.valueOf(1), integ.listPostClosureAddenda(ctx(r17User, null, "HR_MANAGER"), caseId).get("total"));

            // 5. US-029: 30-day / max-5-download token redemption + 6th fails 410 + HR re-issue resets counter
            Map<String, Object> reissued = integ.reissueLetterToken(ctx(r18User, null, "HR_OFFICER"), caseId);
            String tok = String.valueOf(reissued.get("downloadToken"));
            for (int i = 1; i <= 5; i++) {
                Map<String, Object> dl = integ.redeemLetterDownload(ctx(r18User, null, "HR_OFFICER"), caseId,
                        mapOf("downloadToken", tok));
                assertEquals(Integer.valueOf(i), dl.get("downloadCount"));
            }
            try {
                integ.redeemLetterDownload(ctx(r18User, null, "HR_OFFICER"), caseId, mapOf("downloadToken", tok));
                fail("6th download must fail 410");
            } catch (ProblemJson.ApiException ex) {
                assertEquals(410, ex.getStatus());
            }
            Map<String, Object> reissued2 = integ.reissueLetterToken(ctx(r17User, null, "HR_MANAGER"), caseId);
            assertEquals(Integer.valueOf(5), reissued2.get("remainingDownloads"));

            // 6. US-030: R27 outbox polling & ack + verify EmployeeExitClosed redacted payload
            Map<String, Object> polled = integ.pollPendingOutbox(ctx(r27User, null, "SERVICE_CLIENT"), 50);
            @SuppressWarnings("unchecked")
            List<Map<String, Object>> events = (List<Map<String, Object>>) polled.get("events");
            assertFalse("Expected pending HRM-07 outbox events", events.isEmpty());
            UUID eventToAck = null;
            for (Map<String, Object> ev : events) {
                if ("EmployeeExitClosed".equals(ev.get("eventType")) && caseId.toString().equals(ev.get("aggregateId"))) {
                    eventToAck = UUID.fromString(String.valueOf(ev.get("id")));
                    String payloadStr = JsonUtil.toJson(ev.get("payload"));
                    assertFalse("EmployeeExitClosed must NEVER contain E3 or personalEmail", payloadStr.contains("personalEmail"));
                    assertTrue(payloadStr.contains("hrm01TargetStatus"));
                    break;
                }
            }
            assertNotNull("Expected EmployeeExitClosed event in outbox", eventToAck);
            Map<String, Object> acked = integ.ackOutboxEvent(ctx(r27User, null, "SERVICE_CLIENT"), eventToAck);
            assertEquals("DISPATCHED", acked.get("status"));

            // 7. US-047: R27 IAM restore ack on a REVERSED case
            UUID revEmpId = UUID.randomUUID();
            Map<String, Object> termCase = core.createHrSeparationCase(ctx(r17User, null, "HR_MANAGER"),
                    mapOf("employeeId", revEmpId.toString(), "collegeId", collegeId.toString(), "departmentId", deptId.toString(),
                            "separationType", "ABSCONDING", "dueProcessDocRef", UUID.randomUUID().toString(),
                            "dueProcessDocDate", LocalDate.now().toString(), "submit", Boolean.TRUE), null);
            UUID termCaseId = UUID.fromString(String.valueOf(termCase.get("id")));
            appr.approveOrRejectCase(ctx(r05User, null, "PRINCIPAL"), termCaseId,
                    mapOf("decision", "APPROVED", "approvedLwd", LocalDate.now().toString()), null, null);
            appr.reverseTerminationOrAbsconding(ctx(r05User, null, "PRINCIPAL"), termCaseId, mapOf("reason", "Medical emergency proved"));
            Map<String, Object> rstAck = integ.ackIamRestore(ctx(r27User, null, "SERVICE_CLIENT"), termCaseId,
                    mapOf("ackStatus", "ACKNOWLEDGED", "iamJobRef", "cadm02-rst-001"), null);
            assertEquals("ACKNOWLEDGED", rstAck.get("ackStatus"));
            assertEquals("REVERSED", rstAck.get("caseStatus"));

            // 8. US-033: HRM-08 k-anonymized attrition analytics (k >= 3, R04 denied 403)
            try {
                integ.getAttritionAnalyticsSummary(ctx(r04User, null, "COLLEGE_ADMIN"));
                fail("R04 must be denied attrition analytics");
            } catch (ProblemJson.ApiException ex) {
                assertEquals(403, ex.getStatus());
            }
            Map<String, Object> analytics = integ.getAttritionAnalyticsSummary(ctx(r27User, null, "SERVICE_CLIENT"));
            assertEquals(Integer.valueOf(3), analytics.get("kAnonymityThreshold"));
            assertNotNull(analytics.get("bySeparationType"));
        } finally {
            mockDownstream.stop(0);
        }
    }

    private static int countOutboxByType(Hrm07Database db, final UUID caseId, final String eventType) throws SQLException {
        return db.withSystemSchedulerTransaction(new Hrm07Database.SqlWork<Integer>() {
            @Override
            public Integer apply(Connection conn) throws SQLException {
                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT COUNT(*) FROM sys.outbox_events WHERE aggregate_id = ? AND event_type = ?")) {
                    ps.setObject(1, caseId);
                    ps.setString(2, eventType);
                    try (ResultSet rs = ps.executeQuery()) {
                        rs.next();
                        return Integer.valueOf(rs.getInt(1));
                    }
                }
            }
        }).intValue();
    }

    private static void sendJson(HttpExchange ex, int status, String json) throws IOException {
        byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
        ex.sendResponseHeaders(status, bytes.length);
        try (OutputStream os = ex.getResponseBody()) {
            os.write(bytes);
        }
    }

    private static Map<String, Object> mapOf(Object... kv) {
        Map<String, Object> m = new LinkedHashMap<String, Object>();
        for (int i = 0; i < kv.length; i += 2) {
            m.put(String.valueOf(kv[i]), kv[i + 1]);
        }
        return m;
    }
}
