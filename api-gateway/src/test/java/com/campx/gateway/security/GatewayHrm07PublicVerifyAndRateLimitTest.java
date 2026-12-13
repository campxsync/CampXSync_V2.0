package com.campx.gateway.security;

import com.campx.gateway.config.GatewayConfig;
import com.campx.gateway.router.ReverseProxyHandler;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;
import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.InetSocketAddress;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.Assert.*;

/**
 * Verifies HRM-07 API Gateway routing (:8121), rate-limit groups (hrm07 & hrm07-verify 15/min burst 5),
 * and end-to-end ReverseProxyHandler HTTP behavior:
 * - GET /api/v1/hrm/07/public/verify-letter -> 200 unauthenticated (tier E1 only, IP-bucketed under hrm07-verify, 429 after burst 5)
 * - GET /api/v1/hrm/07/cases -> 401 unauthenticated (fail closed)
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
        for (int i = 0; i < 5; i++) {
            assertTrue("Request " + (i + 1) + " within burst 5 should pass",
                    limiter.tryAcquire("public-verify", "ip:127.0.0.1", GatewayRateLimiter.GROUP_HRM07_VERIFY).allowed);
        }
        assertFalse("6th burst request should be rate limited",
                limiter.tryAcquire("public-verify", "ip:127.0.0.1", GatewayRateLimiter.GROUP_HRM07_VERIFY).allowed);
        assertTrue("Distinct IP should not share bucket",
                limiter.tryAcquire("public-verify", "ip:10.0.0.99", GatewayRateLimiter.GROUP_HRM07_VERIFY).allowed);
    }

    @Test
    public void testReverseProxyAllowsPublicVerifyUnauthenticatedAndBlocksProtectedRoutes() throws Exception {
        // 1. Mock downstream HRM-07 service
        HttpServer mockHrm07 = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        mockHrm07.createContext("/api/v1/hrm/07/public/verify-letter", new HttpHandler() {
            @Override
            public void handle(HttpExchange ex) throws IOException {
                String resp = "{\"valid\":true,\"employeeNo\":\"EMP-1001\",\"joinDate\":\"2020-07-01\",\"approvedLwd\":\"2026-12-13\"}";
                byte[] b = resp.getBytes(StandardCharsets.UTF_8);
                ex.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
                ex.sendResponseHeaders(200, b.length);
                try (OutputStream os = ex.getResponseBody()) {
                    os.write(b);
                }
            }
        });
        mockHrm07.start();
        final String downstreamBase = "http://127.0.0.1:" + mockHrm07.getAddress().getPort() + "/api/v1/hrm/07";

        // 2. Embedded Gateway ReverseProxyHandler pointing /api/v1/hrm/07 to mockHrm07 with auth enforced
        GatewayConfig testConfig = new GatewayConfig() {
            @Override
            public boolean isInternalAuthEnabled() {
                return true;
            }

            @Override
            public Map<String, String> getRouteTable() {
                Map<String, String> routes = new LinkedHashMap<String, String>(super.getRouteTable());
                routes.put("/api/v1/hrm/07", downstreamBase);
                return routes;
            }
        };
        HttpServer gw = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        gw.createContext("/", new ReverseProxyHandler(testConfig));
        gw.start();
        String gwBase = "http://127.0.0.1:" + gw.getAddress().getPort();

        try {
            // Protected route WITHOUT Authorization header -> MUST fail closed 401
            HttpResult casesRes = httpGet(gwBase + "/api/v1/hrm/07/cases");
            assertEquals("Unauthenticated /cases MUST fail closed 401", 401, casesRes.status);

            // Sole unauthenticated public route -> 200 E1-only within burst 5, then 429 on 6th
            int okCount = 0;
            int throttledCount = 0;
            for (int i = 0; i < 7; i++) {
                HttpResult pubRes = httpGet(gwBase + "/api/v1/hrm/07/public/verify-letter?code=0123456789abcdef0123456789abcdef");
                if (pubRes.status == 200) {
                    okCount++;
                    assertTrue(pubRes.body.contains("\"valid\":true"));
                    assertFalse("Public verify must NEVER leak separationType", pubRes.body.contains("separationType"));
                } else if (pubRes.status == 429) {
                    throttledCount++;
                } else {
                    fail("Unexpected status on public verify-letter: " + pubRes.status + " body=" + pubRes.body);
                }
            }
            assertTrue("Expected at least 1 unauthenticated 200 on public/verify-letter", okCount >= 1);
            assertTrue("Expected 429 throttling after burst 5 under hrm07-verify", throttledCount >= 1);
        } finally {
            gw.stop(0);
            mockHrm07.stop(0);
        }
    }

    private static final class HttpResult {
        final int status;
        final String body;
        HttpResult(int status, String body) { this.status = status; this.body = body; }
    }

    private static HttpResult httpGet(String urlStr) throws IOException {
        HttpURLConnection conn = (HttpURLConnection) new URL(urlStr).openConnection();
        conn.setRequestMethod("GET");
        conn.setConnectTimeout(3000);
        conn.setReadTimeout(3000);
        int status = conn.getResponseCode();
        InputStream is = status >= 400 ? conn.getErrorStream() : conn.getInputStream();
        String body = "";
        if (is != null) {
            try (InputStream in = is; ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
                byte[] buf = new byte[2048];
                int n;
                while ((n = in.read(buf)) != -1) bos.write(buf, 0, n);
                body = new String(bos.toByteArray(), StandardCharsets.UTF_8);
            }
        }
        conn.disconnect();
        return new HttpResult(status, body);
    }
}
