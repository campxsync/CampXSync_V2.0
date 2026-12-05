package com.campx.gateway.security;

import org.junit.Before;
import org.junit.Test;

import java.util.HashMap;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/**
 * Unit tests for the in-memory Gateway rate limiter (CADM-05-US-029 / CADM-06-US-028).
 * Plain language: burst past the limit returns false (caller sends HTTP 429);
 * normal traffic passes; health paths are not a route group; limits are independent per user.
 */
public class GatewayRateLimiterTest {

    private GatewayRateLimiter limiter;

    @Before
    public void setUp() {
        Map<String, Integer> groups = new HashMap<String, Integer>();
        groups.put("cadm05", Integer.valueOf(3));
        groups.put("cadm06", Integer.valueOf(3));
        groups.put("cadm04", Integer.valueOf(5));
        limiter = new GatewayRateLimiter(true, 60_000L, 10, groups);
    }

    @Test
    public void resolveRouteGroupMapsCadmPrefixesAndExemptsHealth() {
        assertEquals("cadm05", GatewayRateLimiter.resolveRouteGroup("/api/v1/cadm/05/campuses"));
        assertEquals("cadm06", GatewayRateLimiter.resolveRouteGroup("/api/v1/cadm/06/reports"));
        assertEquals("cadm01", GatewayRateLimiter.resolveRouteGroup("/api/v1/cadm/01/profile"));
        assertNull("Health is not a CADM route group", GatewayRateLimiter.resolveRouteGroup("/actuator/health"));
        assertNull(GatewayRateLimiter.resolveRouteGroup("/api/v1/admin/institutes"));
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
    public void limitsAreIndependentPerRouteGroup() {
        assertTrue(limiter.tryAcquire("user-c", "cadm05"));
        assertTrue(limiter.tryAcquire("user-c", "cadm05"));
        assertTrue(limiter.tryAcquire("user-c", "cadm05"));
        assertFalse(limiter.tryAcquire("user-c", "cadm05"));

        assertTrue("CADM-06 bucket is separate from CADM-05", limiter.tryAcquire("user-c", "cadm06"));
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
}
