package com.campx.hrm.performance;

import com.campx.hrm.performance.security.Hrm04SecurityContext;
import com.campx.hrm.performance.service.Hrm04DomainService;
import com.campx.hrm.performance.util.JsonUtil;
import com.campx.hrm.performance.util.ProblemJson;
import com.campx.logger.security.GatewayHmacProtocol;
import com.campx.logger.security.GatewayHmacVerifier;
import com.campx.logger.context.SecurityMasker;
import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpContext;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpPrincipal;
import org.junit.Before;
import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

import static org.junit.Assert.*;

/**
 * Unit & Security tests for HRM-04 Performance Management Service.
 */
public class Hrm04UnitAndSecurityTest {

    @Before
    public void setUp() {
        System.setProperty("campx.internal.auth.enabled", "false");
    }

    @Test
    public void testCollegeAdminR04ExplicitlyDeniedPerDRbacM12() {
        Headers h = new Headers();
        h.add(GatewayHmacProtocol.HEADER_TENANT_ID, UUID.randomUUID().toString());
        h.add(GatewayHmacProtocol.HEADER_USER_ID, UUID.randomUUID().toString());
        h.add(GatewayHmacProtocol.HEADER_USER_ROLE, "R04");
        try {
            Hrm04SecurityContext.authenticate(mockExchange("GET", "/api/v1/hrm/04/cycles", h), new byte[0]);
            fail("R04 College Admin must be denied");
        } catch (ProblemJson.ApiException ex) {
            assertEquals(403, ex.getStatus());
            assertEquals("HRM04_FORBIDDEN_ROLE", ex.getCode());
        }
    }

    @Test
    public void testStudentParentApplicantExternalDenied() {
        for (String role : new String[]{"R25", "R26", "R32", "R37", "R02"}) {
            Headers h = new Headers();
            h.add(GatewayHmacProtocol.HEADER_TENANT_ID, UUID.randomUUID().toString());
            h.add(GatewayHmacProtocol.HEADER_USER_ID, UUID.randomUUID().toString());
            h.add(GatewayHmacProtocol.HEADER_USER_ROLE, role);
            try {
                Hrm04SecurityContext.authenticate(mockExchange("GET", "/api/v1/hrm/04/cycles", h), new byte[0]);
                fail("Role " + role + " must be denied");
            } catch (ProblemJson.ApiException ex) {
                assertEquals(403, ex.getStatus());
            }
        }
    }

    @Test
    public void testMissingClaimsFailClosed401() {
        Headers h = new Headers();
        try {
            Hrm04SecurityContext.authenticate(mockExchange("GET", "/api/v1/hrm/04/cycles", h), new byte[0]);
            fail("Missing claims must fail closed");
        } catch (ProblemJson.ApiException ex) {
            assertEquals(401, ex.getStatus());
        }
    }

    @Test
    public void testTopOfChainRoutingDefaults() {
        UUID dept = UUID.randomUUID();
        assertEquals("DEPT_HOD", Hrm04DomainService.resolveRoutingRule("FACULTY", dept));
        assertEquals("PRINCIPAL_REVIEW", Hrm04DomainService.resolveRoutingRule("HOD", dept));
        assertEquals("PRINCIPAL_REVIEW", Hrm04DomainService.resolveRoutingRule("HR_MANAGER", dept));
        assertEquals("PRINCIPAL_REVIEW", Hrm04DomainService.resolveRoutingRule("HR_OFFICER", dept));
        assertEquals("PRINCIPAL_REVIEW", Hrm04DomainService.resolveRoutingRule("FACULTY", null));
        assertEquals("EXTERNAL_APPROVAL", Hrm04DomainService.resolveRoutingRule("PRINCIPAL", dept));
    }

    @Test
    public void testCompositeScoringWithMissingPeerRedistribution() {
        BigDecimal full = Hrm04DomainService.computeCompositeScore(
                new BigDecimal("4.00"), new BigDecimal("4.50"), new BigDecimal("3.50"), 0.20, 0.60, 0.20);
        assertEquals(new BigDecimal("4.20"), full);

        // Missing 360 peer -> proportional redistribution over 0.20 + 0.60 = 0.80
        BigDecimal noPeer = Hrm04DomainService.computeCompositeScore(
                new BigDecimal("4.00"), new BigDecimal("4.50"), null, 0.20, 0.60, 0.20);
        assertEquals(new BigDecimal("4.38"), noPeer);
    }

    @Test
    public void testDualSecretHmacRotationInherited() {
        System.setProperty("campx.internal.auth.enabled", "true");
        System.setProperty("campx.internal.secret", "new-secret-v2");
        System.setProperty("campx.internal.secret.previous", "old-secret-v1");
        try {
            GatewayHmacVerifier verifier = new GatewayHmacVerifier();
            String ts = String.valueOf(System.currentTimeMillis() / 1000L);
            byte[] body = "{\"hello\":\"world\"}".getBytes(StandardCharsets.UTF_8);
            String userId = UUID.randomUUID().toString();
            String tenantId = UUID.randomUUID().toString();
            String canonical = GatewayHmacProtocol.buildCanonicalPayload(
                    ts, "POST", "/api/v1/hrm/04/cycles", userId, tenantId, GatewayHmacProtocol.sha256Hex(body));
            String sigOld = GatewayHmacProtocol.calculateHmac(canonical, "old-secret-v1");

            Headers h = new Headers();
            h.add(GatewayHmacProtocol.HEADER_TIMESTAMP, ts);
            h.add(GatewayHmacProtocol.HEADER_SIGNATURE, sigOld);
            h.add(GatewayHmacProtocol.HEADER_TENANT_ID, tenantId);
            h.add(GatewayHmacProtocol.HEADER_USER_ID, userId);
            h.add(GatewayHmacProtocol.HEADER_USER_ROLE, "HR_MANAGER");

            Hrm04SecurityContext ctx = Hrm04SecurityContext.authenticate(
                    mockExchange("POST", "/api/v1/hrm/04/cycles", h), body);
            assertEquals("HR_MANAGER", ctx.getRoleCode());
            assertNotNull(verifier);
        } finally {
            System.clearProperty("campx.internal.secret");
            System.clearProperty("campx.internal.secret.previous");
            System.setProperty("campx.internal.auth.enabled", "false");
        }
    }

    @Test
    public void testSecurityMaskerAndProblemJson() {
        String masked = SecurityMasker.mask("Bearer eyJhbGciOiJIUzI1NiJ9.abc.def");
        assertFalse(masked.contains("eyJhbGciOiJIUzI1NiJ9"));
        String p = ProblemJson.build(422, "HRM04_OKR_HELD", "Unprocessable Entity", "OKR held", "/api/v1/hrm/04/cycles/1/goals", "corr-1");
        assertTrue(p.contains("HRM04_OKR_HELD"));
        assertEquals(4, JsonUtil.parse("{\"a\":4}").get("a") instanceof Number ? ((Number) JsonUtil.parse("{\"a\":4}").get("a")).intValue() : 0);
    }

    private static HttpExchange mockExchange(final String method, final String path, final Headers headers) {
        return new HttpExchange() {
            @Override public Headers getRequestHeaders() { return headers; }
            @Override public Headers getResponseHeaders() { return new Headers(); }
            @Override public URI getRequestURI() { return URI.create(path); }
            @Override public String getRequestMethod() { return method; }
            @Override public HttpContext getHttpContext() { return null; }
            @Override public void close() {}
            @Override public InputStream getRequestBody() { return new ByteArrayInputStream(new byte[0]); }
            @Override public OutputStream getResponseBody() { return new ByteArrayOutputStream(); }
            @Override public void sendResponseHeaders(int rCode, long responseLength) {}
            @Override public InetSocketAddress getRemoteAddress() { return new InetSocketAddress(0); }
            @Override public int getResponseCode() { return 200; }
            @Override public InetSocketAddress getLocalAddress() { return new InetSocketAddress(0); }
            @Override public String getProtocol() { return "HTTP/1.1"; }
            @Override public Object getAttribute(String name) { return null; }
            @Override public void setAttribute(String name, Object value) {}
            @Override public void setStreams(InputStream i, OutputStream o) {}
            @Override public HttpPrincipal getPrincipal() { return null; }
        };
    }
}
