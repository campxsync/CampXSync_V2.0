package com.campx.gateway.security;

import com.campx.gateway.config.GatewayConfig;
import org.junit.Test;

import static org.junit.Assert.*;

/**
 * Verifies HRM-07 API Gateway routing (:8121) and rate-limit groups (hrm07 & hrm07-verify 15/min burst 5).
 */
public class GatewayHrm07PublicVerifyAndRateLimitTest {

    @Test
    public void testGatewayRoutesHrm07To8121() {
        GatewayConfig cfg = new GatewayConfig();
        assertEquals("http://localhost:8121/api/v1/hrm/07",
                cfg.getRouteTable().get("/api/v1/hrm/07"));
    }

    @Test
    public void testRateLimiterResolvesHrm07AndHrm07VerifyGroups() {
        assertEquals(GatewayRateLimiter.GROUP_HRM07_VERIFY,
                GatewayRateLimiter.resolveRouteGroup("/api/v1/hrm/07/public/verify-letter"));
        assertEquals(GatewayRateLimiter.GROUP_HRM07,
                GatewayRateLimiter.resolveRouteGroup("/api/v1/hrm/07/cases"));
        assertEquals(GatewayRateLimiter.GROUP_HRM07,
                GatewayRateLimiter.resolveRouteGroup("/api/v1/hrm/07/my/resignation"));

        GatewayRateLimiter limiter = new GatewayRateLimiter(GatewayRateLimiter.loadFromEnvironment());
        // Burst 5 allowed for ip:127.0.0.1, 6th throttled
        for (int i = 0; i < 5; i++) {
            assertTrue("Request " + (i + 1) + " within burst 5 should pass",
                    limiter.tryAcquire("public-verify", "ip:127.0.0.1", GatewayRateLimiter.GROUP_HRM07_VERIFY).allowed);
        }
        assertFalse("6th burst request should be rate limited",
                limiter.tryAcquire("public-verify", "ip:127.0.0.1", GatewayRateLimiter.GROUP_HRM07_VERIFY).allowed);
        // Distinct client IP has its own bucket
        assertTrue("Distinct IP should not share bucket",
                limiter.tryAcquire("public-verify", "ip:10.0.0.99", GatewayRateLimiter.GROUP_HRM07_VERIFY).allowed);
    }
}
