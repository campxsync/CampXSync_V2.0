package com.campx.cadm.integration;

import com.campx.cadm.integration.courseimport.CourseCsvIntake;
import com.campx.cadm.integration.courseimport.CourseImportContract;
import com.campx.cadm.integration.courseimport.CourseImportGatewayClient;
import com.campx.cadm.integration.security.Cadm08FeatureFlags;
import com.campx.cadm.integration.security.Cadm08PermissionDeniedException;
import com.campx.cadm.integration.security.Cadm08PermissionMatrix;
import com.campx.cadm.integration.security.CollegeScopeGuard;
import com.campx.cadm.integration.service.Cadm08DomainService;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

/**
 * Prompt 7 unit coverage: CSV intake, R05 start gate, R04 denial reason, unavailable destination.
 */
public class Cadm08CourseImportUnitTest {

    private Cadm08DomainService service;
    private CourseImportGatewayClient client;

    @Before
    public void setUp() {
        Cadm08FeatureFlags.clearTestOverrides();
        Cadm08FeatureFlags.setTestOverrides(Boolean.FALSE, Boolean.TRUE, Boolean.TRUE);
        System.setProperty("campx.cadm08.allowlist", "R04,R05");
        client = new CourseImportGatewayClient("http://127.0.0.1:9", 500);
        service = new Cadm08DomainService(null, client);
        service.setDbPermissionCheckEnabled(false);
    }

    @After
    public void tearDown() {
        Cadm08FeatureFlags.clearTestOverrides();
        System.clearProperty("campx.cadm08.allowlist");
    }

    @Test
    public void principalCanStartCourseImportAndR04Cannot() {
        assertTrue(Cadm08PermissionMatrix.canStartCourseCatalogueImport("R05"));
        assertTrue(Cadm08PermissionMatrix.allows("R05", Cadm08PermissionMatrix.IMPORT));
        assertFalse(Cadm08PermissionMatrix.canStartCourseCatalogueImport("R04"));
        assertTrue(Cadm08PermissionMatrix.allows("R04", Cadm08PermissionMatrix.MANAGE));
        assertFalse(Cadm08PermissionMatrix.allows("R05", Cadm08PermissionMatrix.MANAGE));
        assertFalse(Cadm08PermissionMatrix.allows("R05", Cadm08PermissionMatrix.CONNECTOR_MANAGE));
    }

    @Test
    public void catalogueShowsEntryWithR04DenialReason() {
        CollegeScopeGuard.Scope r04 = scope("R04");
        Map<String, Object> cat = service.catalogue(r04);
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> items = (List<Map<String, Object>>) cat.get("items");
        assertEquals(1, items.size());
        assertEquals(CourseImportContract.INTEGRATION_CODE, items.get(0).get("code"));
        assertEquals(Boolean.FALSE, items.get(0).get("canStart"));
        assertEquals(Cadm08PermissionMatrix.MSG_COURSE_IMPORT_NEEDS_WRITE, items.get(0).get("startDeniedReason"));
    }

    @Test
    public void csvIntakeRejectsOverLimitAndFormula() {
        StringBuilder sb = new StringBuilder("courseCode,courseName,departmentId,totalCredits\n");
        for (int i = 0; i < CourseImportContract.maxRows() + 1; i++) {
            sb.append("C").append(i).append(",Name,11111111-1111-1111-1111-111111111111,3\n");
        }
        try {
            CourseCsvIntake.parse(sb.toString());
            fail("expected over-limit");
        } catch (CourseCsvIntake.IntakeException ex) {
            assertEquals("CADM08_CSV_TOO_MANY_ROWS", ex.getErrorCode());
        }
        try {
            CourseCsvIntake.parse("courseCode,courseName,departmentId,totalCredits\n=cmd,Name,11111111-1111-1111-1111-111111111111,3\n");
            fail("expected formula");
        } catch (CourseCsvIntake.IntakeException ex) {
            assertEquals("CADM08_CSV_FORMULA", ex.getErrorCode());
        }
    }

    @Test
    public void r04CannotStartCourseImportApi() {
        CollegeScopeGuard.Scope r04 = scope("R04");
        Map<String, Object> body = new HashMap<String, Object>();
        body.put("csvText", "courseCode,courseName,departmentId,totalCredits\nCS1,N,11111111-1111-1111-1111-111111111111,3\n");
        try {
            service.courseImportIntakeCheck(r04, body);
            fail("expected denial");
        } catch (Cadm08PermissionDeniedException ex) {
            assertTrue(ex.getMessage().contains("course-write"));
        }
    }

    @Test
    public void destinationUnavailableSurfacesPlainMessage() {
        client.setForceUnavailable(true);
        CollegeScopeGuard.Scope r05 = scope("R05");
        Map<String, Object> body = new LinkedHashMap<String, Object>();
        body.put("csvText", "courseCode,courseName,departmentId,totalCredits\nCS1,N,11111111-1111-1111-1111-111111111111,3\n");
        try {
            service.courseImportValidate(r05, body, "Bearer unused");
            fail("expected unavailable");
        } catch (CourseImportGatewayClient.DestinationException ex) {
            assertEquals("CADM08_SOURCE_UNAVAILABLE", ex.getErrorCode());
            assertEquals("source unavailable", ex.getMessage());
        }
    }

    private static CollegeScopeGuard.Scope scope(String role) {
        return CollegeScopeGuard.resolve(
                UUID.fromString("c05a0000-0000-4000-8000-000000000005").toString(),
                UUID.fromString("a0000000-0000-0000-0000-000000000001").toString(),
                UUID.fromString("a0000000-0000-0000-0000-000000000002").toString(),
                role,
                null,
                null);
    }
}
