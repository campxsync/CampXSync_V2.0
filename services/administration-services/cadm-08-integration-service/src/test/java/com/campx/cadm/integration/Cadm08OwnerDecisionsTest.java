package com.campx.cadm.integration;

import com.campx.cadm.integration.allowlist.FirstReleaseAllowlist;
import com.campx.cadm.integration.fixture.SyntheticFixtureCatalog;
import com.campx.cadm.integration.security.Cadm08FeatureFlags;
import com.campx.cadm.integration.security.Cadm08PermissionDeniedException;
import com.campx.cadm.integration.security.Cadm08PermissionMatrix;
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

/**
 * Owner decisions 2026-12-07: history save, export owner (doc-only), allowlist R04+R05.
 * US-041 Saved history (metadata only); US-043 History isolated per college; Decision 4 allowlist.
 */
public class Cadm08OwnerDecisionsTest {

    private static final String SECRET_MARKER = "SECRET_MARKER_CADM08_PROOF_NEVER_PERSIST";

    private Cadm08DomainService service;
    private String tenant;
    private String collegeA;
    private String collegeB;
    private CollegeScopeGuard.Scope adminA;
    private CollegeScopeGuard.Scope adminB;
    private CollegeScopeGuard.Scope principalA;

    @Before
    public void setUp() {
        FirstReleaseAllowlist.setTestOverrideAllowlist("R04,R05");
        Cadm08FeatureFlags.setTestOverrides(Boolean.TRUE, Boolean.TRUE, Boolean.FALSE);
        service = new Cadm08DomainService(null);
        service.setDbPermissionCheckEnabled(false);
        tenant = UUID.randomUUID().toString();
        collegeA = UUID.randomUUID().toString();
        collegeB = UUID.randomUUID().toString();
        adminA = CollegeScopeGuard.resolve(UUID.randomUUID().toString(), tenant, collegeA, "R04", null, null);
        adminB = CollegeScopeGuard.resolve(UUID.randomUUID().toString(), tenant, collegeB, "R04", null, null);
        principalA = CollegeScopeGuard.resolve(UUID.randomUUID().toString(), tenant, collegeA, "R05", null, null);
    }

    @After
    public void tearDown() {
        FirstReleaseAllowlist.clearTestOverrideAllowlist();
        Cadm08FeatureFlags.clearTestOverrides();
        System.clearProperty(FirstReleaseAllowlist.PROP_ALLOWLIST);
        System.clearProperty(Cadm08FeatureFlags.PROP_HISTORY_SAVE);
    }

    @Test
    public void decision4_emptyAllowlistDeniesEveryone_productionDefault() {
        FirstReleaseAllowlist.clearTestOverrideAllowlist();
        System.clearProperty(FirstReleaseAllowlist.PROP_ALLOWLIST);
        assertTrue(FirstReleaseAllowlist.isAllowlistEmpty());
        assertFalse(FirstReleaseAllowlist.isAllowed("R04"));
        assertFalse(FirstReleaseAllowlist.isAllowed("R05"));
        assertFalse(FirstReleaseAllowlist.isAllowed("R31"));
    }

    @Test
    public void decision4_registrarNotAllowlistedEvenWhenKeysExist() {
        assertFalse(FirstReleaseAllowlist.isAllowed("R31"));
        assertTrue("Registrar still has import key in offline matrix vocabulary",
                Cadm08PermissionMatrix.allows("R31", Cadm08PermissionMatrix.IMPORT));
        try {
            CollegeScopeGuard.resolve(UUID.randomUUID().toString(), tenant, collegeA, "R31", null, null);
            fail("R31 must be denied by empty-of-R31 allowlist");
        } catch (CollegeScopeGuard.ScopeException ex) {
            assertTrue(ex.getErrorCode().contains("ALLOWLIST") || ex.getErrorCode().contains("ROLE"));
        }
    }

    @Test
    public void decision4_principalHasNarrowImportNotManage() {
        // Prompt 7 Option A: Principal (R05) gains cadm08.import (narrow); still no manage/connector.
        Map<String, Object> overview = service.overview(principalA);
        assertEquals(Boolean.TRUE, overview.get("httpSuccess"));
        assertFalse(Cadm08PermissionMatrix.allows("R05", Cadm08PermissionMatrix.MANAGE));
        assertFalse(Cadm08PermissionMatrix.allows("R05", Cadm08PermissionMatrix.CONNECTOR_MANAGE));
        assertTrue(Cadm08PermissionMatrix.allows("R05", Cadm08PermissionMatrix.IMPORT));
        assertTrue(Cadm08PermissionMatrix.canStartCourseCatalogueImport("R05"));
        assertFalse(Cadm08PermissionMatrix.canStartCourseCatalogueImport("R04"));
    }

    @Test
    public void decision4_keysAlreadySeparateViewFromManage() {
        assertTrue(Cadm08PermissionMatrix.allows("R04", Cadm08PermissionMatrix.MANAGE));
        assertTrue(Cadm08PermissionMatrix.allows("R04", Cadm08PermissionMatrix.IMPORT));
        assertTrue(Cadm08PermissionMatrix.allows("R05", Cadm08PermissionMatrix.VIEW));
        assertFalse(Cadm08PermissionMatrix.allows("R05", Cadm08PermissionMatrix.MANAGE));
        assertTrue("Prompt 7: Principal (R05) holds cadm08.import",
                Cadm08PermissionMatrix.allows("R05", Cadm08PermissionMatrix.IMPORT));
        assertFalse(Cadm08PermissionMatrix.allows("R05", Cadm08PermissionMatrix.CONNECTOR_MANAGE));
    }

    @Test
    public void us041_historySavesMetadataOnlyAndNeverSecretMarker() {
        Map<String, Object> body = new HashMap<String, Object>();
        body.put("contractCode", SyntheticFixtureCatalog.IMPORT_REQUEST);
        body.put("apiKey", SECRET_MARKER);
        body.put("password", SECRET_MARKER);
        body.put("payload", SECRET_MARKER);
        Map<String, Object> out = service.submitFixtureImport(adminA, body);
        assertEquals(Boolean.TRUE, out.get("historySaved"));
        assertNotNull(out.get("operationId"));

        Map<String, Object> hist = service.history(adminA);
        assertEquals(Boolean.TRUE, hist.get("historyEnabled"));
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> items = (List<Map<String, Object>>) hist.get("items");
        assertFalse(items.isEmpty());
        Map<String, Object> row = items.get(0);
        assertEquals(out.get("operationId"), row.get("operationId"));
        assertNotNull(row.get("contractCode")); // destination reference (SYN-DEST-…)
        assertTrue(String.valueOf(row.get("contractCode")).startsWith("SYN-DEST-"));
        assertEquals("IMPORT", row.get("operationKind"));
        assertEquals("COMPLETED", row.get("outcome"));
        assertEquals(out.get("correlationId"), row.get("correlationId"));
        assertNotNull(row.get("actorUserId"));
        assertNotNull(row.get("actorRole"));
        String blob = row.toString();
        assertFalse(blob.contains(SECRET_MARKER));
        assertFalse(items.toString().contains(SECRET_MARKER));
    }

    @Test
    public void us043_historyIsolatedPerCollege() {
        Map<String, Object> body = new HashMap<String, Object>();
        body.put("contractCode", SyntheticFixtureCatalog.IMPORT_REQUEST);
        Map<String, Object> a = service.submitFixtureImport(adminA, body);
        Map<String, Object> b = service.submitFixtureImport(adminB, body);

        Map<String, Object> histA = service.history(adminA);
        Map<String, Object> histB = service.history(adminB);
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> itemsA = (List<Map<String, Object>>) histA.get("items");
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> itemsB = (List<Map<String, Object>>) histB.get("items");

        assertEquals(1, itemsA.size());
        assertEquals(1, itemsB.size());
        assertEquals(a.get("operationId"), itemsA.get(0).get("operationId"));
        assertEquals(b.get("operationId"), itemsB.get(0).get("operationId"));
        assertFalse(itemsA.toString().contains(String.valueOf(b.get("operationId"))));
        assertFalse(itemsB.toString().contains(String.valueOf(a.get("operationId"))));
    }

    @Test
    public void fixtureNeverInRealCatalogue() {
        Map<String, Object> cat = service.catalogue(adminA);
        assertEquals(Integer.valueOf(0), cat.get("totalItems"));
        assertFalse(cat.toString().contains("CADM08_TEST_SYNTHETIC_"));
    }

    @Test
    public void productionDefaults_historySaveOffWhenUnset() {
        Cadm08FeatureFlags.clearTestOverrides();
        System.clearProperty(Cadm08FeatureFlags.PROP_HISTORY_SAVE);
        assertFalse(Cadm08FeatureFlags.isHistorySaveEnabled());
    }
}
