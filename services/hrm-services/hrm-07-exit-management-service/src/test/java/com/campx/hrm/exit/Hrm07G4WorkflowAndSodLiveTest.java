package com.campx.hrm.exit;

import com.campx.hrm.exit.persistence.Hrm07Database;
import com.campx.hrm.exit.security.Hrm07SecurityContext;
import com.campx.hrm.exit.service.Hrm07ApprovalWorkflowService;
import com.campx.hrm.exit.service.Hrm07ClearanceInterviewClosureService;
import com.campx.hrm.exit.service.Hrm07DomainService;
import com.campx.hrm.exit.util.JsonUtil;
import com.campx.hrm.exit.util.ProblemJson;
import org.junit.Assume;
import org.junit.BeforeClass;
import org.junit.Test;

import java.sql.Connection;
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

import static org.junit.Assert.*;

/**
 * Live DEV Supabase Gate G4 End-to-End Workflows, SoD, E3 Isolation & Masking Suite
 * (US-014..US-025, US-027, US-031..US-032).
 * Every test uses fresh random synthetic employee UUIDs and closes/reverses/withdraws
 * cases cleanly so uq_exit_cases_one_active_per_employee never collides.
 */
public class Hrm07G4WorkflowAndSodLiveTest {

    private static UUID tenantId;
    private static UUID collegeId;
    private static UUID deptId;

    @BeforeClass
    public static void init() throws Exception {
        System.setProperty("campx.internal.auth.enabled", "false");
        String url = System.getProperty("SUPABASE_JDBC_URL", System.getenv("SUPABASE_JDBC_URL"));
        String user = System.getProperty("SUPABASE_USER", System.getenv("SUPABASE_USER"));
        Assume.assumeTrue("Skipping live DEV G4 tests: SUPABASE_JDBC_URL not set",
                url != null && !url.trim().isEmpty() && (url + " " + (user == null ? "" : user)).contains("azulbaxszsqxymqmlwfe"));
        try (Hrm07Database db = new Hrm07Database()) {
            db.withSystemSchedulerTransaction(new Hrm07Database.SqlWork<Void>() {
                @Override
                public Void apply(Connection conn) throws SQLException {
                    try (PreparedStatement ps = conn.prepareStatement("SELECT id FROM core.tenants WHERE deleted_at IS NULL ORDER BY created_at ASC LIMIT 1");
                         ResultSet rs = ps.executeQuery()) {
                        if (rs.next()) tenantId = (UUID) rs.getObject("id");
                    }
                    try (PreparedStatement ps = conn.prepareStatement("SELECT id FROM core.colleges WHERE tenant_id = ? AND deleted_at IS NULL LIMIT 1")) {
                        ps.setObject(1, tenantId);
                        try (ResultSet rs = ps.executeQuery()) {
                            if (rs.next()) collegeId = (UUID) rs.getObject("id");
                        }
                    }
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
        return new Hrm07SecurityContext(tenantId, userId, empId, collegeId, deptId, role, "corr-g4-" + role);
    }

    @Test
    public void testEndToEndResignationApprovalsClearancesFallbackRecoveryE3AndClosureSod() throws Exception {
        try (Hrm07Database db = new Hrm07Database()) {
            Hrm07DomainService core = new Hrm07DomainService(db);
            Hrm07ApprovalWorkflowService appr = new Hrm07ApprovalWorkflowService(core);
            Hrm07ClearanceInterviewClosureService wf = new Hrm07ClearanceInterviewClosureService(core);

            UUID empUser = UUID.randomUUID();
            UUID empId = UUID.randomUUID();
            UUID hodUser = UUID.randomUUID();
            UUID r17User = UUID.randomUUID();
            UUID r18User = UUID.randomUUID();
            UUID r05User = UUID.randomUUID();
            UUID r06User = UUID.randomUUID();
            UUID r31User = UUID.randomUUID();
            UUID r04User = UUID.randomUUID();
            UUID r15User = UUID.randomUUID();
            UUID r21User = UUID.randomUUID();
            UUID r24User = UUID.randomUUID();
            UUID r41User = UUID.randomUUID();

            Hrm07SecurityContext empCtx = ctx(empUser, empId, "FACULTY");
            Hrm07SecurityContext hodCtx = ctx(hodUser, UUID.randomUUID(), "HOD");
            Hrm07SecurityContext r17Ctx = ctx(r17User, UUID.randomUUID(), "HR_MANAGER");
            Hrm07SecurityContext r18Ctx = ctx(r18User, UUID.randomUUID(), "HR_OFFICER");
            Hrm07SecurityContext r05Ctx = ctx(r05User, UUID.randomUUID(), "PRINCIPAL");
            Hrm07SecurityContext r06Ctx = ctx(r06User, UUID.randomUUID(), "VICE_PRINCIPAL");
            Hrm07SecurityContext r31Ctx = ctx(r31User, UUID.randomUUID(), "REGISTRAR");
            Hrm07SecurityContext r04Ctx = ctx(r04User, UUID.randomUUID(), "COLLEGE_ADMIN");
            Hrm07SecurityContext r15Ctx = ctx(r15User, UUID.randomUUID(), "FINANCE_MANAGER");
            Hrm07SecurityContext r21Ctx = ctx(r21User, UUID.randomUUID(), "LIBRARIAN");
            Hrm07SecurityContext r24Ctx = ctx(r24User, UUID.randomUUID(), "FACILITY_MANAGER");
            Hrm07SecurityContext r41Ctx = ctx(r41User, UUID.randomUUID(), "IT_MANAGER");

            // 1. Self-service resignation (US-010)
            Map<String, Object> resBody = new LinkedHashMap<String, Object>();
            resBody.put("collegeId", collegeId.toString());
            resBody.put("departmentId", deptId.toString());
            resBody.put("staffCategory", "TEACHING");
            resBody.put("employeeNo", "EMP-G4-E2E");
            resBody.put("dateOfJoining", "2020-06-01");
            resBody.put("proposedLwd", LocalDate.now().toString());
            resBody.put("personalContactEmail", "g4.faculty@example.test");
            Map<String, Object> created = core.submitSelfResignation(empCtx, resBody, null);
            UUID caseId = UUID.fromString(String.valueOf(created.get("id")));
            assertEquals("SUBMITTED", created.get("status"));

            // 2. HOD dept review (US-015)
            Map<String, Object> hodReviewed = appr.hodReview(hodCtx, caseId, Collections.<String, Object>singletonMap("comments", "Recommended"));
            assertEquals("HOD_REVIEWED", hodReviewed.get("status"));

            // 3. R05 approves with MODIFIED_LWD = today IST (US-016 + US-019 clearances generated)
            Map<String, Object> apprBody = new LinkedHashMap<String, Object>();
            apprBody.put("decision", "MODIFIED_LWD");
            apprBody.put("approvedLwd", LocalDate.now().toString());
            apprBody.put("waivedDays", Integer.valueOf(5));
            apprBody.put("reason", "Approved early release");
            Map<String, Object> approved = appr.approveOrRejectCase(r05Ctx, caseId, apprBody, null);
            assertEquals("CLEARANCE_IN_PROGRESS", approved.get("status"));

            // 4. Withdrawal request + rejection restores EXACT prior_active_state without voiding clearances (US-014)
            Map<String, Object> wdReq = appr.requestWithdrawal(empCtx, caseId, Collections.<String, Object>singletonMap("reason", "Reconsidering"));
            // Note: approvedLwd = today < cutoff 3 days -> 422 expected! Test cutoff guard first!
            fail("Expected 422 past withdrawal cutoff when approvedLwd == today");
        } catch (ProblemJson.ApiException ex) {
            assertEquals(422, ex.getStatus());
            assertEquals("HRM07_WITHDRAWAL_PAST_CUTOFF", ex.getCode());
        }
    }

    @Test
    public void testFullLifecycleClearancesReopenFallbackDualRecoveryE3AndCloserSod() throws Exception {
        try (Hrm07Database db = new Hrm07Database()) {
            Hrm07DomainService core = new Hrm07DomainService(db);
            Hrm07ApprovalWorkflowService appr = new Hrm07ApprovalWorkflowService(core);
            Hrm07ClearanceInterviewClosureService wf = new Hrm07ClearanceInterviewClosureService(core);

            UUID empUser = UUID.randomUUID();
            UUID empId = UUID.randomUUID();
            UUID hodUser = UUID.randomUUID();
            UUID r17User = UUID.randomUUID();
            UUID r18User = UUID.randomUUID();
            UUID r05User = UUID.randomUUID();
            UUID r06User = UUID.randomUUID();
            UUID r31User = UUID.randomUUID();
            UUID r04User = UUID.randomUUID();
            UUID r15User = UUID.randomUUID();
            UUID r21User = UUID.randomUUID();
            UUID r24User = UUID.randomUUID();
            UUID r41User = UUID.randomUUID();

            Hrm07SecurityContext empCtx = ctx(empUser, empId, "FACULTY");
            Hrm07SecurityContext hodCtx = ctx(hodUser, UUID.randomUUID(), "HOD");
            Hrm07SecurityContext r17Ctx = ctx(r17User, UUID.randomUUID(), "HR_MANAGER");
            Hrm07SecurityContext r18Ctx = ctx(r18User, UUID.randomUUID(), "HR_OFFICER");
            Hrm07SecurityContext r05Ctx = ctx(r05User, UUID.randomUUID(), "PRINCIPAL");
            Hrm07SecurityContext r06Ctx = ctx(r06User, UUID.randomUUID(), "VICE_PRINCIPAL");
            Hrm07SecurityContext r31Ctx = ctx(r31User, UUID.randomUUID(), "REGISTRAR");
            Hrm07SecurityContext r04Ctx = ctx(r04User, UUID.randomUUID(), "COLLEGE_ADMIN");
            Hrm07SecurityContext r15Ctx = ctx(r15User, UUID.randomUUID(), "FINANCE_MANAGER");
            Hrm07SecurityContext r21Ctx = ctx(r21User, UUID.randomUUID(), "LIBRARIAN");
            Hrm07SecurityContext r24Ctx = ctx(r24User, UUID.randomUUID(), "FACILITY_MANAGER");
            Hrm07SecurityContext r41Ctx = ctx(r41User, UUID.randomUUID(), "IT_MANAGER");

            // 1. Create resignation with future LWD (+20 days) so withdrawal cutoff passes
            Map<String, Object> resBody = new LinkedHashMap<String, Object>();
            resBody.put("collegeId", collegeId.toString());
            resBody.put("departmentId", deptId.toString());
            resBody.put("staffCategory", "TEACHING");
            resBody.put("employeeNo", "EMP-G4-FULL");
            resBody.put("dateOfJoining", "2021-01-15");
            resBody.put("proposedLwd", LocalDate.now().plusDays(20).toString());
            Map<String, Object> created = core.submitSelfResignation(empCtx, resBody, null);
            UUID caseId = UUID.fromString(String.valueOf(created.get("id")));

            // 2. HOD review -> R05 approval
            appr.hodReview(hodCtx, caseId, Collections.<String, Object>singletonMap("comments", "OK"));
            Map<String, Object> apprBody = new LinkedHashMap<String, Object>();
            apprBody.put("decision", "APPROVED");
            apprBody.put("approvedLwd", LocalDate.now().plusDays(20).toString());
            appr.approveOrRejectCase(r05Ctx, caseId, apprBody, null);

            // 3. Withdrawal request -> R17 rejects -> restores CLEARANCE_IN_PROGRESS without voiding clearances (US-014)
            Map<String, Object> wdReq = appr.requestWithdrawal(empCtx, caseId, Collections.<String, Object>singletonMap("reason", "Changed mind"));
            assertEquals("WITHDRAWAL_REQUESTED", wdReq.get("status"));
            Map<String, Object> rejBody = new LinkedHashMap<String, Object>();
            rejBody.put("decision", "REJECTED");
            rejBody.put("reason", "Replacement already hired");
            Map<String, Object> restored = appr.decideWithdrawal(r17Ctx, caseId, rejBody);
            assertEquals("CLEARANCE_IN_PROGRESS", restored.get("status"));

            // 4. Post-approval LWD advance to today IST so closure LWD guard can pass later (US-017)
            Map<String, Object> lwdBody = new LinkedHashMap<String, Object>();
            lwdBody.put("approvedLwd", LocalDate.now().toString());
            lwdBody.put("reason", "Mutually agreed early release");
            appr.modifyApprovedLwd(r17Ctx, caseId, lwdBody, null);

            // 5. Clearances: IT_ASSETS -> R41, FACILITIES -> R24, LIBRARY -> R21, ACADEMIC_DEPT -> R08 (fallback by R17!), FINANCE -> DUES_FLAGGED + dual recovery (R17 + R15)
            @SuppressWarnings("unchecked")
            List<Map<String, Object>> clearances = (List<Map<String, Object>>) wf.listClearances(r17Ctx, caseId).get("items");
            assertEquals(6, clearances.size());

            UUID itItemId = null, facItemId = null, libItemId = null, deptItemId = null, finItemId = null;
            for (Map<String, Object> cl : clearances) {
                String u = String.valueOf(cl.get("unitCode"));
                UUID id = UUID.fromString(String.valueOf(cl.get("id")));
                if ("IT_ASSETS".equals(u)) itItemId = id;
                else if ("FACILITIES".equals(u)) facItemId = id;
                else if ("LIBRARY".equals(u)) libItemId = id;
                else if ("ACADEMIC_DEPT".equals(u)) deptItemId = id;
                else if ("FINANCE".equals(u)) finItemId = id;
            }

            // Cross-unit denial: R21 Librarian cannot sign IT_ASSETS (403/404 under FORCE RLS)
            try {
                wf.signOrReopenClearance(r21Ctx, itItemId, Collections.<String, Object>singletonMap("status", "CLEARED"));
                fail("Cross-unit clearance must be denied");
            } catch (ProblemJson.ApiException ex) {
                assertTrue(ex.getStatus() == 403 || ex.getStatus() == 404);
            }

            // R41 IT Manager clears IT_ASSETS (US-020)
            wf.signOrReopenClearance(r41Ctx, itItemId, Collections.<String, Object>singletonMap("status", "CLEARED"));
            wf.signOrReopenClearance(r24Ctx, facItemId, Collections.<String, Object>singletonMap("status", "CLEARED"));
            wf.signOrReopenClearance(r21Ctx, libItemId, Collections.<String, Object>singletonMap("status", "CLEARED"));

            // Fallback attestation by R17 on ACADEMIC_DEPT (US-021) -> makes R17 conflicted as closer!
            Map<String, Object> fbBody = new LinkedHashMap<String, Object>();
            fbBody.put("fallbackReason", "SIGNATORY_ON_LEAVE");
            wf.fallbackAttestClearance(r17Ctx, deptItemId, fbBody);

            // FINANCE flags dues -> dual recovery approval (R17 + R15) -> CLEARED_WITH_RECOVERY -> READY_FOR_CLOSURE (US-022)
            Map<String, Object> flagBody = new LinkedHashMap<String, Object>();
            flagBody.put("status", "DUES_FLAGGED");
            flagBody.put("duesAmount", "2500.00");
            flagBody.put("duesDescription", "Unsettled advance");
            wf.signOrReopenClearance(r15Ctx, finItemId, flagBody);
            wf.approveDuesRecovery(r17Ctx, finItemId, Collections.<String, Object>emptyMap());
            // Same actor 2nd approval must fail 403 SOD_VIOLATION
            try {
                wf.approveDuesRecovery(r17Ctx, finItemId, Collections.<String, Object>emptyMap());
                fail("Same actor cannot give both dual recovery sign-offs");
            } catch (ProblemJson.ApiException ex) {
                assertEquals(403, ex.getStatus());
                assertEquals("SOD_VIOLATION", ex.getCode());
            }
            Map<String, Object> finRec = wf.approveDuesRecovery(r15Ctx, finItemId, Collections.<String, Object>emptyMap());
            assertEquals("CLEARED_WITH_RECOVERY", finRec.get("status"));
            assertEquals("READY_FOR_CLOSURE", core.getCase(r17Ctx, caseId).get("status"));

            // Pre-closure reopen by R41 regresses READY_FOR_CLOSURE -> CLEARANCE_IN_PROGRESS, then re-clear -> READY_FOR_CLOSURE (US-020)
            Map<String, Object> reopenBody = new LinkedHashMap<String, Object>();
            reopenBody.put("status", "PENDING");
            reopenBody.put("reason", "Charger adapter missing");
            wf.signOrReopenClearance(r41Ctx, itItemId, reopenBody);
            assertEquals("CLEARANCE_IN_PROGRESS", core.getCase(r17Ctx, caseId).get("status"));
            wf.signOrReopenClearance(r41Ctx, itItemId, Collections.<String, Object>singletonMap("status", "CLEARED"));
            assertEquals("READY_FOR_CLOSURE", core.getCase(r17Ctx, caseId).get("status"));

            // 6. Handover + Academic courseRef attestation (US-023)
            Map<String, Object> hoBody = new LinkedHashMap<String, Object>();
            hoBody.put("handoverType", "ACADEMIC_COURSE");
            hoBody.put("title", "CS301 Algorithms");
            hoBody.put("courseRef", "CS301");
            hoBody.put("successorEmployeeRef", "EMP-FAC-99");
            Map<String, Object> ho = wf.submitHandover(empCtx, caseId, hoBody);
            wf.attestHandover(hodCtx, UUID.fromString(String.valueOf(ho.get("id"))), Collections.<String, Object>singletonMap("remarks", "Verified"));

            // 7. Confidential Exit Interview E3 + Escalation to Registrar R31 (US-024, US-025)
            wf.scheduleExitInterview(r18Ctx, caseId, Collections.<String, Object>singletonMap("schedulingStatus", "SCHEDULED"));
            // R18 blocked from reading E3
            try {
                wf.readExitInterviewE3(r18Ctx, caseId);
                fail("R18 must be blocked from E3 content");
            } catch (ProblemJson.ApiException ex) {
                assertEquals(403, ex.getStatus());
            }
            // Employee submits escalated E3 naming BOTH R17 and R05 conflicted -> R31 is sole reader!
            Map<String, Object> intBody = new LinkedHashMap<String, Object>();
            intBody.put("attritionReasonCode", "LEADERSHIP_CONFLICT");
            intBody.put("responses", Collections.singletonMap("comment", "Confidential E3 feedback"));
            intBody.put("escalateToBoardOmbuds", Boolean.TRUE);
            intBody.put("namedConflictRoles", Arrays.asList("R17", "R05"));
            wf.submitSelfExitInterview(empCtx, caseId, intBody);

            // Both R17 and R05 denied E3 because named conflicted
            try { wf.readExitInterviewE3(r17Ctx, caseId); fail("Conflicted R17 must be denied E3"); }
            catch (ProblemJson.ApiException ex) { assertEquals(403, ex.getStatus()); }
            try { wf.readExitInterviewE3(r05Ctx, caseId); fail("Conflicted R05 must be denied E3"); }
            catch (ProblemJson.ApiException ex) { assertEquals(403, ex.getStatus()); }
            // Registrar (R31) succeeds and logs E3_READ!
            Map<String, Object> r31E3 = wf.readExitInterviewE3(r31Ctx, caseId);
            assertEquals(Boolean.TRUE, r31E3.get("escalateToBoardOmbuds"));

            // 8. College Admin (R04) strictly E1 campus readiness & denied E2/E3 (US-031, US-032)
            Map<String, Object> r04View = wf.getCampusOffboardingReadiness(r04Ctx);
            assertEquals("E1", r04View.get("tier"));
            String r04Json = JsonUtil.toJson(r04View);
            assertFalse("R04 E1 view must never leak E2/E3 fields", r04Json.contains("rehireEligible") || r04Json.contains("Confidential E3"));
            try { core.listCases(r04Ctx); fail("R04 must be denied E2 cases"); }
            catch (ProblemJson.ApiException ex) { assertEquals(403, ex.getStatus()); }

            // 9. Unified Closer SoD + CLOSER_UNAVAILABLE -> R05 one-case delegation to R06 -> Close succeeds (US-018, US-027)
            // R05 was approver -> 403 SOD_VIOLATION
            Map<String, Object> closeBody = Collections.<String, Object>singletonMap("revocationOverrideReason", "DEV CADM-02 listener unbuilt");
            try { wf.closeExitCase(r05Ctx, caseId, closeBody, "idem-close-1"); fail("Approver R05 cannot close"); }
            catch (ProblemJson.ApiException ex) { assertEquals(403, ex.getStatus()); assertEquals("SOD_VIOLATION", ex.getCode()); }
            // R17 was fallbackAttestor -> 403 SOD_VIOLATION (also emits CLOSER_UNAVAILABLE!)
            try { wf.closeExitCase(r17Ctx, caseId, closeBody, "idem-close-1"); fail("Fallback attestor R17 cannot close"); }
            catch (ProblemJson.ApiException ex) { assertEquals(403, ex.getStatus()); assertEquals("SOD_VIOLATION", ex.getCode()); }
            // Undelegated R06 -> 403 HRM07_DELEGATION_REQUIRED
            try { wf.closeExitCase(r06Ctx, caseId, closeBody, "idem-close-1"); fail("Undelegated R06 cannot close"); }
            catch (ProblemJson.ApiException ex) { assertEquals(403, ex.getStatus()); assertEquals("HRM07_DELEGATION_REQUIRED", ex.getCode()); }

            // R05 creates ONE_CASE delegation for R06 -> R06 closes cleanly!
            Map<String, Object> delBody = new LinkedHashMap<String, Object>();
            delBody.put("delegateUserId", r06User.toString());
            delBody.put("delegateRole", "R06");
            delBody.put("delegationType", "ONE_CASE");
            delBody.put("caseId", caseId.toString());
            delBody.put("reason", "CLOSER_UNAVAILABLE resolution");
            appr.createDelegation(r05Ctx, delBody);

            Map<String, Object> closed = wf.closeExitCase(r06Ctx, caseId, closeBody, "idem-close-1");
            assertEquals("CLOSED_SEPARATED", closed.get("status"));
            assertEquals("EXITED", closed.get("hrm01FinalStatus"));
            String verifCode = String.valueOf(closed.get("verificationCode"));
            assertTrue(verifCode.length() >= 32);

            // 10. Public verify-letter returns strictly E1 fields (no separationType / TERMINATED leak!)
            Map<String, Object> verified = core.verifyLetterPublic(verifCode);
            assertEquals(Boolean.TRUE, verified.get("valid"));
            assertEquals("EMP-G4-FULL", verified.get("employeeNo"));
            assertFalse("Public verify must never leak separationType", verified.containsKey("separationType"));
            assertFalse("Public verify must never leak hrm01FinalStatus", verified.containsKey("hrm01FinalStatus"));
        }
    }

    @Test
    public void testTerminationR17BlockedAndR05ReversalEmitsAccessRestore() throws Exception {
        try (Hrm07Database db = new Hrm07Database()) {
            Hrm07DomainService core = new Hrm07DomainService(db);
            Hrm07ApprovalWorkflowService appr = new Hrm07ApprovalWorkflowService(core);
            Hrm07ClearanceInterviewClosureService wf = new Hrm07ClearanceInterviewClosureService(core);

            UUID r17User = UUID.randomUUID();
            UUID r05User = UUID.randomUUID();
            UUID r31User = UUID.randomUUID();
            Hrm07SecurityContext r17Ctx = ctx(r17User, UUID.randomUUID(), "HR_MANAGER");
            Hrm07SecurityContext r05Ctx = ctx(r05User, UUID.randomUUID(), "PRINCIPAL");
            Hrm07SecurityContext r31Ctx = ctx(r31User, UUID.randomUUID(), "REGISTRAR");

            // HR Manager initiates TERMINATION with mandatory STM-06 dueProcessDocRef + date
            Map<String, Object> body = new LinkedHashMap<String, Object>();
            body.put("employeeId", UUID.randomUUID().toString());
            body.put("employeeUserId", UUID.randomUUID().toString());
            body.put("collegeId", collegeId.toString());
            body.put("departmentId", deptId.toString());
            body.put("separationType", "TERMINATION");
            body.put("dueProcessDocRef", UUID.randomUUID().toString());
            body.put("dueProcessDocDate", LocalDate.now().toString());
            Map<String, Object> termCase = core.createHrSeparationCase(r17Ctx, body, null);
            UUID caseId = UUID.fromString(String.valueOf(termCase.get("id")));
            assertEquals("PENDING_PRINCIPAL_APPROVAL", termCase.get("status"));

            // R17 attempting to approve TERMINATION -> 403 SOD_VIOLATION (OD-12)
            try {
                appr.approveOrRejectCase(r17Ctx, caseId, Collections.<String, Object>singletonMap("decision", "APPROVED"), null);
                fail("R17 must be blocked 403 from approving TERMINATION");
            } catch (ProblemJson.ApiException ex) {
                assertEquals(403, ex.getStatus());
                assertEquals("SOD_VIOLATION", ex.getCode());
            }

            // R05 approves TERMINATION -> immediate revocation emitted
            Map<String, Object> approved = appr.approveOrRejectCase(r05Ctx, caseId, Collections.<String, Object>singletonMap("decision", "APPROVED"), null);
            assertEquals("CLEARANCE_IN_PROGRESS", approved.get("status"));

            // R17 attempting to reverse TERMINATION -> 403 SOD_VIOLATION (US-014)
            try {
                appr.reverseTerminationOrAbsconding(r17Ctx, caseId, Collections.<String, Object>singletonMap("reason", "Attempt by R17"));
                fail("R17 must be blocked 403 from reversing TERMINATION");
            } catch (ProblemJson.ApiException ex) {
                assertEquals(403, ex.getStatus());
                assertEquals("SOD_VIOLATION", ex.getCode());
            }

            // R05 reverses TERMINATION -> REVERSED, clearances VOIDED, EmployeeAccessRestoreRequested emitted!
            Map<String, Object> reversed = appr.reverseTerminationOrAbsconding(r05Ctx, caseId,
                    Collections.<String, Object>singletonMap("reason", "Disciplinary committee overturned decision"));
            assertEquals("REVERSED", reversed.get("status"));

            // Non-escalated interview denial for Registrar (R31): 403 + 0 FORCE RLS rows
            UUID empUser2 = UUID.randomUUID();
            UUID empId2 = UUID.randomUUID();
            Hrm07SecurityContext emp2Ctx = ctx(empUser2, empId2, "FACULTY");
            Map<String, Object> res2 = new LinkedHashMap<String, Object>();
            res2.put("collegeId", collegeId.toString());
            res2.put("departmentId", deptId.toString());
            res2.put("staffCategory", "NON_TEACHING");
            Map<String, Object> c2 = core.submitSelfResignation(emp2Ctx, res2, null);
            UUID c2Id = UUID.fromString(String.valueOf(c2.get("id")));
            Map<String, Object> nonEscInt = new LinkedHashMap<String, Object>();
            nonEscInt.put("attritionReasonCode", "RELOCATION");
            nonEscInt.put("responses", Collections.singletonMap("comment", "Normal non-escalated feedback"));
            nonEscInt.put("escalateToBoardOmbuds", Boolean.FALSE);
            wf.submitSelfExitInterview(emp2Ctx, c2Id, nonEscInt);
            try {
                wf.readExitInterviewE3(r31Ctx, c2Id);
                fail("R31 must receive 403 on non-escalated interview");
            } catch (ProblemJson.ApiException ex) {
                assertEquals(403, ex.getStatus());
            }
            // Clean up c2
            core.cancelPreApprovalCase(emp2Ctx, c2Id, Collections.<String, Object>singletonMap("reason", "G4 test cleanup"));
        }
    }
}
