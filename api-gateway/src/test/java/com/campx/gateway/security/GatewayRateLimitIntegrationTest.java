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
import java.math.BigInteger;
import java.net.HttpURLConnection;
import java.net.InetSocketAddress;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.ECPrivateKey;
import java.security.interfaces.ECPublicKey;
import java.security.spec.ECGenParameterSpec;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/**
 * Headless Gateway proofs for CADM route-group rate limiting.
 * <p>
 * Plain language:
 * <ul>
 *   <li>{@link #burstReturns429WithRetryAfterAndHealthExempt} — test-mode key via X-User-Id
 *       (auth off + persistence=test only); health stays open.</li>
 *   <li>{@link #verifiedIdentityIgnoresRotatingClientUserIdHeader} — production-like keying on
 *       verified JWT subject; rotating client {@code X-User-Id} still hits 429 on the same session.</li>
 *   <li>{@link #productionModeDoesNotUseClientUserIdHeader} — with persistence not in test mode,
 *       the X-User-Id test-mode key is unreachable (all callers share {@code anon}).</li>
 * </ul>
 * Default production limits (when env/props unset): window 60_000 ms, 120 requests per window
 * for each of cadm01…cadm06. Headed CADM-05/CADM-06 proofs and normal screens stay well under
 * that budget and do not encounter 429.
 * </p>
 * <p>
 * Only touches {@code campx.persistence.mode} (and JWT issuer props for the verified-identity
 * cases) and always restores prior values so later suite tests are not polluted.
 * </p>
 */
public class GatewayRateLimitIntegrationTest {

    private HttpServer stubCadm05;
    private GatewayServer gateway;
    private int gatewayPort;
    private final AtomicInteger stubHits = new AtomicInteger(0);
    private String prevPersistenceMode;
    private String prevDbEnabled;
    private String prevJwtIssuer;
    private String prevJwksUrl;
    private String prevInternalSecret;
    private HttpServer mockJwksServer;

    @Before
    public void setUp() throws Exception {
        // Capture surefire default (normally "test") so teardown never leaves mode cleared.
        prevPersistenceMode = System.getProperty("campx.persistence.mode");
        prevDbEnabled = System.getProperty("campx.db.enabled");
        prevJwtIssuer = System.getProperty("campx.supabase.jwt.issuer");
        prevJwksUrl = System.getProperty("campx.supabase.jwks.url");
        prevInternalSecret = System.getProperty("campx.internal.secret");
        System.setProperty("campx.persistence.mode", "test");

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
    }

    @After
    public void tearDown() {
        if (gateway != null) {
            gateway.stop();
            gateway = null;
        }
        if (stubCadm05 != null) {
            stubCadm05.stop(0);
            stubCadm05 = null;
        }
        if (mockJwksServer != null) {
            mockJwksServer.stop(0);
            mockJwksServer = null;
        }
        // Never leave persistence.mode cleared — that drops GatewaySecurityTest (~20 tests).
        if (prevPersistenceMode != null && !prevPersistenceMode.trim().isEmpty()) {
            System.setProperty("campx.persistence.mode", prevPersistenceMode);
        } else {
            System.setProperty("campx.persistence.mode", "test");
        }
        if (prevDbEnabled != null && !prevDbEnabled.trim().isEmpty()) {
            System.setProperty("campx.db.enabled", prevDbEnabled);
        } else {
            System.setProperty("campx.db.enabled", "false");
        }
        restoreOrClear("campx.supabase.jwt.issuer", prevJwtIssuer);
        restoreOrClear("campx.supabase.jwks.url", prevJwksUrl);
        restoreOrClear("campx.internal.secret", prevInternalSecret);
    }

    private static void restoreOrClear(String key, String previous) {
        if (previous == null) {
            System.clearProperty(key);
        } else {
            System.setProperty(key, previous);
        }
    }

    /**
     * Test-mode path: auth off + persistence=test may key on X-User-Id.
     * Plain language: "Burst past limit returns 429 with Retry-After; health exempt; users isolated."
     */
    @Test
    public void burstReturns429WithRetryAfterAndHealthExempt() throws Exception {
        startGateway(false, null, null);

        int first = getWithUserHeader("/api/v1/cadm/05/campuses", "user-1");
        int second = getWithUserHeader("/api/v1/cadm/05/campuses", "user-1");
        int third = getWithUserHeader("/api/v1/cadm/05/campuses", "user-1");
        assertEquals(200, first);
        assertEquals(200, second);
        assertEquals(429, third);

        HttpURLConnection limited = openWithUserHeader("/api/v1/cadm/05/campuses", "user-1");
        assertEquals(429, limited.getResponseCode());
        String retryAfter = limited.getHeaderField("Retry-After");
        assertNotNull("Retry-After header required on 429", retryAfter);
        assertTrue(Integer.parseInt(retryAfter) >= 1);
        limited.disconnect();

        int otherUser = getWithUserHeader("/api/v1/cadm/05/campuses", "user-2");
        assertEquals("Limits must be independent per user", 200, otherUser);

        HttpURLConnection health = (HttpURLConnection) new URL("http://127.0.0.1:" + gatewayPort + "/actuator/health")
                .openConnection();
        health.setRequestMethod("GET");
        health.setConnectTimeout(3000);
        assertEquals("Health must remain exempt", 200, health.getResponseCode());
        health.disconnect();
    }

    /**
     * Production-like keying: limiter uses verified JWT {@code sub} only.
     * Plain language: "Same real session keeps hitting 429 even if the client lies about X-User-Id."
     */
    @Test
    public void verifiedIdentityIgnoresRotatingClientUserIdHeader() throws Exception {
        JwtFixture jwt = startJwksAndKeys();
        String subject = "aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee";
        String tenantId = "11111111-2222-3333-4444-555555555555";
        String token = SupabaseJwtValidator.createSignedJwt(
                subject, tenantId, "authenticated",
                jwt.issuer, "authenticated",
                System.currentTimeMillis() / 1000L + 3600L,
                jwt.privateKey, jwt.kid);

        // Required when auth is on (GatewayServer.validateSecurityConfiguration).
        System.setProperty("campx.internal.secret", "rate-limit-test-internal-secret");

        // Auth ON so JWT is required; identity resolution OFF (no DB). Persistence stays test
        // for GatewayServer startup, but claims are present so header fallback is never used.
        startGateway(true, jwt.issuer, jwt.jwksUrl);

        assertEquals(200, getWithBearerAndUserHeader("/api/v1/cadm/05/campuses", token, "spoof-user-1"));
        assertEquals(200, getWithBearerAndUserHeader("/api/v1/cadm/05/campuses", token, "spoof-user-2"));
        int third = getWithBearerAndUserHeader("/api/v1/cadm/05/campuses", token, "spoof-user-3");
        assertEquals("429 must key on JWT sub, not rotating X-User-Id", 429, third);
    }

    /**
     * Production persistence mode: X-User-Id test-mode key is not reachable.
     * Plain language: "Without a verified JWT in production mode, every caller shares the anon bucket."
     */
    @Test
    public void productionModeDoesNotUseClientUserIdHeader() throws Exception {
        Map<String, Integer> groups = new HashMap<String, Integer>();
        groups.put("cadm05", Integer.valueOf(2));
        GatewayRateLimiter limiter = new GatewayRateLimiter(true, 60_000L, 10, groups);

        GatewayConfig config = new GatewayConfig();
        config.setPort(0);
        config.setInternalAuthEnabled(false);
        config.setIdentityResolutionEnabled(false);
        config.setRateLimiter(limiter);
        int stubPort = stubCadm05.getAddress().getPort();
        config.addRoute("/api/v1/cadm/05", "http://127.0.0.1:" + stubPort + "/api/v1/cadm/05");

        // Start in test mode (no JDBC required), then flip persistence for request-time keying.
        System.setProperty("campx.persistence.mode", "test");
        gateway = new GatewayServer(config);
        gateway.start();
        gatewayPort = config.getPort();

        System.setProperty("campx.persistence.mode", "postgres");
        System.setProperty("campx.db.enabled", "false");

        assertEquals(200, getWithUserHeader("/api/v1/cadm/05/campuses", "alice"));
        assertEquals(200, getWithUserHeader("/api/v1/cadm/05/campuses", "bob"));
        int third = getWithUserHeader("/api/v1/cadm/05/campuses", "carol");
        assertEquals("In production mode X-User-Id must not create separate buckets", 429, third);
    }

    private void startGateway(boolean authEnabled, String issuer, String jwksUrl) throws Exception {
        Map<String, Integer> groups = new HashMap<String, Integer>();
        groups.put("cadm05", Integer.valueOf(2));
        groups.put("cadm06", Integer.valueOf(2));
        GatewayRateLimiter limiter = new GatewayRateLimiter(true, 60_000L, 10, groups);

        GatewayConfig config = new GatewayConfig();
        config.setPort(0);
        config.setInternalAuthEnabled(authEnabled);
        config.setIdentityResolutionEnabled(false);
        config.setRateLimiter(limiter);
        if (issuer != null) {
            config.setSupabaseJwtIssuer(issuer);
            System.setProperty("campx.supabase.jwt.issuer", issuer);
        }
        if (jwksUrl != null) {
            config.setJwksClient(new JwksClient(jwksUrl));
            System.setProperty("campx.supabase.jwks.url", jwksUrl);
        }
        int stubPort = stubCadm05.getAddress().getPort();
        config.addRoute("/api/v1/cadm/05", "http://127.0.0.1:" + stubPort + "/api/v1/cadm/05");

        gateway = new GatewayServer(config);
        gateway.start();
        gatewayPort = config.getPort();
    }

    private JwtFixture startJwksAndKeys() throws Exception {
        KeyPairGenerator kpg = KeyPairGenerator.getInstance("EC");
        kpg.initialize(new ECGenParameterSpec("secp256r1"));
        KeyPair kp = kpg.generateKeyPair();
        final ECPublicKey pub = (ECPublicKey) kp.getPublic();
        ECPrivateKey priv = (ECPrivateKey) kp.getPrivate();
        final String kid = UUID.randomUUID().toString();

        mockJwksServer = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        mockJwksServer.createContext("/.well-known/jwks.json", new HttpHandler() {
            @Override
            public void handle(HttpExchange exchange) throws IOException {
                byte[] resp = buildJwksJson(kid, pub).getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().set("Content-Type", "application/json");
                exchange.sendResponseHeaders(200, resp.length);
                OutputStream os = exchange.getResponseBody();
                os.write(resp);
                os.close();
            }
        });
        mockJwksServer.start();
        int port = mockJwksServer.getAddress().getPort();
        JwtFixture f = new JwtFixture();
        f.issuer = "http://127.0.0.1:" + port;
        f.jwksUrl = f.issuer + "/.well-known/jwks.json";
        f.privateKey = priv;
        f.kid = kid;
        return f;
    }

    private int getWithUserHeader(String path, String userId) throws Exception {
        HttpURLConnection conn = openWithUserHeader(path, userId);
        int code = conn.getResponseCode();
        conn.disconnect();
        return code;
    }

    private HttpURLConnection openWithUserHeader(String path, String userId) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL("http://127.0.0.1:" + gatewayPort + path).openConnection();
        conn.setRequestMethod("GET");
        conn.setConnectTimeout(3000);
        conn.setReadTimeout(3000);
        conn.setRequestProperty("X-User-Id", userId);
        return conn;
    }

    private int getWithBearerAndUserHeader(String path, String token, String userId) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL("http://127.0.0.1:" + gatewayPort + path).openConnection();
        conn.setRequestMethod("GET");
        conn.setConnectTimeout(3000);
        conn.setReadTimeout(3000);
        conn.setRequestProperty("Authorization", "Bearer " + token);
        conn.setRequestProperty("X-User-Id", userId);
        int code = conn.getResponseCode();
        conn.disconnect();
        return code;
    }

    private static String buildJwksJson(String kid, ECPublicKey pub) {
        BigInteger x = pub.getW().getAffineX();
        BigInteger y = pub.getW().getAffineY();
        String xB64 = Base64.getUrlEncoder().withoutPadding().encodeToString(toUnsigned32(x));
        String yB64 = Base64.getUrlEncoder().withoutPadding().encodeToString(toUnsigned32(y));
        return "{\"keys\":[{\"kty\":\"EC\",\"crv\":\"P-256\",\"alg\":\"ES256\",\"use\":\"sig\","
                + "\"kid\":\"" + kid + "\",\"x\":\"" + xB64 + "\",\"y\":\"" + yB64 + "\"}]}";
    }

    private static byte[] toUnsigned32(BigInteger bi) {
        byte[] array = bi.toByteArray();
        if (array.length == 32) {
            return array;
        }
        byte[] out = new byte[32];
        if (array.length > 32) {
            System.arraycopy(array, array.length - 32, out, 0, 32);
        } else {
            System.arraycopy(array, 0, out, 32 - array.length, array.length);
        }
        return out;
    }

    private static final class JwtFixture {
        String issuer;
        String jwksUrl;
        ECPrivateKey privateKey;
        String kid;
    }
}
