package com.campx.gateway.security;

import com.campx.gateway.config.GatewayConfig;
import com.campx.gateway.server.GatewayServer;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.IOException;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.InetSocketAddress;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/**
 * Headless Gateway proof: CADM-05/CADM-06 route groups return HTTP 429 with Retry-After
 * after a configured burst; health stays exempt; two users do not share a bucket.
 */
public class GatewayRateLimitIntegrationTest {

    private HttpServer stubCadm05;
    private GatewayServer gateway;
    private int gatewayPort;
    private final AtomicInteger stubHits = new AtomicInteger(0);
    private String prevPersistenceMode;
    private String prevInternalAuth;
    private String prevIdentityResolution;

    @Before
    public void setUp() throws Exception {
        prevPersistenceMode = System.getProperty("campx.persistence.mode");
        prevInternalAuth = System.getProperty("campx.internal.auth.enabled");
        prevIdentityResolution = System.getProperty("campx.identity.resolution.enabled");
        System.setProperty("campx.persistence.mode", "test");
        System.setProperty("campx.internal.auth.enabled", "false");
        System.setProperty("campx.identity.resolution.enabled", "false");

        stubCadm05 = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        stubCadm05.createContext("/api/v1/cadm/05", new HttpHandler() {
            @Override
            public void handle(HttpExchange exchange) throws IOException {
                stubHits.incrementAndGet();
                byte[] body = "{\"ok\":true}".getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().set("Content-Type", "application/json");
                exchange.sendResponseHeaders(200, body.length);
                OutputStream os = exchange.getResponseBody();
                os.write(body);
                os.close();
            }
        });
        stubCadm05.start();
        int stubPort = stubCadm05.getAddress().getPort();

        Map<String, Integer> groups = new HashMap<String, Integer>();
        groups.put("cadm05", Integer.valueOf(2));
        groups.put("cadm06", Integer.valueOf(2));
        GatewayRateLimiter limiter = new GatewayRateLimiter(true, 60_000L, 10, groups);

        GatewayConfig config = new GatewayConfig();
        config.setPort(0);
        config.setInternalAuthEnabled(false);
        config.setIdentityResolutionEnabled(false);
        config.setRateLimiter(limiter);
        config.addRoute("/api/v1/cadm/05", "http://127.0.0.1:" + stubPort + "/api/v1/cadm/05");

        gateway = new GatewayServer(config);
        gateway.start();
        gatewayPort = config.getPort();
    }

    @After
    public void tearDown() {
        if (gateway != null) {
            gateway.stop();
        }
        if (stubCadm05 != null) {
            stubCadm05.stop(0);
        }
        restoreProperty("campx.persistence.mode", prevPersistenceMode);
        restoreProperty("campx.internal.auth.enabled", prevInternalAuth);
        restoreProperty("campx.identity.resolution.enabled", prevIdentityResolution);
    }

    private static void restoreProperty(String key, String previous) {
        if (previous == null) {
            System.clearProperty(key);
        } else {
            System.setProperty(key, previous);
        }
    }

    @Test
    public void burstReturns429WithRetryAfterAndHealthExempt() throws Exception {
        int first = get("/api/v1/cadm/05/campuses", "user-1");
        int second = get("/api/v1/cadm/05/campuses", "user-1");
        int third = get("/api/v1/cadm/05/campuses", "user-1");
        assertEquals(200, first);
        assertEquals(200, second);
        assertEquals(429, third);

        HttpURLConnection limited = open("/api/v1/cadm/05/campuses", "user-1");
        assertEquals(429, limited.getResponseCode());
        String retryAfter = limited.getHeaderField("Retry-After");
        assertNotNull("Retry-After header required on 429", retryAfter);
        assertTrue(Integer.parseInt(retryAfter) >= 1);
        limited.disconnect();

        int otherUser = get("/api/v1/cadm/05/campuses", "user-2");
        assertEquals("Limits must be independent per user", 200, otherUser);

        HttpURLConnection health = (HttpURLConnection) new URL("http://127.0.0.1:" + gatewayPort + "/actuator/health")
                .openConnection();
        health.setRequestMethod("GET");
        health.setConnectTimeout(3000);
        assertEquals("Health must remain exempt", 200, health.getResponseCode());
        health.disconnect();
    }

    private int get(String path, String userId) throws Exception {
        HttpURLConnection conn = open(path, userId);
        int code = conn.getResponseCode();
        conn.disconnect();
        return code;
    }

    private HttpURLConnection open(String path, String userId) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL("http://127.0.0.1:" + gatewayPort + path).openConnection();
        conn.setRequestMethod("GET");
        conn.setConnectTimeout(3000);
        conn.setReadTimeout(3000);
        conn.setRequestProperty("X-User-Id", userId);
        return conn;
    }
}
