package com.campx.cadm.integration;

import com.campx.cadm.integration.allowlist.FirstReleaseAllowlist;
import com.campx.cadm.integration.fixture.SyntheticFixtureCatalog;
import com.campx.cadm.integration.security.Cadm08FeatureFlags;
import com.campx.cadm.integration.security.Cadm08PermissionDeniedException;
import com.campx.cadm.integration.security.CollegeScopeGuard;
import com.campx.cadm.integration.security.CsvFormulaSafeHelper;
import com.campx.cadm.integration.security.EndpointAllowlistSsrfGuard;
import com.campx.cadm.integration.security.UploadContentGuard;
import com.campx.cadm.integration.service.Cadm08DomainService;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.junit.Assert.*;

/** S1 catalogue + intake guards (US-011..US-021, US-033, US-036, US-037). */
public class Cadm08CatalogueAndGuardsTest {

    private Cadm08DomainService service;
    private CollegeScopeGuard.Scope adminScope;

    @Before
    public void setUp() {
        FirstReleaseAllowlist.setTestOverrideAllowlist("R04,R05,R31");
        Cadm08FeatureFlags.setTestOverrides(Boolean.TRUE, Boolean.FALSE, Boolean.FALSE);
        service = new Cadm08DomainService(null);
        service.setDbPermissionCheckEnabled(false);
        adminScope = CollegeScopeGuard.resolve(
                UUID.randomUUID().toString(),
                UUID.randomUUID().toString(),
                UUID.randomUUID().toString(),
                "R04", null, null);
    }

    @After
    public void tearDown() {
        FirstReleaseAllowlist.clearTestOverrideAllowlist();
        Cadm08FeatureFlags.clearTestOverrides();
    }

    @Test
    public void us011_realCatalogueIsEmptyWithApprovedMessage() {
        Map<String, Object> cat = service.catalogue(adminScope);
        assertEquals(Integer.valueOf(0), cat.get("totalItems"));
        assertEquals(Cadm08DomainService.MSG_CATALOGUE_EMPTY, cat.get("message"));
        assertTrue(((List<?>) cat.get("items")).isEmpty());
    }

    @Test
    public void us012_fixtureIsolatedFromRealCatalogue() {
        Map<String, Object> real = service.catalogue(adminScope);
        assertTrue(((List<?>) real.get("items")).isEmpty());
        Map<String, Object> fix = service.fixtureCatalogue(adminScope);
        List<?> items = (List<?>) fix.get("items");
        assertEquals(3, items.size());
        assertEquals(SyntheticFixtureCatalog.BANNER, fix.get("banner"));
        assertTrue(SyntheticFixtureCatalog.isFixtureCode(SyntheticFixtureCatalog.IMPORT_REQUEST));
        assertTrue(SyntheticFixtureCatalog.isFixtureCode(SyntheticFixtureCatalog.DESTINATION_RESPONSE));
        assertTrue(SyntheticFixtureCatalog.isFixtureCode(SyntheticFixtureCatalog.EXPORT_CONTRACT));
    }

    @Test
    public void us012_fixtureDisabledOutsideTestProfile() {
        Cadm08FeatureFlags.setTestOverrides(Boolean.FALSE, Boolean.FALSE, Boolean.FALSE);
        try {
            service.fixtureCatalogue(adminScope);
            fail("Expected fixture disabled");
        } catch (IllegalStateException ex) {
            assertTrue(ex.getMessage().startsWith("CADM08_FIXTURE_DISABLED"));
        }
    }

    @Test
    public void us016_018_019_mimeArchiveAndOverLimitGuards() {
        try {
            UploadContentGuard.validateMimeAndName("application/zip", "data.zip");
            fail();
        } catch (UploadContentGuard.GuardException ex) {
            assertEquals("CADM08_ARCHIVE_DENIED", ex.getErrorCode());
        }
        try {
            UploadContentGuard.validateMimeAndName("application/pdf", "x.pdf");
            fail();
        } catch (UploadContentGuard.GuardException ex) {
            assertEquals("CADM08_MIME_DENIED", ex.getErrorCode());
        }
        byte[] big = new byte[262145];
        String b64 = Base64.getEncoder().encodeToString(big);
        try {
            UploadContentGuard.validateEncodingAndContent(b64, "text/plain");
            fail();
        } catch (UploadContentGuard.GuardException ex) {
            assertEquals("CADM08_OVER_LIMIT", ex.getErrorCode());
        }
    }

    @Test
    public void us017_malwareScanFailsClosedWithoutScanner() {
        try {
            UploadContentGuard.requireMalwareScannerAvailable(false, false);
            fail();
        } catch (UploadContentGuard.GuardException ex) {
            assertEquals("CADM08_MALWARE_SCAN_UNAVAILABLE", ex.getErrorCode());
        }
    }

    @Test
    public void us020_privacySafePreviewAcceptedInFixtureProfile() {
        Map<String, Object> body = new HashMap<String, Object>();
        body.put("mimeType", "text/csv");
        body.put("fileName", "batch.csv");
        body.put("contentBase64", Base64.getEncoder().encodeToString("recordRef\nA1".getBytes(StandardCharsets.UTF_8)));
        body.put("category", "STUDENT");
        Map<String, Object> out = service.validateIntake(adminScope, body);
        assertEquals("ACCEPTED_FOR_PREVIEW", out.get("validationStatus"));
        @SuppressWarnings("unchecked")
        Map<String, Object> preview = (Map<String, Object>) out.get("preview");
        assertEquals(Boolean.TRUE, preview.get("piiMinimised"));
    }

    @Test
    public void us015_sourceCeilingDeniesPayrollCategory() {
        Map<String, Object> body = new HashMap<String, Object>();
        body.put("mimeType", "text/csv");
        body.put("fileName", "pay.csv");
        body.put("contentBase64", Base64.getEncoder().encodeToString("a".getBytes(StandardCharsets.UTF_8)));
        body.put("category", "PAYROLL");
        try {
            service.validateIntake(adminScope, body);
            fail();
        } catch (Cadm08PermissionDeniedException ex) {
            assertTrue(ex.getMessage().contains("source-module"));
        }
    }

    @Test
    public void us033_formulaSafeHelperPrefixesDangerousCells() {
        assertEquals("'=SUM(A1)", CsvFormulaSafeHelper.neutralize("=SUM(A1)"));
        assertEquals("safe", CsvFormulaSafeHelper.neutralize("safe"));
    }

    @Test
    public void us036_secretsNeverShownInRedactionHelper() {
        Map<String, Object> raw = new HashMap<String, Object>();
        raw.put("apiKey", "super-secret");
        raw.put("url", "https://example.com");
        Map<String, Object> redacted = service.redactSecrets(raw);
        assertEquals("[REDACTED]", redacted.get("apiKey"));
        assertEquals("https://example.com", redacted.get("url"));
    }

    @Test
    public void us037_ssrfGuardBlocksLoopbackAndRequiresAllowlist() {
        Set<String> allow = new HashSet<String>();
        allow.add("api.partner.example");
        try {
            EndpointAllowlistSsrfGuard.assertSafeUrl("http://localhost/admin", allow);
            fail();
        } catch (EndpointAllowlistSsrfGuard.GuardException ex) {
            assertEquals("CADM08_SSRF_BLOCKED", ex.getErrorCode());
        }
        try {
            EndpointAllowlistSsrfGuard.assertSafeUrl("https://evil.example/hook", allow);
            fail();
        } catch (EndpointAllowlistSsrfGuard.GuardException ex) {
            assertEquals("CADM08_HOST_NOT_ALLOWLISTED", ex.getErrorCode());
        }
    }

    @Test
    public void us010_departmentScopedHodDenied() {
        FirstReleaseAllowlist.setTestOverrideAllowlist("R04,R05,R31,R08");
        // R08 is not in SUPPORTED_V1_ROLES so effective allowlist still excludes it
        assertFalse(FirstReleaseAllowlist.isAllowed("R08"));
    }
}
