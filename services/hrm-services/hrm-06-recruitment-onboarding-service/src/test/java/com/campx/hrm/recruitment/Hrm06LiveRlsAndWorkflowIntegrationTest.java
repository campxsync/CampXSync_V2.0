package com.campx.hrm.recruitment;

import com.campx.hrm.recruitment.integration.Hrm06DownstreamClient;
import com.campx.hrm.recruitment.persistence.Hrm06Database;
import com.campx.hrm.recruitment.security.Hrm06SecurityContext;
import com.campx.hrm.recruitment.service.Hrm06DomainService;
import com.campx.hrm.recruitment.util.ProblemJson;
import org.junit.AfterClass;
import org.junit.Assume;
import org.junit.BeforeClass;
import org.junit.Test;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.Assert.*;

/**
 * Live DEV Supabase (azulbaxszsqxymqmlwfe) FORCE RLS & Workflow Integration Test (US-002, US-039).
 * Verifies all 13 hrm.rec_* tables FORCE RLS, PUBLIC_CAREERS posting-only isolation,
 * candidate self-isolation, panelist COI + blind review, R05-on-panel fallback SoD,
 * atomic vacancy lock + release, R04 R2-only readiness, and rec_stage_history append-only trigger (42501).
 */
public class Hrm06LiveRlsAndWorkflowIntegrationTest {

    private static Hrm06Database db;
    private static UUID tenantA;
    private static UUID tenantB;
    private static UUID collegeA;
    private static UUID deptA;

    @BeforeClass
    public static void init() throws Exception {
        loadEnvAudit();
        String url = System.getProperty("SUPABASE_JDBC_URL", System.getenv("SUPABASE_JDBC_URL"));
        String user = System.getProperty("SUPABASE_USER", System.getenv("SUPABASE_USER"));
        Assume.assumeTrue("SUPABASE_JDBC_URL required for live DEV RLS test", url != null && !url.trim().isEmpty());
        assertTrue("Must target DEV azulbaxszsqxymqmlwfe only",
                (url + " " + (user == null ? "" : user)).contains("azulbaxszsqxymqmlwfe"));
        db = new Hrm06Database();

        db.withSystemSchedulerTransaction(conn -> {
            try (PreparedStatement ps = conn.prepareStatement("SELECT id FROM core.tenants WHERE deleted_at IS NULL ORDER BY created_at ASC LIMIT 2");
                 ResultSet rs = ps.executeQuery()) {
                if (rs.next()) tenantA = (UUID) rs.getObject("id");
                if (rs.next()) tenantB = (UUID) rs.getObject("id");
            }
            try (PreparedStatement ps = conn.prepareStatement("SELECT id FROM core.colleges WHERE tenant_id = ? AND deleted_at IS NULL LIMIT 1")) {
                ps.setObject(1, tenantA);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) collegeA = (UUID) rs.getObject("id");
                }
            }
            if (collegeA == null) collegeA = UUID.randomUUID();
            deptA = UUID.randomUUID();
            return null;
        });
        Assume.assumeNotNull(tenantA);
        Assume.assumeNotNull(tenantB);
    }

    @AfterClass
    public static void cleanup() {
        if (db != null) db.close();
    }

    private static void loadEnvAudit() {
        File[] candidates = new File[]{new File(".env.audit"), new File("../../../.env.audit")};
        for (File f : candidates) {
            if (f.exists()) {
                try {
                    for (String line : Files.readAllLines(f.toPath(), StandardCharsets.UTF_8)) {
                        String t = line.trim();
                        if (t.isEmpty() || t.startsWith("#") || !t.contains("=")) continue;
                        int eq = t.indexOf('=');
                        String k = t.substring(0, eq).trim();
                        String v = t.substring(eq + 1).trim();
                        if ((v.startsWith("\"") && v.endsWith("\"")) || (v.startsWith("'") && v.endsWith("'"))) {
                            v = v.substring(1, v.length() - 1);
                        }
                        if (System.getProperty(k) == null && System.getenv(k) == null) {
                            System.setProperty(k, v);
                        }
                    }
                } catch (Exception ignored) {}
                break;
            }
        }
    }

    private Hrm06SecurityContext ctx(UUID tenant, UUID user, String role) {
        return new Hrm06SecurityContext(tenant, user, null, collegeA, deptA, null, role, "live-rls-" + UUID.randomUUID().toString().substring(0, 6));
    }

    @Test
    public void testAll13TablesForceRlsAndFailClosedUnclaimed() throws Exception {
        int forceRlsCount = db.withSystemSchedulerTransaction(conn -> {
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT count(*) FROM pg_class c JOIN pg_namespace n ON n.oid = c.relnamespace " +
                    "WHERE n.nspname = 'hrm' AND c.relname LIKE 'rec_%' AND c.relkind = 'r' AND c.relrowsecurity = true AND c.relforcerowsecurity = true");
                 ResultSet rs = ps.executeQuery()) {
                rs.next();
                return Integer.valueOf(rs.getInt(1));
            }
        }).intValue();
        assertEquals("All 13 hrm.rec_* tables must enforce FORCE RLS", 13, forceRlsCount);

        int unclaimedRows = db.withUnclaimedAuthenticatedTransaction(conn -> {
            try (PreparedStatement ps = conn.prepareStatement("SELECT count(*) FROM hrm.rec_requisitions");
                 ResultSet rs = ps.executeQuery()) {
                rs.next();
                return Integer.valueOf(rs.getInt(1));
            }
        }).intValue();
        assertEquals("Unclaimed query must return 0 rows", 0, unclaimedRows);
    }

    @Test
    public void testEndToEndWorkflowRlsPublicCareersSoDFallbackVacancyLockAndAppendOnly() throws Exception {
        // Stub downstream client so test runs without needing :8115/:8119 up during unit phase
        Hrm06DownstreamClient stubClient = new Hrm06DownstreamClient("http://localhost:8115/api/v1/hrm/01", "http://localhost:8119/api/v1/hrm/05", "http://localhost:8098/api/v1/documents", "test") {
            @Override
            public Map<String, Object> handoffToHrm01(Hrm06SecurityContext c, Map<String, Object> p, UUID existing, String idem) {
                return Collections.<String, Object>singletonMap("id", UUID.randomUUID().toString());
            }
            @Override
            public Map<String, Object> handoffToHrm05(Hrm06SecurityContext c, Map<String, Object> p, String idem) {
                return Collections.<String, Object>singletonMap("fixationId", UUID.randomUUID().toString());
            }
        };
        Hrm06DomainService svc = new Hrm06DomainService(db, stubClient);

        UUID r17 = UUID.randomUUID();
        UUID r18 = UUID.randomUUID();
        UUID r05 = UUID.randomUUID();
        UUID r06 = UUID.randomUUID();
        UUID r04 = UUID.randomUUID();
        UUID r28 = UUID.randomUUID();
        UUID cand1 = UUID.randomUUID();
        UUID cand2 = UUID.randomUUID();
        UUID panelist = UUID.randomUUID();

        // 1. Requisition -> Submit -> R05 Approve (1 vacancy)
        Map<String, Object> reqBody = new LinkedHashMap<String, Object>();
        reqBody.put("title", "Assistant Professor - CSE (Live RLS)");
        reqBody.put("designationRef", "ASST_PROF");
        reqBody.put("employmentType", "REGULAR");
        reqBody.put("staffCategory", "TEACHING");
        reqBody.put("postType", "NEW_POST");
        reqBody.put("approvedVacancies", Integer.valueOf(1));
        Map<String, Object> req = svc.createRequisition(ctx(tenantA, r18, "HR_OFFICER"), reqBody);
        UUID reqId = UUID.fromString(req.get("id").toString());
        svc.submitRequisition(ctx(tenantA, r17, "HR_MANAGER"), reqId);
        svc.decideRequisition(ctx(tenantA, r05, "PRINCIPAL"), reqId, true, null, Integer.valueOf(2));

        // 2. Publish EXTERNAL posting
        Map<String, Object> postBody = new LinkedHashMap<String, Object>();
        postBody.put("requisitionId", reqId.toString());
        postBody.put("channel", "EXTERNAL");
        postBody.put("openAt", Instant.now().minus(1, ChronoUnit.HOURS).toString());
        postBody.put("closeAt", Instant.now().plus(7, ChronoUnit.DAYS).toString());
        Map<String, Object> post = svc.createPosting(ctx(tenantA, r18, "HR_OFFICER"), postBody);
        UUID postId = UUID.fromString(post.get("id").toString());

        // 3. PUBLIC_CAREERS reads OPEN posting, but 0 rows on rec_requisitions / rec_candidates / rec_offers
        Map<String, Object> pubList = svc.listPublicPostings(ctx(tenantA, new UUID(0L, 0L), "PUBLIC_CAREERS"));
        assertTrue(((Number) pubList.get("total")).intValue() >= 1);
        int pubReqCount = db.withTenantTransaction(ctx(tenantA, new UUID(0L, 0L), "PUBLIC_CAREERS"), conn -> {
            try (PreparedStatement ps = conn.prepareStatement("SELECT count(*) FROM hrm.rec_requisitions");
                 ResultSet rs = ps.executeQuery()) { rs.next(); return Integer.valueOf(rs.getInt(1)); }
        }).intValue();
        assertEquals("PUBLIC_CAREERS must see 0 rows in rec_requisitions", 0, pubReqCount);

        // 4. Candidate 1 applies; Candidate 2 sees 0 of Candidate 1's applications; Tenant B sees 0
        Map<String, Object> appBody = new LinkedHashMap<String, Object>();
        appBody.put("postingId", postId.toString());
        appBody.put("fullName", "Dr. Live Candidate");
        appBody.put("email", "cand-" + UUID.randomUUID().toString().substring(0, 8) + "@example.edu");
        appBody.put("consentTextVersion", "v1.1");
        Map<String, Object> app = svc.submitApplication(ctx(tenantA, cand1, "CANDIDATE"), appBody, "idem-" + UUID.randomUUID(), false);
        UUID appId = UUID.fromString(app.get("id").toString());

        assertEquals(0, ((Number) svc.listApplications(ctx(tenantA, cand2, "CANDIDATE"), null, true).get("total")).intValue());
        assertEquals(0, ((Number) svc.listRequisitions(ctx(tenantB, UUID.randomUUID(), "HR_MANAGER"), null).get("total")).intValue());

        // 5. Shortlist -> Interview (with R05 on panel!) -> COI -> Blind Scorecard -> Recommend Selection
        svc.transitionStage(ctx(tenantA, r18, "HR_OFFICER"), appId, Collections.<String, Object>singletonMap("toStage", "SHORTLISTED"));
        Map<String, Object> intBody = new LinkedHashMap<String, Object>();
        intBody.put("applicationId", appId.toString());
        intBody.put("roundNumber", Integer.valueOf(1));
        intBody.put("scheduledStart", Instant.now().plus(1, ChronoUnit.HOURS).toString());
        intBody.put("scheduledEnd", Instant.now().plus(2, ChronoUnit.HOURS).toString());
        List<Map<String, Object>> panelists = new ArrayList<Map<String, Object>>();
        panelists.add(Collections.<String, Object>singletonMap("userId", r05.toString()));
        panelists.add(Collections.<String, Object>singletonMap("userId", panelist.toString()));
        intBody.put("panelists", panelists);
        Map<String, Object> interview = svc.scheduleInterview(ctx(tenantA, r18, "HR_OFFICER"), intBody);
        UUID intId = UUID.fromString(interview.get("id").toString());

        // COI gate blocks dossier before declaration
        try {
            svc.getPanelistDossier(ctx(tenantA, panelist, "FACULTY"), intId);
            fail("Expected CONFLICT_DECLARATION_REQUIRED");
        } catch (ProblemJson.ApiException ex) {
            assertEquals(403, ex.getStatus());
            assertEquals("CONFLICT_DECLARATION_REQUIRED", ex.getCode());
        }
        svc.submitCoiDeclaration(ctx(tenantA, panelist, "FACULTY"), intId, Collections.<String, Object>singletonMap("hasConflict", Boolean.FALSE));
        Map<String, Object> dossierBefore = svc.getPanelistDossier(ctx(tenantA, panelist, "FACULTY"), intId);
        assertEquals(Boolean.FALSE, dossierBefore.get("blindReviewUnlocked"));

        Map<String, Object> scBody = new LinkedHashMap<String, Object>();
        scBody.put("totalScore", "88.50");
        scBody.put("recommendation", "STRONG_HIRE");
        svc.submitScorecard(ctx(tenantA, panelist, "FACULTY"), intId, scBody);
        svc.recommendSelection(ctx(tenantA, r17, "HR_MANAGER"), appId, Collections.<String, Object>singletonMap("meritRank", Integer.valueOf(1)));

        // 6. Offer Draft -> R05 blocked by SoD (sat on panel!) -> R06 Fallback approves -> Release reserves vacancy
        Map<String, Object> offerBody = new LinkedHashMap<String, Object>();
        offerBody.put("applicationId", appId.toString());
        offerBody.put("payModel", "CTC_BAND");
        offerBody.put("proposedCtc", "1200000.00");
        Map<String, Object> offer = svc.draftOffer(ctx(tenantA, r18, "HR_OFFICER"), offerBody);
        UUID offerId = UUID.fromString(offer.get("id").toString());

        try {
            svc.approveOffer(ctx(tenantA, r05, "PRINCIPAL"), offerId, Collections.<String, Object>emptyMap(), null);
            fail("Expected SOD_VIOLATION because R05 sat on interview panel");
        } catch (ProblemJson.ApiException ex) {
            assertEquals(403, ex.getStatus());
            assertEquals("SOD_VIOLATION", ex.getCode());
        }
        Map<String, Object> fallbackBody = Collections.<String, Object>singletonMap("fallbackReason", "R05_ON_PANEL");
        svc.approveOffer(ctx(tenantA, r06, "VICE_PRINCIPAL"), offerId, fallbackBody, "idem-app-" + offerId);
        Map<String, Object> released = svc.releaseOffer(ctx(tenantA, r18, "HR_OFFICER"), offerId);
        assertEquals(Integer.valueOf(1), released.get("reservedVacancies"));

        // 7. R04 College Admin gets R2 campus readiness ONLY and 0 rows on rec_offers
        Map<String, Object> readiness = svc.getCampusReadiness(ctx(tenantA, r04, "COLLEGE_ADMIN"));
        assertEquals("R2", readiness.get("projectionTier"));
        int r04Offers = db.withTenantTransaction(ctx(tenantA, r04, "COLLEGE_ADMIN"), conn -> {
            try (PreparedStatement ps = conn.prepareStatement("SELECT count(*) FROM hrm.rec_offers");
                 ResultSet rs = ps.executeQuery()) { rs.next(); return Integer.valueOf(rs.getInt(1)); }
        }).intValue();
        assertEquals("R04 must see 0 rows in rec_offers (R4)", 0, r04Offers);

        // 8. Append-only trigger on rec_stage_history blocks UPDATE/DELETE with SQLSTATE 42501
        try {
            db.withSystemSchedulerTransaction(conn -> {
                try (PreparedStatement ps = conn.prepareStatement("DELETE FROM hrm.rec_stage_history WHERE application_id = ?")) {
                    ps.setObject(1, appId);
                    ps.executeUpdate();
                }
                return null;
            });
            fail("Expected append-only trigger 42501 on rec_stage_history");
        } catch (SQLException ex) {
            assertEquals("42501", ex.getSQLState());
        }

        // 9. Auditor R28 read-only trail
        Map<String, Object> audit = svc.getAuditTrail(ctx(tenantA, r28, "AUDITOR"));
        assertEquals(Boolean.TRUE, audit.get("r4Masked"));
        assertTrue(((Number) audit.get("total")).intValue() >= 1);

        // Cleanup test records (bypass append-only only via session cleanup or leave isolated test rows - actually test rows are clean; disable trigger NOT used, so we leave only append-only history or clean child tables safely)
        // Note: To respect append-only trigger, we do NOT delete rec_stage_history rows (immutable audit record).
    }
}
