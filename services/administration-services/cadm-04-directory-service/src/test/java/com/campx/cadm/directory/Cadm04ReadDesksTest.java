package com.campx.cadm.directory;

import com.campx.cadm.directory.adapter.HodScopeAdapter;
import com.campx.cadm.directory.adapter.HrmSourceAdapter;
import com.campx.cadm.directory.adapter.SourceAdapterException;
import com.campx.cadm.directory.adapter.StudentSourceAdapter;
import com.campx.cadm.directory.audit.DurableAuditWriter;
import com.campx.cadm.directory.config.DatabaseConnectionManager;
import com.campx.cadm.directory.security.CollegeScopeGuard;
import com.campx.cadm.directory.service.Cadm04DomainService;
import org.junit.After;
import org.junit.Test;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.Assert.*;

public class Cadm04ReadDesksTest {

    private final UUID tenantId = UUID.randomUUID();
    private final UUID collegeId = UUID.randomUUID();
    private final UUID otherCollegeId = UUID.randomUUID();
    private final UUID userId = UUID.randomUUID();

    private CollegeScopeGuard.Scope scope(String roleCode) {
        return new CollegeScopeGuard.Scope(userId, tenantId, collegeId, roleCode, roleCode);
    }

    @After
    public void cleanup() {
        DurableAuditWriter.resetFaults();
    }

    @Test
    public void requiresMeaningfulSearchCriterionAndRejectsWildcard() {
        Cadm04DomainService svc = new Cadm04DomainService(
                new DatabaseConnectionManager(),
                new StudentSourceAdapter(),
                new HrmSourceAdapter(false),
                new HodScopeAdapter());
        String[] bad = {null, "", "a", "*", "%"};
        for (String q : bad) {
            try {
                svc.searchStudents(scope("R04"), q, null, 25);
                fail("Expected search criterion error for: " + q);
            } catch (SourceAdapterException ex) {
                assertEquals("CADM04_SEARCH_CRITERION_REQUIRED", ex.getErrorCode());
                assertEquals(400, ex.getHttpStatus());
            }
        }
    }

    @Test
    public void facultyRoleHasNoGeneralStudentBrowse() {
        Cadm04DomainService svc = new Cadm04DomainService(
                new DatabaseConnectionManager(),
                new StudentSourceAdapter(),
                new HrmSourceAdapter(false),
                new HodScopeAdapter());
        Map<String, Object> out = svc.searchStudents(scope("R10"), "asha", null, 25);
        assertTrue(((List<?>) out.get("items")).isEmpty());
        assertNotNull(out.get("scopeNotice"));
    }

    @Test
    public void hodFailsClosedWhenScopeEndpointUnavailable() {
        Cadm04DomainService svc = new Cadm04DomainService(
                new DatabaseConnectionManager(),
                new StudentSourceAdapter(),
                new HrmSourceAdapter(false),
                new HodScopeAdapter("http://127.0.0.1:59997", 200));
        try {
            svc.searchStudents(scope("R08"), "asha", null, 25);
            fail("Expected HOD fail-closed");
        } catch (SourceAdapterException ex) {
            assertEquals("CADM04_HOD_SCOPE_UNRESOLVED", ex.getErrorCode());
            assertEquals(403, ex.getHttpStatus());
        }
    }

    @Test
    public void searchFiltersInactiveAndCrossCollegeAndStripsT3T4() {
        final String stubPayload = "{\"items\":["
                + "{\"id\":\"" + UUID.randomUUID() + "\",\"enrollmentNo\":\"ENR-1\",\"displayName\":\"Active Student\","
                + "\"status\":\"ACTIVE\",\"collegeId\":\"" + collegeId + "\",\"primaryEmail\":\"active@college.edu\","
                + "\"dateOfBirth\":\"2004-01-01\",\"guardianName\":\"Hidden\",\"governmentId\":\"GOV-1\"},"
                + "{\"id\":\"" + UUID.randomUUID() + "\",\"enrollmentNo\":\"ENR-2\",\"displayName\":\"Withdrawn Student\","
                + "\"status\":\"WITHDRAWN\",\"collegeId\":\"" + collegeId + "\",\"primaryEmail\":\"w@college.edu\"},"
                + "{\"id\":\"" + UUID.randomUUID() + "\",\"enrollmentNo\":\"ENR-3\",\"displayName\":\"Other College\","
                + "\"status\":\"ACTIVE\",\"collegeId\":\"" + otherCollegeId + "\",\"primaryEmail\":\"other@college.edu\"}"
                + "],\"hasMore\":false,\"nextCursor\":null}";

        StudentSourceAdapter stubStudent = new StudentSourceAdapter("http://127.0.0.1:8093", 1000) {
            @Override
            public String searchActiveStudentsRaw(CollegeScopeGuard.Scope s, String search, String cursor, int limit) {
                assertEquals(100, limit); // verifies hard cap at 100
                return stubPayload;
            }
        };

        Cadm04DomainService svc = new Cadm04DomainService(
                new DatabaseConnectionManager(),
                stubStudent,
                new HrmSourceAdapter(false),
                new HodScopeAdapter()) {
            @Override
            public void auditAction(CollegeScopeGuard.Scope s, String action, String entityRef, String outcome, String note) {
                // No-op for unit test without live DB
            }
        };

        Map<String, Object> out = svc.searchStudents(scope("R04"), "Student", null, 250);
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> items = (List<Map<String, Object>>) out.get("items");
        assertEquals(1, items.size());
        Map<String, Object> row = items.get(0);
        assertEquals("ENR-1", row.get("enrollmentNo"));
        assertEquals("Student Module", row.get("sourceLabel"));
        assertNotNull(row.get("lastRefreshedAt"));
        assertFalse(row.containsKey("dateOfBirth"));
        assertFalse(row.containsKey("guardianName"));
        assertFalse(row.containsKey("governmentId"));
    }
}
