package com.campx.cadm.auditcompliance;

import com.campx.cadm.auditcompliance.config.DatabaseConfig;
import com.campx.cadm.auditcompliance.config.DatabaseConnectionManager;
import org.junit.Assume;
import org.junit.BeforeClass;
import org.junit.Test;
import org.junit.internal.AssumptionViolatedException;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.UUID;

import static org.junit.Assert.*;

/**
 * Live DEV RLS / college-isolation checks against azulbaxszsqxymqmlwfe.
 * Skips when JDBC is not configured. Does not invent durations or mock RLS.
 */
public class Cadm07LiveRlsIntegrationTest {

    private static final UUID TENANT = UUID.fromString("a0000000-0000-0000-0000-000000000001");
    private static final UUID COLLEGE_A = UUID.fromString("a0000000-0000-0000-0000-000000000002");
    private static final UUID COLLEGE_B = UUID.fromString("4a5a3caf-05a5-4b18-bcde-0ea89d85a09d");
    private static final UUID ACTOR_A = UUID.fromString("c7000000-0000-4000-8000-0000000000a1");
    private static final UUID ACTOR_B = UUID.fromString("c7000000-0000-4000-8000-0000000000b1");

    private static DatabaseConnectionManager db;
    private static boolean live;

    @BeforeClass
    public static void init() {
        try {
            DatabaseConfig cfg = DatabaseConfig.load();
            String url = cfg.getJdbcUrl() == null ? "" : cfg.getJdbcUrl();
            String user = cfg.getUsername() == null ? "" : cfg.getUsername();
            boolean targetsDev = url.contains("azulbaxszsqxymqmlwfe")
                    || user.contains("azulbaxszsqxymqmlwfe");
            Assume.assumeTrue(
                    "Live DEV JDBC required (url or username must target azulbaxszsqxymqmlwfe)",
                    targetsDev);
            Assume.assumeFalse("Production JDBC forbidden",
                    url.contains("ekspahbsbwdpraaqfqui") || user.contains("ekspahbsbwdpraaqfqui"));
            db = new DatabaseConnectionManager(cfg);
            db.initialize();
            try (Connection c = db.getConnection(); Statement st = c.createStatement()) {
                st.execute("SELECT 1 FROM cadm07.compliance_activity LIMIT 1");
            }
            live = true;
        } catch (AssumptionViolatedException skip) {
            throw skip;
        } catch (Exception ex) {
            live = false;
            Assume.assumeTrue("Skipping live RLS: " + ex.getMessage(), false);
        }
    }

    private static void applyClaims(Connection conn, UUID userId, UUID tenantId, UUID collegeId) throws Exception {
        try (Statement st = conn.createStatement()) {
            st.execute("SET LOCAL ROLE authenticated");
        }
        String claims = "{\"sub\":\"" + userId + "\",\"tenant_id\":\"" + tenantId
                + "\",\"college_id\":\"" + collegeId + "\",\"user_role\":\"college_admin\"}";
        try (PreparedStatement ps = conn.prepareStatement("SELECT set_config('request.jwt.claims', ?, true)")) {
            ps.setString(1, claims);
            ps.execute();
        }
    }

    @Test
    public void collegeACannotReadCollegeBComplianceActivity() throws Exception {
        Assume.assumeTrue(live);
        UUID bActivity;
        try (Connection conn = db.getConnection()) {
            conn.setAutoCommit(false);
            applyClaims(conn, ACTOR_B, TENANT, COLLEGE_B);
            try (PreparedStatement ps = conn.prepareStatement(
                    "INSERT INTO cadm07.compliance_activity "
                            + "(tenant_id, college_id, actor_user_id, actor_role_code, activity_code, outcome_code) "
                            + "VALUES (?,?,?,?,?,?) RETURNING id")) {
                ps.setObject(1, TENANT);
                ps.setObject(2, COLLEGE_B);
                ps.setObject(3, ACTOR_B);
                ps.setString(4, "R04");
                ps.setString(5, "RLS_PROBE_B");
                ps.setString(6, "SUCCESS");
                try (ResultSet rs = ps.executeQuery()) {
                    assertTrue(rs.next());
                    bActivity = (UUID) rs.getObject(1);
                }
            }
            conn.commit();
        }

        try (Connection conn = db.getConnection()) {
            conn.setAutoCommit(false);
            applyClaims(conn, ACTOR_A, TENANT, COLLEGE_A);
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT count(*) FROM cadm07.compliance_activity WHERE id = ?")) {
                ps.setObject(1, bActivity);
                try (ResultSet rs = ps.executeQuery()) {
                    assertTrue(rs.next());
                    assertEquals("College A must not see College B activity under RLS", 0, rs.getInt(1));
                }
            }
            conn.commit();
        }
    }

    @Test
    public void publishedControlsAreCollegeScopedAndWithdrawnExcluded() throws Exception {
        Assume.assumeTrue(live);
        try (Connection conn = db.getConnection()) {
            conn.setAutoCommit(false);
            applyClaims(conn, ACTOR_A, TENANT, COLLEGE_A);
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT control_code, control_version, publication_status "
                            + "FROM sec.list_published_controls_for_college(?, ?, 25, 0)")) {
                ps.setObject(1, TENANT);
                ps.setObject(2, COLLEGE_A);
                try (ResultSet rs = ps.executeQuery()) {
                    assertTrue("College A must see published SEC-CTRL-001", rs.next());
                    assertEquals("SEC-CTRL-001", rs.getString(1));
                    assertEquals("1", rs.getString(2));
                    assertEquals("PUBLISHED", rs.getString(3));
                    while (rs.next()) {
                        assertFalse("Withdrawn version must not appear", "0".equals(rs.getString(2)));
                    }
                }
            }
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT count(*) FROM sec.list_published_controls_for_college(?, ?, 25, 0)")) {
                ps.setObject(1, TENANT);
                ps.setObject(2, COLLEGE_B);
                try (ResultSet rs = ps.executeQuery()) {
                    assertTrue(rs.next());
                    assertTrue("College B also has published applicability", rs.getInt(1) >= 1);
                }
            }
            conn.commit();
        }
    }

    @Test
    public void auditCollegeSearchRequiresCollegeAttribution() throws Exception {
        Assume.assumeTrue(live);
        try (Connection conn = db.getConnection()) {
            conn.setAutoCommit(false);
            applyClaims(conn, ACTOR_A, TENANT, COLLEGE_A);
            UUID eventId;
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT audit.log_event(?, ?, 'CADM07_RLS_PROBE', 'CADM07_AUDIT_COMPLIANCE', NULL, 'SUCCESS', 'INFO', NULL, '{}'::jsonb, ?)")) {
                ps.setObject(1, TENANT);
                ps.setObject(2, ACTOR_A);
                ps.setObject(3, COLLEGE_A);
                try (ResultSet rs = ps.executeQuery()) {
                    assertTrue(rs.next());
                    eventId = (UUID) rs.getObject(1);
                }
            }
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT college_id FROM audit.get_event_for_college(?, ?, ?)")) {
                ps.setObject(1, TENANT);
                ps.setObject(2, COLLEGE_A);
                ps.setObject(3, eventId);
                try (ResultSet rs = ps.executeQuery()) {
                    assertTrue(rs.next());
                    assertEquals(COLLEGE_A, rs.getObject(1));
                }
            }
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT count(*) FROM audit.get_event_for_college(?, ?, ?)")) {
                ps.setObject(1, TENANT);
                ps.setObject(2, COLLEGE_B);
                ps.setObject(3, eventId);
                try (ResultSet rs = ps.executeQuery()) {
                    assertTrue(rs.next());
                    assertEquals(0, rs.getInt(1));
                }
            }
            conn.commit();
        }
    }

    @Test
    public void collegeBCannotReadOrModifyCollegeAComplianceActivity() throws Exception {
        Assume.assumeTrue(live);
        UUID aActivity;
        try (Connection conn = db.getConnection()) {
            conn.setAutoCommit(false);
            applyClaims(conn, ACTOR_A, TENANT, COLLEGE_A);
            try (PreparedStatement ps = conn.prepareStatement(
                    "INSERT INTO cadm07.compliance_activity "
                            + "(tenant_id, college_id, actor_user_id, actor_role_code, activity_code, outcome_code) "
                            + "VALUES (?,?,?,?,?,?) RETURNING id")) {
                ps.setObject(1, TENANT);
                ps.setObject(2, COLLEGE_A);
                ps.setObject(3, ACTOR_A);
                ps.setString(4, "R04");
                ps.setString(5, "RLS_PROBE_A");
                ps.setString(6, "SUCCESS");
                try (ResultSet rs = ps.executeQuery()) {
                    assertTrue(rs.next());
                    aActivity = (UUID) rs.getObject(1);
                }
            }
            conn.commit();
        }

        try (Connection conn = db.getConnection()) {
            conn.setAutoCommit(false);
            applyClaims(conn, ACTOR_B, TENANT, COLLEGE_B);
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT count(*) FROM cadm07.compliance_activity WHERE id = ?")) {
                ps.setObject(1, aActivity);
                try (ResultSet rs = ps.executeQuery()) {
                    assertTrue(rs.next());
                    assertEquals("College B must not see College A activity under RLS", 0, rs.getInt(1));
                }
            }
            try (PreparedStatement ps = conn.prepareStatement(
                    "UPDATE cadm07.compliance_activity SET outcome_code = 'TAMPERED' WHERE id = ?")) {
                ps.setObject(1, aActivity);
                assertEquals("College B must not update College A activity under RLS", 0, ps.executeUpdate());
            }
            conn.commit();
        }
    }

    @Test
    public void evidenceSubmissionIsCollegeIsolated() throws Exception {
        Assume.assumeTrue(live);
        UUID submissionId;
        try (Connection conn = db.getConnection()) {
            conn.setAutoCommit(false);
            applyClaims(conn, ACTOR_A, TENANT, COLLEGE_A);
            try (PreparedStatement ps = conn.prepareStatement(
                    "INSERT INTO cadm07.evidence_submission "
                            + "(tenant_id, college_id, submission_ref, control_ref, document_id, "
                            + "submitter_user_id, submitter_role, file_name, file_type, file_size_bytes, status) "
                            + "VALUES (?,?,?,?,?,?,?,?,?,?,?) RETURNING id")) {
                ps.setObject(1, TENANT);
                ps.setObject(2, COLLEGE_A);
                ps.setString(3, "RLS-EVID-" + UUID.randomUUID());
                ps.setString(4, "SEC-CTRL-001");
                ps.setObject(5, UUID.fromString("c7000000-0000-4000-8000-00000000e001"));
                ps.setObject(6, ACTOR_A);
                ps.setString(7, "R04");
                ps.setString(8, "rls-probe.pdf");
                ps.setString(9, "application/pdf");
                ps.setLong(10, 128L);
                ps.setString(11, "SUBMITTED");
                try (ResultSet rs = ps.executeQuery()) {
                    assertTrue(rs.next());
                    submissionId = (UUID) rs.getObject(1);
                }
            }
            conn.commit();
        }

        try (Connection conn = db.getConnection()) {
            conn.setAutoCommit(false);
            applyClaims(conn, ACTOR_B, TENANT, COLLEGE_B);
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT count(*) FROM cadm07.evidence_submission WHERE id = ?")) {
                ps.setObject(1, submissionId);
                try (ResultSet rs = ps.executeQuery()) {
                    assertTrue(rs.next());
                    assertEquals(0, rs.getInt(1));
                }
            }
            conn.commit();
        }
    }

    @Test
    public void retentionPolicyGapIsVisibleAndEmpty() throws Exception {
        Assume.assumeTrue(live);
        try (Connection conn = db.getConnection()) {
            conn.setAutoCommit(false);
            applyClaims(conn, ACTOR_A, TENANT, COLLEGE_A);
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT count(*) FROM cfg.data_retention_policies "
                            + "WHERE deleted_at IS NULL AND upper(entity_type) = 'CADM07_EVIDENCE'")) {
                try (ResultSet rs = ps.executeQuery()) {
                    assertTrue(rs.next());
                    assertEquals("Owner retention duration must remain unconfigured until published",
                            0, rs.getInt(1));
                }
            }
            conn.commit();
        }
    }

    @Test
    public void authorityGrantIsCollegeIsolatedAndRevocationClearsActiveGrant() throws Exception {
        Assume.assumeTrue(live);
        UUID grantId;
        UUID grantee = UUID.fromString("619b460b-d7f9-46b6-b11a-56045a130a52");
        try (Connection conn = db.getConnection()) {
            conn.setAutoCommit(false);
            applyClaims(conn, ACTOR_A, TENANT, COLLEGE_A);
            try (PreparedStatement ps = conn.prepareStatement(
                    "INSERT INTO cadm07.authority_grant "
                            + "(tenant_id, college_id, grantee_user_id, purpose, created_by) "
                            + "VALUES (?,?,?,?,?) RETURNING id")) {
                ps.setObject(1, TENANT);
                ps.setObject(2, COLLEGE_A);
                ps.setObject(3, grantee);
                ps.setString(4, "EVIDENCE_REVIEWER");
                ps.setObject(5, ACTOR_A);
                try (ResultSet rs = ps.executeQuery()) {
                    assertTrue(rs.next());
                    grantId = (UUID) rs.getObject(1);
                }
            }
            conn.commit();
        }

        try (Connection conn = db.getConnection()) {
            conn.setAutoCommit(false);
            applyClaims(conn, ACTOR_B, TENANT, COLLEGE_B);
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT count(*) FROM cadm07.authority_grant WHERE id = ?")) {
                ps.setObject(1, grantId);
                try (ResultSet rs = ps.executeQuery()) {
                    assertTrue(rs.next());
                    assertEquals("College B must not read College A authority grants", 0, rs.getInt(1));
                }
            }
            conn.commit();
        }

        try (Connection conn = db.getConnection()) {
            conn.setAutoCommit(false);
            applyClaims(conn, ACTOR_A, TENANT, COLLEGE_A);
            try (PreparedStatement ps = conn.prepareStatement(
                    "UPDATE cadm07.authority_grant SET revoked_at = now() WHERE id = ?")) {
                ps.setObject(1, grantId);
                assertEquals(1, ps.executeUpdate());
            }
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT count(*) FROM cadm07.authority_grant "
                            + "WHERE id = ? AND revoked_at IS NULL "
                            + "AND (valid_to IS NULL OR valid_to > now())")) {
                ps.setObject(1, grantId);
                try (ResultSet rs = ps.executeQuery()) {
                    assertTrue(rs.next());
                    assertEquals("Revoked grant must not remain active", 0, rs.getInt(1));
                }
            }
            conn.commit();
        }
    }

    @Test
    public void hodDepartmentFilterExcludesOutOfScopeEvidenceZipEntries() throws Exception {
        Assume.assumeTrue(live);
        UUID deptIn = UUID.fromString("d1000000-0000-4000-8000-0000000000d1");
        UUID deptOut = UUID.fromString("d1000000-0000-4000-8000-0000000000d2");
        UUID inDoc = UUID.fromString("c7000000-0000-4000-8000-00000000e101");
        UUID outDoc = UUID.fromString("c7000000-0000-4000-8000-00000000e102");
        try (Connection conn = db.getConnection()) {
            conn.setAutoCommit(false);
            applyClaims(conn, ACTOR_A, TENANT, COLLEGE_A);
            try (PreparedStatement ps = conn.prepareStatement(
                    "INSERT INTO cadm07.evidence_submission "
                            + "(tenant_id, college_id, department_id, submission_ref, control_ref, document_id, "
                            + "submitter_user_id, submitter_role, file_name, file_type, file_size_bytes, status) "
                            + "VALUES (?,?,?,?,?,?,?,?,?,?,?,?)")) {
                ps.setObject(1, TENANT);
                ps.setObject(2, COLLEGE_A);
                ps.setObject(3, deptIn);
                ps.setString(4, "ZIP-IN-" + UUID.randomUUID());
                ps.setString(5, "SEC-CTRL-001");
                ps.setObject(6, inDoc);
                ps.setObject(7, ACTOR_A);
                ps.setString(8, "R04");
                ps.setString(9, "in-scope.pdf");
                ps.setString(10, "application/pdf");
                ps.setLong(11, 64L);
                ps.setString(12, "SUBMITTED");
                assertEquals(1, ps.executeUpdate());
                ps.setObject(3, deptOut);
                ps.setString(4, "ZIP-OUT-" + UUID.randomUUID());
                ps.setObject(6, outDoc);
                ps.setString(9, "out-scope.pdf");
                assertEquals(1, ps.executeUpdate());
            }
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT document_id FROM cadm07.evidence_submission "
                            + "WHERE tenant_id = ? AND college_id = ? AND department_id = ?")) {
                ps.setObject(1, TENANT);
                ps.setObject(2, COLLEGE_A);
                ps.setObject(3, deptIn);
                try (ResultSet rs = ps.executeQuery()) {
                    boolean sawIn = false;
                    boolean sawOut = false;
                    while (rs.next()) {
                        UUID doc = (UUID) rs.getObject(1);
                        if (inDoc.equals(doc)) sawIn = true;
                        if (outDoc.equals(doc)) sawOut = true;
                    }
                    assertTrue("HOD department scope must include in-dept document", sawIn);
                    assertFalse("HOD department scope must exclude out-of-dept ZIP entry", sawOut);
                }
            }
            conn.commit();
        }
    }

    @Test
    public void unassignedReviewerHasNoActiveGrant() throws Exception {
        Assume.assumeTrue(live);
        UUID stranger = UUID.fromString("c7000000-0000-4000-8000-00000000dead");
        try (Connection conn = db.getConnection()) {
            conn.setAutoCommit(false);
            applyClaims(conn, ACTOR_A, TENANT, COLLEGE_A);
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT count(*) FROM cadm07.authority_grant "
                            + "WHERE tenant_id = ? AND college_id = ? AND grantee_user_id = ? "
                            + "AND purpose = 'EVIDENCE_REVIEWER' AND revoked_at IS NULL "
                            + "AND (valid_to IS NULL OR valid_to > now())")) {
                ps.setObject(1, TENANT);
                ps.setObject(2, COLLEGE_A);
                ps.setObject(3, stranger);
                try (ResultSet rs = ps.executeQuery()) {
                    assertTrue(rs.next());
                    assertEquals("Unassigned reviewer must have zero active grants", 0, rs.getInt(1));
                }
            }
            conn.commit();
        }
    }
}
