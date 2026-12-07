package com.campx.cadm.integration;

import com.campx.cadm.integration.allowlist.FirstReleaseAllowlist;
import com.campx.cadm.integration.fixture.SyntheticFixtureCatalog;
import com.campx.cadm.integration.security.Cadm08FeatureFlags;
import com.campx.cadm.integration.security.Cadm08RateLimiter;
import com.campx.cadm.integration.security.CollegeScopeGuard;
import com.campx.cadm.integration.server.Cadm08Server;
import org.junit.After;
import org.junit.Test;

import java.util.UUID;

import static org.junit.Assert.*;

/** S3 isolation/denial/rate-limit/OpenAPI scaffolding checks (US-048, US-052, US-053). */
public class Cadm08DenialAndIsolationTest {

    @After
    public void cleanup() {
        FirstReleaseAllowlist.clearTestOverrideAllowlist();
        Cadm08FeatureFlags.clearTestOverrides();
    }

    @Test
    public void us006_deniedRolesRejectedByScopeGuard() {
        FirstReleaseAllowlist.setTestOverrideAllowlist("R04,R05,R31");
        String u = UUID.randomUUID().toString();
        String t = UUID.randomUUID().toString();
        String c = UUID.randomUUID().toString();
        String[] denied = {"R01", "R02", "R03", "R07", "R10", "R24", "R28", "R34", "R35", "R38", "R39"};
        for (String role : denied) {
            try {
                CollegeScopeGuard.resolve(u, t, c, role, null, null);
                fail("Expected denial for " + role);
            } catch (CollegeScopeGuard.ScopeException ex) {
                assertNotNull(ex.getErrorCode());
            }
        }
    }

    @Test
    public void us048_inServiceRateLimiterTrips() {
        Cadm08RateLimiter limiter = new Cadm08RateLimiter(2, 60_000L);
        UUID college = UUID.randomUUID();
        UUID user = UUID.randomUUID();
        assertTrue(limiter.tryAcquire(college, user));
        assertTrue(limiter.tryAcquire(college, user));
        assertFalse(limiter.tryAcquire(college, user));
    }

    @Test
    public void us052_servicePortAndRouteMatchDefaults() {
        assertEquals(8114, Cadm08Server.DEFAULT_PORT);
        assertEquals("/api/v1/cadm/08", Cadm08Server.CONTEXT_PREFIX);
    }

    @Test
    public void us053_fixtureCodesAreIsolatedSyntheticNames() {
        assertTrue(SyntheticFixtureCatalog.IMPORT_REQUEST.startsWith("CADM08_TEST_SYNTHETIC_"));
        assertTrue(SyntheticFixtureCatalog.DESTINATION_RESPONSE.startsWith("CADM08_TEST_SYNTHETIC_"));
        assertTrue(SyntheticFixtureCatalog.EXPORT_CONTRACT.startsWith("CADM08_TEST_SYNTHETIC_"));
        Cadm08FeatureFlags.setTestOverrides(Boolean.FALSE, Boolean.FALSE, Boolean.FALSE);
        assertFalse(Cadm08FeatureFlags.isTestFixtureEnabled());
    }
}
