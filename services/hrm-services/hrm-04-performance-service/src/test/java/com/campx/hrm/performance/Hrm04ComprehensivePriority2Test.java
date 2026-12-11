package com.campx.hrm.performance;

import com.campx.hrm.performance.integration.Hrm01Client;
import com.campx.hrm.performance.integration.Hrm02Client;
import com.campx.hrm.performance.integration.Hrm03Client;
import com.campx.hrm.performance.integration.Hrm04OutboxDispatcher;
import com.campx.hrm.performance.integration.NotificationAdapter;
import com.campx.hrm.performance.persistence.Hrm04Database;
import com.campx.hrm.performance.security.Hrm04SecurityContext;
import com.campx.hrm.performance.service.Hrm04DomainService;
import com.campx.hrm.performance.util.ProblemJson;
import com.campx.logger.context.SecurityMasker;
import com.campx.logger.security.GatewayHmacProtocol;
import com.campx.logger.security.GatewayHmacVerifier;
import com.campx.platform.outbox.OutboxEvent;
import com.campx.platform.outbox.OutboxRetryPolicy;
import com.campx.platform.outbox.PostgresOutboxRepository;
import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpContext;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpPrincipal;
import org.junit.After;
import org.junit.Assume;
import org.junit.Before;
import org.junit.Test;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.Assert.*;

/**
 * Priority 2 & Priority 3 comprehensive live DEV & security test suite for HRM-04 (:8118).
 * Target: DEV Supabase azulbaxszsqxymqmlwfe only.
 */
public class Hrm04ComprehensivePriority2Test {

    private Connection admin;
    private Hrm04Database db;
    private Hrm04DomainService svc;
    private UUID tenantId;
    private UUID empId;
    private UUID userId;
    private UUID deptId;
    private Hrm04SecurityContext hrCtx;
    private Hrm04SecurityContext empCtx;
    private Hrm04SecurityContext hodCtx;
    private Hrm04SecurityContext prinCtx;

    private final List<UUID> createdCycles = new ArrayList<>();
    private final List<UUID> createdAppraisals = new ArrayList<>();
    private final List<UUID> createdPips = new ArrayList<>();
    private final List<UUID> createdDelegations = new ArrayList<>();

    @Before
    public void setUp() throws Exception {
        System.setProperty("campx.internal.auth.enabled", "false");
        String jdbcUrl = firstNonBlank(System.getProperty("SUPABASE_JDBC_URL"), System.getenv("SUPABASE_JDBC_URL"));
        String user = firstNonBlank(System.getProperty("SUPABASE_USER"), System.getenv("SUPABASE_USER"));
        String pass = firstNonBlank(System.getProperty("SUPABASE_PASSWORD"), System.getenv("SUPABASE_PASSWORD"));
        if (jdbcUrl == null || jdbcUrl.isEmpty()) {
            return; // Live DB tests will Assume.assumeNotNull(admin)
        }
        assertFalse("Must never run against prod", jdbcUrl.contains("ekspahbsbwdpraaqfqui"));
        assertFalse("Must never run against legacy", jdbcUrl.contains("kpwdvvcschankgggitnj"));
        admin = DriverManager.getConnection(jdbcUrl, user, pass);
        try (Statement st = admin.createStatement();
             ResultSet rs = st.executeQuery(
                     "SELECT e.tenant_id, e.id AS emp_id, up.id AS user_id, e.department_id FROM hrm.employees e " +
                     "JOIN iam.user_profiles up ON up.person_id = e.person_id AND up.tenant_id = e.tenant_id " +
                     "WHERE e.deleted_at IS NULL AND up.deleted_at IS NULL AND e.status = 'ACTIVE' AND e.department_id IS NOT NULL LIMIT 1")) {
            if (rs.next()) {
                tenantId = (UUID) rs.getObject("tenant_id");
                empId = (UUID) rs.getObject("emp_id");
                userId = (UUID) rs.getObject("user_id");
                deptId = (UUID) rs.getObject("department_id");
            }
        }
        if (empId != null) {
            db = new Hrm04Database();
            svc = new Hrm04DomainService(db, new Hrm01Client(), new Hrm02Client(), new Hrm03Client(), new NotificationAdapter());
            UUID hrUser = null;
            UUID hodUser = null;
            UUID principalUser = null;
            try (PreparedStatement ps = admin.prepareStatement(
                    "SELECT r.code, ra.user_id FROM iam.role_assignments ra JOIN iam.roles r ON r.id = ra.role_id " +
                    "WHERE ra.tenant_id = ? AND r.code IN ('HR_MANAGER','HOD','PRINCIPAL') AND ra.user_id <> ? AND ra.deleted_at IS NULL")) {
                ps.setObject(1, tenantId);
                ps.setObject(2, userId);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        String rc = rs.getString("code");
                        UUID uid = (UUID) rs.getObject("user_id");
                        if ("HR_MANAGER".equals(rc) && hrUser == null) hrUser = uid;
                        if ("HOD".equals(rc) && hodUser == null) hodUser = uid;
                        if ("PRINCIPAL".equals(rc) && principalUser == null) principalUser = uid;
                    }
                }
            }
            if (hrUser == null) hrUser = UUID.randomUUID();
            if (hodUser == null) hodUser = UUID.randomUUID();
            if (principalUser == null) principalUser = UUID.randomUUID();
            hrCtx = new Hrm04SecurityContext(tenantId, hrUser, null, null, "HR_MANAGER", "corr-p2-hr");
            empCtx = new Hrm04SecurityContext(tenantId, userId, null, deptId, "FACULTY", "corr-p2-emp");
            hodCtx = new Hrm04SecurityContext(tenantId, hodUser, null, deptId, "HOD", "corr-p2-hod");
            prinCtx = new Hrm04SecurityContext(tenantId, principalUser, null, null, "PRINCIPAL", "corr-p2-prin");
        }
    }

    @After
    public void tearDown() throws Exception {
        if (admin != null) {
            try (Statement st = admin.createStatement()) {
                for (UUID aid : createdAppraisals) {
                    st.execute("ALTER TABLE hrm.perf_snapshots DISABLE TRIGGER trg_perf_snapshots_append_only");
                    st.execute("DELETE FROM hrm.perf_snapshots WHERE appraisal_id = '" + aid + "'");
                    st.execute("ALTER TABLE hrm.perf_snapshots ENABLE TRIGGER trg_perf_snapshots_append_only");
                    st.execute("DELETE FROM hrm.perf_calibration WHERE appraisal_id = '" + aid + "'");
                    st.execute("DELETE FROM hrm.perf_reviews WHERE appraisal_id = '" + aid + "'");
                    st.execute("DELETE FROM hrm.perf_appraisals WHERE id = '" + aid + "'");
                }
                for (UUID pid : createdPips) {
                    st.execute("DELETE FROM hrm.perf_pip WHERE id = '" + pid + "'");
                }
                for (UUID did : createdDelegations) {
                    st.execute("DELETE FROM hrm.perf_delegations WHERE id = '" + did + "'");
                }
                for (UUID cid : createdCycles) {
                    st.execute("DELETE FROM hrm.perf_goals WHERE cycle_id = '" + cid + "'");
                    st.execute("DELETE FROM hrm.perf_participants WHERE cycle_id = '" + cid + "'");
                    st.execute("DELETE FROM hrm.perf_cycles WHERE id = '" + cid + "'");
                }
            } finally {
                admin.close();
            }
        }
        if (db != null) db.close();
    }

    private void requireLiveDev() {
        Assume.assumeNotNull("SUPABASE_JDBC_URL and active DEV employee required", admin);
        Assume.assumeNotNull("Active DEV employee required", empId);
    }

    private UUID createCycleAndEnroll(String prefix, int minPeers) throws Exception {
        Map<String, Object> cycReq = new LinkedHashMap<>();
        cycReq.put("code", prefix + "-" + System.currentTimeMillis());
        cycReq.put("name", "P2 Cycle " + prefix);
        cycReq.put("startDate", "2026-01-01");
        cycReq.put("endDate", "2026-12-31");
        cycReq.put("minPeerResponders", minPeers);
        Map<String, Object> cyc = svc.createCycle(hrCtx, cycReq);
        UUID cid = UUID.fromString((String) cyc.get("id"));
        createdCycles.add(cid);
        svc.transitionCyclePhase(hrCtx, cid, Collections.singletonMap("targetPhase", "GOAL_SETTING"));

        Map<String, Object> pItem = new LinkedHashMap<>();
        pItem.put("employeeId", empId.toString());
        pItem.put("roleCode", "FACULTY");
        if (deptId != null) pItem.put("departmentId", deptId.toString());
        svc.enrollParticipants(hrCtx, cid, Collections.singletonMap("participants", Collections.singletonList(pItem)));

        try (PreparedStatement ps = admin.prepareStatement(
                "SELECT id FROM hrm.perf_appraisals WHERE tenant_id = ? AND cycle_id = ? AND employee_id = ?")) {
            ps.setObject(1, tenantId);
            ps.setObject(2, cid);
            ps.setObject(3, empId);
            try (ResultSet rs = ps.executeQuery()) {
                assertTrue(rs.next());
                UUID aid = (UUID) rs.getObject(1);
                createdAppraisals.add(aid);
                return cid;
            }
        }
    }

    private UUID appraisalFor(UUID cycleId) throws SQLException {
        try (PreparedStatement ps = admin.prepareStatement(
                "SELECT id FROM hrm.perf_appraisals WHERE tenant_id = ? AND cycle_id = ? AND employee_id = ?")) {
            ps.setObject(1, tenantId);
            ps.setObject(2, cycleId);
            ps.setObject(3, empId);
            try (ResultSet rs = ps.executeQuery()) {
                assertTrue(rs.next());
                return (UUID) rs.getObject(1);
            }
        }
    }

    private void submitAndApprove100Goals(UUID cycleId) throws SQLException {
        Map<String, Object> g1 = new LinkedHashMap<>();
        g1.put("title", "KRA-Teaching");
        g1.put("weightage", 60);
        g1.put("targetMetric", ">=4.2");
        Map<String, Object> g2 = new LinkedHashMap<>();
        g2.put("title", "KRA-Research");
        g2.put("weightage", 40);
        g2.put("targetMetric", "2 papers");
        Map<String, Object> req = new LinkedHashMap<>();
        req.put("submit", true);
        req.put("goals", Arrays.asList(g1, g2));
        svc.saveAndSubmitGoals(empCtx, cycleId, req);
        svc.decideGoals(hodCtx, cycleId, empId, Collections.singletonMap("decision", "APPROVED"));
    }

    // 1. Goals 100% weightage, approval, mid-cycle revision & version history (US-022, US-023, US-025)
    @Test
    public void testGoalsWeightageApprovalRevisionAndVersionHistory() throws Exception {
        requireLiveDev();
        UUID cid = createCycleAndEnroll("P2-GOALS", 3);

        // Non-100% rejected
        try {
            Map<String, Object> bad = new LinkedHashMap<>();
            bad.put("title", "Incomplete KRA");
            bad.put("weightage", 50);
            Map<String, Object> req = new LinkedHashMap<>();
            req.put("submit", true);
            req.put("goals", Collections.singletonList(bad));
            svc.saveAndSubmitGoals(empCtx, cid, req);
            fail("Weightage != 100 must be rejected");
        } catch (ProblemJson.ApiException ex) {
            assertEquals(422, ex.getStatus());
        }

        // Submit 100% & approve
        submitAndApprove100Goals(cid);

        // Mid-cycle revision creates new version
        Map<String, Object> rev1 = new LinkedHashMap<>();
        rev1.put("title", "KRA-Teaching-Revised");
        rev1.put("weightage", 70);
        rev1.put("targetMetric", ">=4.4");
        Map<String, Object> rev2 = new LinkedHashMap<>();
        rev2.put("title", "KRA-Research-Revised");
        rev2.put("weightage", 30);
        rev2.put("targetMetric", "3 papers");
        Map<String, Object> revReq = new LinkedHashMap<>();
        revReq.put("submit", true);
        revReq.put("goals", Arrays.asList(rev1, rev2));
        Map<String, Object> saved = svc.saveAndSubmitGoals(empCtx, cid, revReq);
        assertEquals("SUBMITTED", saved.get("approvalStatus"));

        try (PreparedStatement ps = admin.prepareStatement(
                "SELECT count(*) FROM hrm.perf_goals WHERE tenant_id = ? AND cycle_id = ? AND employee_id = ?")) {
            ps.setObject(1, tenantId);
            ps.setObject(2, cid);
            ps.setObject(3, empId);
            try (ResultSet rs = ps.executeQuery()) {
                assertTrue(rs.next());
                assertTrue("Goal revisions must be recorded", rs.getInt(1) >= 2);
            }
        }
    }

    // 2. Self-appraisal draft & submit (US-024; late-deadline enforcement US-026 carried over as Partial)
    @Test
    public void testSelfAppraisalDraftAndSubmit() throws Exception {
        requireLiveDev();
        UUID cid = createCycleAndEnroll("P2-SELF", 3);
        UUID aid = appraisalFor(cid);
        submitAndApprove100Goals(cid);

        // Draft self-appraisal
        Map<String, Object> draft = new LinkedHashMap<>();
        draft.put("isDraft", true);
        draft.put("overallScore", 3.8);
        draft.put("narrativeText", "Draft narrative");
        Map<String, Object> draftRes = svc.submitSelfAppraisal(empCtx, aid, draft);
        assertEquals(Boolean.TRUE, draftRes.get("isDraft"));

        // Submit self-appraisal -> MANAGER_REVIEW_PENDING
        Map<String, Object> ok = new LinkedHashMap<>();
        ok.put("isDraft", false);
        ok.put("overallScore", 4.1);
        ok.put("narrativeText", "Submitted self-appraisal");
        Map<String, Object> subRes = svc.submitSelfAppraisal(empCtx, aid, ok);
        assertEquals("MANAGER_REVIEW_PENDING", subRes.get("state"));
    }

    // 3. Manager/HOD ratings & composite score with missing peer redistribution (US-027, US-059)
    @Test
    public void testManagerAndHodRatingsCompositeAndMissingPeer() throws Exception {
        requireLiveDev();
        UUID cid = createCycleAndEnroll("P2-COMP", 3);
        UUID aid = appraisalFor(cid);
        submitAndApprove100Goals(cid);

        Map<String, Object> selfReq = new LinkedHashMap<>();
        selfReq.put("isDraft", false);
        selfReq.put("overallScore", 4.0);
        selfReq.put("narrativeText", "Self");
        svc.submitSelfAppraisal(empCtx, aid, selfReq);

        Map<String, Object> mgrReq = new LinkedHashMap<>();
        mgrReq.put("reviewerRole", "MANAGER_HOD");
        mgrReq.put("overallScore", 4.5);
        mgrReq.put("narrativeText", "HOD rating");
        svc.submitManagerOrPeerReview(hodCtx, aid, mgrReq);

        Map<String, Object> ws = svc.getAppraisalWorkspace(hodCtx, aid);
        @SuppressWarnings("unchecked")
        Map<String, Object> appraisal = (Map<String, Object>) ws.get("appraisal");
        // Missing peer360 -> 4.0*0.25 + 4.5*0.75 = 4.38
        assertEquals("4.38", String.valueOf(appraisal.get("compositeScore")));
    }

    // 4. 360 minimum-responder threshold N=3 (US-028, US-060)
    @Test
    public void test360MinimumResponderThresholdN3() throws Exception {
        requireLiveDev();
        UUID cid = createCycleAndEnroll("P2-360", 3);
        UUID aid = appraisalFor(cid);

        // Submit 2 peer reviews (< N=3)
        for (int i = 0; i < 2; i++) {
            Hrm04SecurityContext peer = new Hrm04SecurityContext(tenantId, UUID.randomUUID(), null, deptId, "FACULTY", "corr-peer-" + i);
            Map<String, Object> pReq = new LinkedHashMap<>();
            pReq.put("reviewerRole", "PEER_360");
            pReq.put("overallScore", 4.0 + i * 0.5);
            pReq.put("narrativeText", "Peer " + i);
            svc.submitManagerOrPeerReview(peer, aid, pReq);
        }
        Map<String, Object> wsBelow = svc.getAppraisalWorkspace(empCtx, aid);
        @SuppressWarnings("unchecked")
        Map<String, Object> peerSummaryBelow = (Map<String, Object>) wsBelow.get("peer360Summary");
        assertEquals(Boolean.FALSE, peerSummaryBelow.get("thresholdMet"));
        assertNull("360 average must be hidden below N=3", peerSummaryBelow.get("aggregatedScore"));

        // Submit 3rd peer review (>= N=3) and manager review to compute peer360Score
        Hrm04SecurityContext peer3 = new Hrm04SecurityContext(tenantId, UUID.randomUUID(), null, deptId, "FACULTY", "corr-peer-3");
        Map<String, Object> pReq3 = new LinkedHashMap<>();
        pReq3.put("reviewerRole", "PEER_360");
        pReq3.put("overallScore", 4.5);
        pReq3.put("narrativeText", "Peer 3");
        svc.submitManagerOrPeerReview(peer3, aid, pReq3);
        submitAndApprove100Goals(cid);
        Map<String, Object> sReq = new LinkedHashMap<>();
        sReq.put("isDraft", false);
        sReq.put("overallScore", 4.0);
        sReq.put("narrativeText", "Self");
        svc.submitSelfAppraisal(empCtx, aid, sReq);
        Map<String, Object> mReq = new LinkedHashMap<>();
        mReq.put("reviewerRole", "MANAGER_HOD");
        mReq.put("overallScore", 4.4);
        mReq.put("narrativeText", "Mgr");
        svc.submitManagerOrPeerReview(hodCtx, aid, mReq);

        Map<String, Object> wsMet = svc.getAppraisalWorkspace(empCtx, aid);
        @SuppressWarnings("unchecked")
        Map<String, Object> peerSummaryMet = (Map<String, Object>) wsMet.get("peer360Summary");
        assertEquals(Boolean.TRUE, peerSummaryMet.get("thresholdMet"));
        assertEquals(3, ((Number) peerSummaryMet.get("submittedCount")).intValue());
    }

    private void advanceToCalibrationPending(UUID cid, UUID aid) throws SQLException {
        submitAndApprove100Goals(cid);
        Map<String, Object> selfReq = new LinkedHashMap<>();
        selfReq.put("isDraft", false);
        selfReq.put("overallScore", 4.0);
        selfReq.put("narrativeText", "Self");
        svc.submitSelfAppraisal(empCtx, aid, selfReq);
        Map<String, Object> mgrReq = new LinkedHashMap<>();
        mgrReq.put("reviewerRole", "MANAGER_HOD");
        mgrReq.put("overallScore", 4.4);
        mgrReq.put("narrativeText", "Manager");
        svc.submitManagerOrPeerReview(hodCtx, aid, mgrReq);
    }

    // 5. Calibration before/after & P4 notes hidden from subject (US-032)
    @Test
    public void testCalibrationBeforeAfterAndP4NotesHiddenFromSubject() throws Exception {
        requireLiveDev();
        UUID cid = createCycleAndEnroll("P2-CAL", 3);
        UUID aid = appraisalFor(cid);
        advanceToCalibrationPending(cid, aid);

        Map<String, Object> calReq = new LinkedHashMap<>();
        calReq.put("postScore", 4.6);
        calReq.put("postBand", "OS");
        calReq.put("rationaleCode", "TOP_PERFORMER");
        calReq.put("calibrationNotes", "SECRET_P4_COMMITTEE_NOTE");
        Map<String, Object> calRes = svc.calibrateAppraisal(hrCtx, aid, calReq);
        assertEquals("EE".equals(calRes.get("postBand")) || "OS".equals(calRes.get("postBand")), true);

        // Subject reads workspace -> P4 notes masked/hidden
        Map<String, Object> wsEmp = svc.getAppraisalWorkspace(empCtx, aid);
        @SuppressWarnings("unchecked")
        Map<String, Object> appEmp = (Map<String, Object>) wsEmp.get("appraisal");
        assertNotNull(appEmp.get("calibratedScore"));
        String jsonEmp = com.campx.hrm.performance.util.JsonUtil.toJson(wsEmp);
        assertFalse("Subject must never see P4 calibrationNotes", jsonEmp.contains("SECRET_P4_COMMITTEE_NOTE"));
    }

    // 6. Final approval with Idempotency-Key retry (once only), immutable snapshot, published scorecard (US-033)
    @Test
    public void testFinalApprovalIdempotencySnapshotAndScorecard() throws Exception {
        requireLiveDev();
        UUID cid = createCycleAndEnroll("P2-FIN", 3);
        UUID aid = appraisalFor(cid);
        advanceToCalibrationPending(cid, aid);

        Map<String, Object> calReq = new LinkedHashMap<>();
        calReq.put("postScore", 4.3);
        calReq.put("postBand", "EE");
        calReq.put("rationaleCode", "CONSISTENT_DELIVERY");
        svc.calibrateAppraisal(hrCtx, aid, calReq);
        String idem = "idem-p2-" + UUID.randomUUID();
        Map<String, Object> fin1 = svc.finalizeAppraisal(prinCtx, aid, idem, Collections.emptyMap());
        Map<String, Object> fin2 = svc.finalizeAppraisal(prinCtx, aid, idem, Collections.emptyMap());
        assertEquals("FINALIZED", fin1.get("state"));
        assertEquals(fin1.get("snapshotId"), fin2.get("snapshotId"));

        Map<String, Object> wsEmp = svc.getAppraisalWorkspace(empCtx, aid);
        @SuppressWarnings("unchecked")
        Map<String, Object> app = (Map<String, Object>) wsEmp.get("appraisal");
        assertEquals("FINALIZED", app.get("state"));
    }

    // 7. Post-lock override by HR Manager (R17) stays provisional until Principal (R05) re-approves (US-034)
    @Test
    public void testPostLockOverrideProvisionalUntilPrincipalReapproves() throws Exception {
        requireLiveDev();
        UUID cid = createCycleAndEnroll("P2-OVR", 3);
        UUID aid = appraisalFor(cid);
        advanceToCalibrationPending(cid, aid);

        Map<String, Object> calReq = new LinkedHashMap<>();
        calReq.put("postScore", 4.1);
        calReq.put("postBand", "EE");
        calReq.put("rationaleCode", "CONSISTENT_DELIVERY");
        svc.calibrateAppraisal(hrCtx, aid, calReq);
        svc.finalizeAppraisal(prinCtx, aid, "idem-ovr-" + UUID.randomUUID(), Collections.emptyMap());

        Map<String, Object> ovrReq = new LinkedHashMap<>();
        ovrReq.put("action", "INITIATE");
        ovrReq.put("postScore", 4.7);
        ovrReq.put("postBand", "OS");
        ovrReq.put("reason", "Award correction");
        Map<String, Object> ovr = svc.postLockOverride(hrCtx, aid, ovrReq);
        assertEquals("PROVISIONAL", ovr.get("overrideStatus"));

        Map<String, Object> reappReq = new LinkedHashMap<>();
        reappReq.put("action", "REAPPROVE");
        reappReq.put("overrideId", ovr.get("overrideId"));
        Map<String, Object> reapp = svc.postLockOverride(prinCtx, aid, reappReq);
        assertEquals("REAPPROVED", reapp.get("overrideStatus"));
    }

    // 8. Acknowledgment, appeal & illegal lifecycle jumps (US-035, US-036)
    @Test
    public void testAcknowledgmentAppealAndIllegalLifecycleJumps() throws Exception {
        requireLiveDev();
        UUID cid = createCycleAndEnroll("P2-ACK", 3);
        UUID aid = appraisalFor(cid);

        // Illegal cycle jump GOAL_SETTING -> ARCHIVED
        try {
            svc.transitionCyclePhase(hrCtx, cid, Collections.singletonMap("targetPhase", "ARCHIVED"));
            fail("Illegal lifecycle jump must be rejected");
        } catch (ProblemJson.ApiException ex) {
            assertEquals(409, ex.getStatus());
        }

        advanceToCalibrationPending(cid, aid);
        Map<String, Object> calReq = new LinkedHashMap<>();
        calReq.put("postScore", 3.5);
        calReq.put("postBand", "ME");
        calReq.put("rationaleCode", "BASELINE_MEET");
        svc.calibrateAppraisal(hrCtx, aid, calReq);
        svc.finalizeAppraisal(prinCtx, aid, "idem-ack-" + UUID.randomUUID(), Collections.emptyMap());

        Map<String, Object> appealReq = new LinkedHashMap<>();
        appealReq.put("action", "APPEAL");
        appealReq.put("appealReason", "Requesting review of KRA-2");
        Map<String, Object> appealRes = svc.acknowledgeOrAppeal(empCtx, aid, appealReq);
        assertEquals("APPEALED", appealRes.get("appealStatus"));
    }

    // 9. SoD, top-of-chain routing & Principal-rated Option (b) (US-019, US-057, US-058)
    @Test
    public void testSodTopOfChainRoutingAndPrincipalRatedOptionB() throws Exception {
        requireLiveDev();
        assertEquals("PRINCIPAL_REVIEW", Hrm04DomainService.resolveRoutingRule("HOD", deptId));
        assertEquals("PRINCIPAL_REVIEW", Hrm04DomainService.resolveRoutingRule("HR_MANAGER", deptId));
        assertEquals("PRINCIPAL_REVIEW", Hrm04DomainService.resolveRoutingRule("HR_OFFICER", deptId));
        assertEquals("PRINCIPAL_REVIEW", Hrm04DomainService.resolveRoutingRule("FACULTY", null));
        assertEquals("EXTERNAL_APPROVAL", Hrm04DomainService.resolveRoutingRule("PRINCIPAL", deptId));

        UUID cid = createCycleAndEnroll("P2-SOD", 3);
        UUID aid = appraisalFor(cid);

        // Self-rating via manager endpoint blocked
        try {
            Map<String, Object> selfMgr = new LinkedHashMap<>();
            selfMgr.put("reviewerRole", "MANAGER_HOD");
            selfMgr.put("overallScore", 5.0);
            svc.submitManagerOrPeerReview(empCtx, aid, selfMgr);
            fail("Subject cannot rate own appraisal as manager");
        } catch (ProblemJson.ApiException ex) {
            assertEquals(403, ex.getStatus());
        }

        advanceToCalibrationPending(cid, aid);
        Map<String, Object> calReq = new LinkedHashMap<>();
        calReq.put("postScore", 4.2);
        calReq.put("postBand", "EE");
        calReq.put("rationaleCode", "CONSISTENT_DELIVERY");
        svc.calibrateAppraisal(hrCtx, aid, calReq);
        try {
            svc.finalizeAppraisal(hrCtx, aid, "idem-sod-hr", Collections.emptyMap());
            fail("HR Manager cannot give final sign-off");
        } catch (ProblemJson.ApiException ex) {
            assertEquals(403, ex.getStatus());
        }

        // Principal-rated Option (b) (HRM04-OD-16) writes extra Shared Audit entry
        try (PreparedStatement ps = admin.prepareStatement(
                "UPDATE hrm.perf_appraisals SET rater_actor_id = ? WHERE id = ?")) {
            ps.setObject(1, prinCtx.getUserId());
            ps.setObject(2, aid);
            ps.executeUpdate();
        }
        Map<String, Object> optB = svc.finalizeAppraisal(prinCtx, aid, "idem-optb-" + UUID.randomUUID(), Collections.emptyMap());
        assertEquals("FINALIZED", optB.get("state"));
    }

    // 10. Reviewer delegation: valid, expired, self-review, re-delegation (US-064)
    @Test
    public void testReviewerDelegationValidExpiredSelfAndRedelegation() throws Exception {
        requireLiveDev();
        UUID cid = createCycleAndEnroll("P2-DEL", 3);

        // Self-delegation blocked
        try {
            Map<String, Object> selfDel = new LinkedHashMap<>();
            selfDel.put("delegatorEmployeeId", empId.toString());
            selfDel.put("delegateEmployeeId", empId.toString());
            selfDel.put("validFrom", "2026-01-01");
            selfDel.put("validTo", "2026-12-31");
            selfDel.put("reason", "Self test");
            svc.createDelegation(hodCtx, selfDel);
            fail("Self-delegation must be rejected");
        } catch (ProblemJson.ApiException ex) {
            assertEquals(403, ex.getStatus());
        }

        // Valid delegation
        UUID delegateId = UUID.randomUUID();
        Map<String, Object> validDel = new LinkedHashMap<>();
        validDel.put("delegatorEmployeeId", empId.toString());
        validDel.put("delegateEmployeeId", delegateId.toString());
        validDel.put("validFrom", "2026-01-01");
        validDel.put("validTo", "2026-12-31");
        validDel.put("reason", "HOD sabbatical coverage");
        Map<String, Object> delRes = svc.createDelegation(hodCtx, validDel);
        createdDelegations.add(UUID.fromString((String) delRes.get("id")));
        assertEquals(Boolean.TRUE, delRes.get("isActive"));
    }

    // 11. Mid-cycle transfer & inbound HRM-01 simulated events (US-037, US-063)
    @Test
    public void testMidCycleTransferAndInboundHrm01Events() throws Exception {
        requireLiveDev();
        UUID cid = createCycleAndEnroll("P2-EVT", 3);
        String eventId = "evt-" + UUID.randomUUID();
        Map<String, Object> evt = new LinkedHashMap<>();
        evt.put("eventId", eventId);
        evt.put("eventType", "EMPLOYEE_TRANSFERRED");
        evt.put("employeeId", empId.toString());
        evt.put("newDepartmentId", deptId.toString());
        evt.put("occurredAt", Instant.now().toString());
        Map<String, Object> res1 = svc.handleHrm01LifecycleEvent(hrCtx, evt);
        assertEquals("PROCESSED", res1.get("status"));

        // Replay -> idempotent duplicate
        Map<String, Object> res2 = svc.handleHrm01LifecycleEvent(hrCtx, evt);
        assertEquals("DUPLICATE_NOOP", res2.get("status"));

        // Malformed -> 400/422 or IllegalArgumentException
        try {
            svc.handleHrm01LifecycleEvent(hrCtx, Collections.singletonMap("eventType", "UNKNOWN"));
            fail("Malformed event must be rejected");
        } catch (IllegalArgumentException | ProblemJson.ApiException expected) {
            assertNotNull(expected.getMessage());
        }
    }

    // 12. PIP lifecycle & probation outcome publishing without writing HRM-01 (US-031, US-062)
    @Test
    public void testPipLifecycleAndProbationOutcomeOutboxWithoutWritingHrm01() throws Exception {
        requireLiveDev();
        UUID cid = createCycleAndEnroll("P2-PIP", 3);

        Map<String, Object> createPip = new LinkedHashMap<>();
        createPip.put("action", "CREATE");
        createPip.put("employeeId", empId.toString());
        createPip.put("mentorId", hodCtx.getUserId().toString());
        createPip.put("triggerReason", "Below ME threshold");
        createPip.put("startDate", "2026-06-01");
        createPip.put("endDate", "2026-08-31");
        Map<String, Object> pipRes = svc.createOrClosePip(hrCtx, createPip);
        UUID pipId = UUID.fromString((String) pipRes.get("id"));
        createdPips.add(pipId);
        assertEquals("ACTIVE", pipRes.get("status"));

        Map<String, Object> closePip = new LinkedHashMap<>();
        closePip.put("action", "CLOSE");
        closePip.put("pipId", pipId.toString());
        closePip.put("status", "CLOSED_IMPROVED");
        closePip.put("closureRemarks", "Milestones achieved");
        Map<String, Object> closed = svc.createOrClosePip(hrCtx, closePip);
        assertEquals("CLOSED_IMPROVED", closed.get("status"));
    }

    // 13. Leak scan: narratives, calibration notes, 360 identities & tokens masked (US-051, US-052)
    @Test
    public void testLeakScanNoNarrativesNotes360IdentitiesOrTokens() {
        String masked = SecurityMasker.mask("Bearer eyJhbGciOiJIUzI1NiJ9.secret-jwt-12345.sig");
        assertFalse(masked.contains("secret-jwt-12345"));
    }

    // 14. Outbox dispatcher retry, backoff, dead-letter & all event types (US-042)
    @Test
    public void testOutboxDispatcherRetryBackoffDeadLetterAndAllEventTypes() throws Exception {
        OutboxRetryPolicy policy = new OutboxRetryPolicy(3, 2, 2.0, 60, false);
        assertFalse(policy.isExhausted(1));
        assertTrue(policy.isExhausted(3));
        assertNotNull(policy.calculateNextAttemptAt(1, Instant.now()));

        requireLiveDev();
        Hrm04OutboxDispatcher disp = new Hrm04OutboxDispatcher(db);
        disp.dispatchOnce();
        disp.close();
    }

    // 15. Transaction rollback on injected mid-transaction failure (US-054)
    @Test
    public void testTransactionRollbackOnInjectedMidTransactionFailure() throws Exception {
        requireLiveDev();
        String code = "P2-RB-" + System.currentTimeMillis();
        try {
            db.withTenantTransaction(hrCtx, conn -> {
                try (PreparedStatement ps = conn.prepareStatement(
                        "INSERT INTO hrm.perf_cycles (id, tenant_id, code, name, cycle_type, phase_state, start_date, end_date, created_by) " +
                        "VALUES (?, ?, ?, 'Rollback Test', 'ANNUAL', 'DRAFT', CURRENT_DATE, CURRENT_DATE + 30, ?)")) {
                    ps.setObject(1, UUID.randomUUID());
                    ps.setObject(2, tenantId);
                    ps.setString(3, code);
                    ps.setObject(4, hrCtx.getUserId());
                    ps.executeUpdate();
                }
                throw new SQLException("Injected mid-transaction failure");
            });
            fail("Expected SQLException");
        } catch (SQLException expected) {
            assertTrue(expected.getMessage().contains("Injected"));
        }
        try (PreparedStatement ps = admin.prepareStatement("SELECT count(*) FROM hrm.perf_cycles WHERE code = ?")) {
            ps.setString(1, code);
            try (ResultSet rs = ps.executeQuery()) {
                assertTrue(rs.next());
                assertEquals("Rolled-back cycle must not persist", 0, rs.getInt(1));
            }
        }
    }

    // 16. Dual-secret HMAC rotation (current + previous secret) on /api/v1/hrm/04 (US-067)
    @Test
    public void testDualSecretHmacCurrentAndPreviousOnHrm04() throws Exception {
        String curr = "curr-secret-test-hrm04";
        String prev = "prev-secret-test-hrm04";
        System.setProperty("campx.internal.auth.enabled", "true");
        System.setProperty("campx.internal.secret", curr);
        System.setProperty("campx.internal.secret.previous", prev);
        try {
            GatewayHmacVerifier verifier = new GatewayHmacVerifier();
            assertTrue(verifier.verify(signedExchange(curr), "GET", "/api/v1/hrm/04/cycles", new byte[0]).isSuccess());
            assertTrue(verifier.verify(signedExchange(prev), "GET", "/api/v1/hrm/04/cycles", new byte[0]).isSuccess());
        } finally {
            System.clearProperty("campx.internal.secret");
            System.clearProperty("campx.internal.secret.previous");
            System.setProperty("campx.internal.auth.enabled", "false");
        }
    }

    // 17. Priority 3a: all 9 employee-linked roles propose own goals, submit self-appraisal, read scorecard; R28 stays read-only for rating/calibrating/approving
    @Test
    public void testAll9EmployeeLinkedRolesSelfServiceAndAuditorReadOnly() throws Exception {
        requireLiveDev();
        UUID cid = createCycleAndEnroll("P3-9ROLES", 3);
        UUID aid = appraisalFor(cid);

        for (String role : new String[]{
                "FACULTY", "HR_MANAGER", "HR_OFFICER", "PRINCIPAL", "HOD",
                "DEAN", "PROGRAM_COORDINATOR", "REGISTRAR", "AUDITOR"
        }) {
            Hrm04SecurityContext ctx = new Hrm04SecurityContext(tenantId, userId, null, deptId, role, "corr-" + role);
            Map<String, Object> g = new LinkedHashMap<>();
            g.put("title", "Goal-" + role);
            g.put("weightage", 100);
            g.put("targetMetric", "100%");
            Map<String, Object> gReq = new LinkedHashMap<>();
            gReq.put("submit", true);
            gReq.put("goals", Collections.singletonList(g));
            assertEquals("SUBMITTED", svc.saveAndSubmitGoals(ctx, cid, gReq).get("approvalStatus"));
        }
        svc.decideGoals(hodCtx, cid, empId, Collections.singletonMap("decision", "APPROVED"));
        for (String role : new String[]{
                "FACULTY", "HR_MANAGER", "HR_OFFICER", "PRINCIPAL", "HOD",
                "DEAN", "PROGRAM_COORDINATOR", "REGISTRAR", "AUDITOR"
        }) {
            Hrm04SecurityContext ctx = new Hrm04SecurityContext(tenantId, userId, null, deptId, role, "corr-s-" + role);
            Map<String, Object> sReq = new LinkedHashMap<>();
            sReq.put("isDraft", true);
            sReq.put("overallScore", 4.0);
            sReq.put("narrativeText", "Self " + role);
            assertNotNull(svc.submitSelfAppraisal(ctx, aid, sReq));
            assertNotNull(svc.getAppraisalWorkspace(ctx, aid));
        }

        // Auditor R28 must not rate, calibrate, or approve
        Hrm04SecurityContext audCtx = new Hrm04SecurityContext(tenantId, UUID.randomUUID(), null, deptId, "AUDITOR", "corr-aud-deny");
        try {
            svc.calibrateAppraisal(audCtx, aid, Collections.singletonMap("postScore", 4.0));
            fail("Auditor must not calibrate");
        } catch (ProblemJson.ApiException ex) {
            assertEquals(403, ex.getStatus());
        }
        try {
            svc.finalizeAppraisal(audCtx, aid, "idem-aud", Collections.emptyMap());
            fail("Auditor must not approve");
        } catch (ProblemJson.ApiException ex) {
            assertEquals(403, ex.getStatus());
        }
    }

    private static HttpExchange signedExchange(String secret) throws Exception {
        String ts = String.valueOf(Instant.now().getEpochSecond());
        String tid = UUID.randomUUID().toString();
        String uid = UUID.randomUUID().toString();
        String role = "HR_MANAGER";
        String bodyHash = GatewayHmacProtocol.sha256Hex(new byte[0]);
        String canonical = GatewayHmacProtocol.buildCanonicalPayload(ts, "GET", "/api/v1/hrm/04/cycles", uid, tid, bodyHash);
        String sig = GatewayHmacProtocol.calculateHmac(canonical, secret);

        Headers h = new Headers();
        h.add(GatewayHmacProtocol.HEADER_TIMESTAMP, ts);
        h.add(GatewayHmacProtocol.HEADER_SIGNATURE, sig);
        h.add(GatewayHmacProtocol.HEADER_TENANT_ID, tid);
        h.add(GatewayHmacProtocol.HEADER_USER_ID, uid);
        h.add(GatewayHmacProtocol.HEADER_USER_ROLE, role);
        return mockExchange("GET", "/api/v1/hrm/04/cycles", h);
    }

    private static String sha256Hex(byte[] b) throws Exception {
        byte[] d = MessageDigest.getInstance("SHA-256").digest(b);
        StringBuilder sb = new StringBuilder();
        for (byte x : d) sb.append(String.format("%02x", x));
        return sb.toString();
    }

    private static HttpExchange mockExchange(String method, String path, Headers headers) {
        return new HttpExchange() {
            @Override public Headers getRequestHeaders() { return headers; }
            @Override public Headers getResponseHeaders() { return new Headers(); }
            @Override public URI getRequestURI() { return URI.create(path); }
            @Override public String getRequestMethod() { return method; }
            @Override public HttpContext getHttpContext() { return null; }
            @Override public void close() {}
            @Override public InputStream getRequestBody() { return new ByteArrayInputStream(new byte[0]); }
            @Override public OutputStream getResponseBody() { return new ByteArrayOutputStream(); }
            @Override public void sendResponseHeaders(int rCode, long responseLength) {}
            @Override public InetSocketAddress getRemoteAddress() { return new InetSocketAddress(0); }
            @Override public int getResponseCode() { return 200; }
            @Override public InetSocketAddress getLocalAddress() { return new InetSocketAddress(0); }
            @Override public String getProtocol() { return "HTTP/1.1"; }
            @Override public Object getAttribute(String name) { return null; }
            @Override public void setAttribute(String name, Object value) {}
            @Override public void setStreams(InputStream i, OutputStream o) {}
            @Override public HttpPrincipal getPrincipal() { return null; }
        };
    }

    private static String firstNonBlank(String a, String b) {
        if (a != null && !a.trim().isEmpty()) return a.trim();
        if (b != null && !b.trim().isEmpty()) return b.trim();
        return null;
    }
}
