package com.campx.gateway.security;

import com.campx.gateway.config.GatewayConfig;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Verifies HRM-08 (:8122) API Gateway route registration and dual rate-limit groups
 * (hrm08 = 60/min burst 20, hrm08-export = 10/min burst 3) (US-005).
 */
public class GatewayHrm08RouteAndRateLimitTest {

    @Test
    public void routesHrm08ToPort8122AndClassifiesExportRateLimitGroup() {
        GatewayConfig cfg = new GatewayConfig();
        assertEquals("http://localhost:8122/api/v1/hrm/08", cfg.getRouteTable().get("/api/v1/hrm/08"));

        assertEquals(GatewayRateLimiter.GROUP_HRM08,
                GatewayRateLimiter.resolveRouteGroup("/api/v1/hrm/08/policies"));
        assertEquals(GatewayRateLimiter.GROUP_HRM08,
                GatewayRateLimiter.resolveRouteGroup("/api/v1/hrm/08/kpis"));
        assertEquals(GatewayRateLimiter.GROUP_HRM08_EXPORT,
                GatewayRateLimiter.resolveRouteGroup("/api/v1/hrm/08/exports"));
        assertEquals(GatewayRateLimiter.GROUP_HRM08_EXPORT,
                GatewayRateLimiter.resolveRouteGroup("/api/v1/hrm/08/statutory/aishe"));

        // Verify stricter hrm08-export burst=3 limit triggers 429 on 4th rapid request
        GatewayRateLimiter limiter = new GatewayRateLimiter(GatewayRateLimiter.loadFromEnvironment());
        String actor = "hrm08-export-test-" + System.nanoTime();
        assertTrue(limiter.tryAcquire("tenant-a", actor, GatewayRateLimiter.GROUP_HRM08_EXPORT).allowed);
        assertTrue(limiter.tryAcquire("tenant-a", actor, GatewayRateLimiter.GROUP_HRM08_EXPORT).allowed);
        assertTrue(limiter.tryAcquire("tenant-a", actor, GatewayRateLimiter.GROUP_HRM08_EXPORT).allowed);
        assertFalse(limiter.tryAcquire("tenant-a", actor, GatewayRateLimiter.GROUP_HRM08_EXPORT).allowed);
    }
}
