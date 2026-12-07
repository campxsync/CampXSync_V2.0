package com.campx.gateway.security;

import org.junit.Before;
import org.junit.Test;

import java.util.HashMap;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/**
 * Unit tests for the in-memory Gateway rate limiter.
 * Plain language: burst past the limit returns false (caller sends HTTP 429 /
 * too-many-requests); refill restores allowance; idle keys expire; tenant/user/group
 * buckets stay separate; data-movement groups fail closed on bad config.
 */
public class GatewayRateLimiterTest {

    private GatewayRateLimiter limiter;

    @Before
    public void setUp() {
        Map<String, Integer> groups = new HashMap<String, Integer>();
        groups.put("cadm05", Integer.valueOf(3));
        groups.put("cadm06", Integer.valueOf(3));
        groups.put("cadm04", Integer.valueOf(5));
        groups.put(GatewayRateLimiter.GROUP_ACD01_BULK, Integer.valueOf(2));
        groups.put(GatewayRateLimiter.GROUP_CADM08_IMPORT, Integer.valueOf(2));
        limiter = new GatewayRateLimiter(true, 60_000L, 10, groups);
    }

    @Test
    public void resolveRouteGroupMapsCadmPrefixesAndExemptsHealth() {
        assertEquals("cadm05", GatewayRateLimiter.resolveRouteGroup("/api/v1/cadm/05/campuses"));
        assertEquals("cadm06", GatewayRateLimiter.resolveRouteGroup("/api/v1/cadm/06/reports"));
        assertEquals("cadm01", GatewayRateLimiter.resolveRouteGroup("/api/v1/cadm/01/profile"));
        assertNull("Health is not a CADM route group", GatewayRateLimiter.resolveRouteGroup("/actuator/health"));
        assertNull(GatewayRateLimiter.resolveRouteGroup("/api/v1/admin/institutes"));
        assertNull("Student routes stay unlimited", GatewayRateLimiter.resolveRouteGroup("/api/v1/students"));
        assertNull("Non-bulk course routes stay unlimited",
                GatewayRateLimiter.resolveRouteGroup("/api/v1/courses/CS101"));
    }

    @Test
    public void resolveRouteGroupMapsDataMovementPaths() {
        assertEquals(GatewayRateLimiter.GROUP_ACD01_BULK,
                GatewayRateLimiter.resolveRouteGroup("/api/v1/courses/bulk/validate"));
        assertEquals(GatewayRateLimiter.GROUP_ACD01_BULK,
                GatewayRateLimiter.resolveRouteGroup("/api/v1/courses/bulk/import"));
        assertEquals(GatewayRateLimiter.GROUP_ACD01_BULK,
                GatewayRateLimiter.resolveRouteGroup("/api/v1/academics/courses/bulk/import"));
        assertEquals(GatewayRateLimiter.GROUP_CADM08_IMPORT,
                GatewayRateLimiter.resolveRouteGroup("/api/v1/cadm/08/fixture/import"));
        assertEquals(GatewayRateLimiter.GROUP_CADM08_IMPORT,
                GatewayRateLimiter.resolveRouteGroup("/api/v1/cadm/08/intake/validate"));
        assertEquals(GatewayRateLimiter.GROUP_CADM08_EXPORT,
                GatewayRateLimiter.resolveRouteGroup("/api/v1/cadm/08/export"));
        assertEquals(GatewayRateLimiter.GROUP_CADM08_EXPORT,
                GatewayRateLimiter.resolveRouteGroup("/api/v1/cadm/08/export/status"));
        assertEquals(GatewayRateLimiter.GROUP_CADM08_CONNECTION_TEST,
                GatewayRateLimiter.resolveRouteGroup("/api/v1/cadm/08/connector/test"));
        assertEquals("cadm08",
                GatewayRateLimiter.resolveRouteGroup("/api/v1/cadm/08/overview"));
    }

    @Test
    public void burstPastLimitIsDenied() {
        assertTrue(limiter.tryAcquire("user-a", "cadm05"));
        assertTrue(limiter.tryAcquire("user-a", "cadm05"));
        assertTrue(limiter.tryAcquire("user-a", "cadm05"));
        assertFalse("Fourth request in window must be limited", limiter.tryAcquire("user-a", "cadm05"));
        assertTrue("Retry-After must be at least 1 second", limiter.retryAfterSeconds("user-a", "cadm05") >= 1);
    }

    @Test
    public void tokenBucketRefillRestoresAllowance() throws Exception {
        Map<String, GatewayRateLimiter.GroupSpec> specs = new HashMap<String, GatewayRateLimiter.GroupSpec>();
        // 60 tokens/minute = 1/sec, burst 1 → second request waits ~1s
        specs.put("fast", GatewayRateLimiter.GroupSpec.dataMovement("fast", 60, 1, 60_000L, false));
        GatewayRateLimiter.Settings settings =
                new GatewayRateLimiter.Settings(true, 60_000L, 10, 300_000L, 10_000, specs);
        GatewayRateLimiter fast = new GatewayRateLimiter(settings);

        assertTrue(fast.tryAcquire("t1", "u1", "fast").allowed);
        assertFalse(fast.tryAcquire("t1", "u1", "fast").allowed);
        Thread.sleep(1100L);
        assertTrue("Refill must restore a token after ~1 second",
                fast.tryAcquire("t1", "u1", "fast").allowed);
    }

    @Test
    public void normalTrafficWithinLimitPasses() {
        assertTrue(limiter.tryAcquire("user-b", "cadm06"));
        assertTrue(limiter.tryAcquire("user-b", "cadm06"));
    }

    @Test
    public void limitsAreIndependentPerUser() {
        assertTrue(limiter.tryAcquire("alice", "cadm05"));
        assertTrue(limiter.tryAcquire("alice", "cadm05"));
        assertTrue(limiter.tryAcquire("alice", "cadm05"));
        assertFalse(limiter.tryAcquire("alice", "cadm05"));

        assertTrue("Bob must not share Alice's bucket", limiter.tryAcquire("bob", "cadm05"));
        assertTrue(limiter.tryAcquire("bob", "cadm05"));
        assertTrue(limiter.tryAcquire("bob", "cadm05"));
        assertFalse(limiter.tryAcquire("bob", "cadm05"));
    }

    @Test
    public void limitsAreIndependentPerTenant() {
        assertTrue(limiter.tryAcquire("tenant-a", "user-x", GatewayRateLimiter.GROUP_ACD01_BULK).allowed);
        assertTrue(limiter.tryAcquire("tenant-a", "user-x", GatewayRateLimiter.GROUP_ACD01_BULK).allowed);
        assertFalse(limiter.tryAcquire("tenant-a", "user-x", GatewayRateLimiter.GROUP_ACD01_BULK).allowed);

        assertTrue("Other college/tenant must keep its own allowance",
                limiter.tryAcquire("tenant-b", "user-x", GatewayRateLimiter.GROUP_ACD01_BULK).allowed);
    }

    @Test
    public void limitsAreIndependentPerRouteGroup() {
        assertTrue(limiter.tryAcquire("user-c", "cadm05"));
        assertTrue(limiter.tryAcquire("user-c", "cadm05"));
        assertTrue(limiter.tryAcquire("user-c", "cadm05"));
        assertFalse(limiter.tryAcquire("user-c", "cadm05"));

        assertTrue("CADM-06 bucket is separate from CADM-05", limiter.tryAcquire("user-c", "cadm06"));
        assertTrue("acd01-bulk is separate from CADM desk groups",
                limiter.tryAcquire("t", "user-c", GatewayRateLimiter.GROUP_ACD01_BULK).allowed);
    }

    @Test
    public void disabledLimiterAlwaysAllows() {
        GatewayRateLimiter off = new GatewayRateLimiter(false, 60_000L, 1, new HashMap<String, Integer>());
        for (int i = 0; i < 20; i++) {
            assertTrue(off.tryAcquire("anyone", "cadm05"));
        }
    }

    @Test
    public void nullRouteGroupIsNotLimited() {
        assertTrue(limiter.tryAcquire("user-d", null));
    }

    @Test
    public void configuredGroupLimitIsUsedNotHardCoded() {
        Map<String, Integer> groups = new HashMap<String, Integer>();
        groups.put("cadm04", Integer.valueOf(1));
        GatewayRateLimiter one = new GatewayRateLimiter(true, 60_000L, 99, groups);
        assertEquals(1, one.getLimit("cadm04"));
        assertTrue(one.tryAcquire("u", "cadm04"));
        assertFalse(one.tryAcquire("u", "cadm04"));
    }

    @Test
    public void dataMovementMissingConfigFailsClosed() {
        Map<String, GatewayRateLimiter.GroupSpec> specs = new HashMap<String, GatewayRateLimiter.GroupSpec>();
        GatewayRateLimiter.Settings settings =
                new GatewayRateLimiter.Settings(true, 60_000L, 10, 300_000L, 10_000, specs);
        GatewayRateLimiter empty = new GatewayRateLimiter(settings);
        GatewayRateLimiter.AcquireResult result =
                empty.tryAcquire("t", "u", GatewayRateLimiter.GROUP_ACD01_BULK);
        assertFalse("Data-movement groups must fail closed without config", result.allowed);
        assertEquals("missing_group_config", result.reason);
    }

    @Test
    public void nonDataMovementMissingConfigFailsOpenViaDefault() {
        Map<String, GatewayRateLimiter.GroupSpec> specs = new HashMap<String, GatewayRateLimiter.GroupSpec>();
        GatewayRateLimiter.Settings settings =
                new GatewayRateLimiter.Settings(true, 60_000L, 5, 300_000L, 10_000, specs);
        GatewayRateLimiter empty = new GatewayRateLimiter(settings);
        // Unknown non-data-movement group synthesizes a legacy default bucket.
        assertTrue(empty.tryAcquire("t", "u", "cadm05").allowed);
    }

    @Test
    public void idleBucketsAreEvicted() {
        Map<String, GatewayRateLimiter.GroupSpec> specs = new HashMap<String, GatewayRateLimiter.GroupSpec>();
        specs.put("cadm05", GatewayRateLimiter.GroupSpec.legacy("cadm05", 5, 60_000L));
        GatewayRateLimiter.Settings settings =
                new GatewayRateLimiter.Settings(true, 60_000L, 10, 1_000L, 10_000, specs);
        GatewayRateLimiter shortTtl = new GatewayRateLimiter(settings);

        assertTrue(shortTtl.tryAcquire("t", "u", "cadm05").allowed);
        assertEquals(1, shortTtl.liveBucketCount());
        shortTtl.markIdleForTest("t", "u", "cadm05", System.currentTimeMillis() - 5_000L);
        assertEquals("Idle key must be evicted", 0, shortTtl.liveBucketCount());
    }

    @Test
    public void describeActiveGroupsExposesOperatorView() {
        GatewayRateLimiter env = new GatewayRateLimiter();
        Map<String, Object> view = env.describeActiveGroups();
        assertNotNull(view.get("groups"));
        @SuppressWarnings("unchecked")
        Map<String, Object> groups = (Map<String, Object>) view.get("groups");
        assertTrue(groups.containsKey(GatewayRateLimiter.GROUP_ACD01_BULK));
        assertTrue(groups.containsKey(GatewayRateLimiter.GROUP_CADM08_IMPORT));
        assertTrue(groups.containsKey(GatewayRateLimiter.GROUP_CADM08_EXPORT));
        assertTrue(groups.containsKey(GatewayRateLimiter.GROUP_CADM08_CONNECTION_TEST));
    }
}
