package com.campx.cadm.integration;

import com.campx.cadm.integration.allowlist.FirstReleaseAllowlist;
import com.campx.cadm.integration.fixture.SyntheticFixtureCatalog;
import com.campx.cadm.integration.security.Cadm08FeatureFlags;
import com.campx.cadm.integration.security.Cadm08PermissionDeniedException;
import com.campx.cadm.integration.security.Cadm08PermissionMatrix;
import com.campx.cadm.integration.security.Cadm08SafeErrors;
import com.campx.cadm.integration.security.CollegeScopeGuard;
import com.campx.cadm.integration.service.Cadm08DomainService;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.Assert.*;

/** S2 submission, export denial, history SWITCH-OFF (US-022..026, US-030..031, US-038..045, US-047, US-049..051). */
public class Cadm08SubmissionAndHistoryTest {

    private Cadm08DomainService service;
    private CollegeScopeGuard.Scope adminScope;
    private CollegeScopeGuard.Scope principalScope;

    @Before
    public void setUp() {
        FirstReleaseAllowlist.setTestOverrideAllowlist("R04,R05,R31");
        Cadm08FeatureFlags.setTestOverrides(Boolean.TRUE, Boolean.FALSE, Boolean.FALSE);
        service = new Cadm08DomainService(null);
        service.setDbPermissionCheckEnabled(false);
        String tenant = UUID.randomUUID().toString();
        String college = UUID.randomUUID().toString();
        adminScope = CollegeScopeGuard.resolve(UUID.randomUUID().toString(), tenant, college, "R04", null, null);
        principalScope = CollegeScopeGuard.resolve(UUID.randomUUID().toString(), tenant, college, "R05", null, null);
    }

    @After
    public void tearDown() {
        FirstReleaseAllowlist.clearTestOverrideAllowlist();
        Cadm08FeatureFlags.clearTestOverrides();
    }

    @Test
    public void us022_023_fixtureImportShowsIntakeAndDestinationAccepted() {
        Map<String, Object> body = new HashMap<String, Object>();
        body.put("contractCode", SyntheticFixtureCatalog.IMPORT_REQUEST);
        Map<String, Object> out = service.submitFixtureImport(adminScope, body);
        assertEquals("VALIDATED", out.get("intakeStatus"));
        assertEquals("ACCEPTED", out.get("destinationStatus"));
        assertEquals(Boolean.FALSE, out.get("historySaved"));
        @SuppressWarnings("unchecked")
        Map<String, Object> dest = (Map<String, Object>) out.get("destination");
        assertEquals(SyntheticFixtureCatalog.DESTINATION_RESPONSE, dest.get("adapter"));
    }

    @Test
    public void us030_031_historyEmptyMessageWhenSwitchOff() {
        Map<String, Object> hist = service.history(adminScope);
        assertEquals(Cadm08DomainService.MSG_HISTORY_EMPTY, hist.get("message"));
        assertEquals(Boolean.FALSE, hist.get("historyEnabled"));
        assertTrue(((List<?>) hist.get("items")).isEmpty());
    }

    @Test
    public void us032_034_035_exportBlockedWithIadm05Reason() {
        Map<String, Object> exp = service.exportStatus(adminScope);
        assertEquals(Boolean.FALSE, exp.get("exportEnabled"));
        assertTrue(String.valueOf(exp.get("reason")).contains("IADM-05"));
    }

    @Test
    public void us025_principalHasImportButNotManage_r04CannotStartCourseImport() {
        // Prompt 7 Option A: R05 holds cadm08.import; R04 cannot start course-catalogue import.
        assertTrue(Cadm08PermissionMatrix.allows("R05", Cadm08PermissionMatrix.IMPORT));
        assertFalse(Cadm08PermissionMatrix.allows("R05", Cadm08PermissionMatrix.MANAGE));
        assertTrue(Cadm08PermissionMatrix.canStartCourseCatalogueImport(principalScope.roleCode));
        assertFalse(Cadm08PermissionMatrix.canStartCourseCatalogueImport("R04"));
        Map<String, Object> body = new HashMap<String, Object>();
        body.put("contractCode", SyntheticFixtureCatalog.IMPORT_REQUEST);
        Map<String, Object> out = service.submitFixtureImport(principalScope, body);
        assertEquals(Boolean.TRUE, out.get("httpSuccess"));
    }

    @Test
    public void us044_safeErrorsStripSensitiveFragments() {
        String sanitized = Cadm08SafeErrors.sanitize("SQLException password=secret jdbc:postgresql://host/db");
        assertFalse(sanitized.toLowerCase().contains("password"));
        assertFalse(sanitized.toLowerCase().contains("jdbc"));
    }

    @Test
    public void us047_noKafkaClaimInHealth() {
        Map<String, Object> health = service.health();
        assertEquals("UP", health.get("status"));
        assertFalse(health.containsKey("kafka"));
        assertFalse(health.containsKey("queue"));
        assertEquals(Boolean.FALSE, health.get("realFlowsEnabled"));
    }
}
