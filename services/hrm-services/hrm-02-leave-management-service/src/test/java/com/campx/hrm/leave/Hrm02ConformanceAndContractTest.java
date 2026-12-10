package com.campx.hrm.leave;

import com.campx.hrm.leave.security.Hrm02SecurityContext;
import com.campx.hrm.leave.util.ProblemJson;
import com.campx.logger.security.GatewayHmacSecurityConfig;
import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpContext;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpPrincipal;
import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.Assert.*;

/**
 * Priority 2 static conformance, OpenAPI contract parity, zero-direct-SQL,
 * zero-parallel-infrastructure, gender redaction, and HMAC anti-spoof tests.
 */
public class Hrm02ConformanceAndContractTest {

    private static Path resolveRepoRoot() {
        Path p = Paths.get("").toAbsolutePath();
        while (p != null && !(Files.exists(p.resolve("pom.xml")) && Files.exists(p.resolve("frontend")))) {
            p = p.getParent();
        }
        assertNotNull("Could not locate repo root with pom.xml and frontend/", p);
        return p;
    }

    @Test
    public void openApiMatchesImplementedEndpoints_US005() throws Exception {
        Path repo = resolveRepoRoot();
        Path openapi = repo.resolve("services/hrm-services/hrm-02-leave-management-service/openapi.yaml");
        assertTrue("openapi.yaml must exist", Files.exists(openapi));
        String yaml = new String(Files.readAllBytes(openapi), StandardCharsets.UTF_8);

        List<String> requiredPaths = Arrays.asList(
                "/health",
                "/metrics",
                "/leave-types",
                "/policies",
                "/holidays",
                "/balances",
                "/applications",
                "/delegations",
                "/views/away-calendar",
                "/views/register",
                "/integrations/attendance/leave-outcomes",
                "/integrations/payroll/lwp-impact",
                "/integrations/exit/leave-summary",
                "/integrations/hrm01/events",
                "/integrations/employees/summary:batch"
        );
        for (String p : requiredPaths) {
            assertTrue("openapi.yaml missing path " + p, yaml.contains(p));
        }
    }

    @Test
    public void zeroDirectFrontendSqlAndZeroParallelInfra_US008_US063_US078() throws Exception {
        Path repo = resolveRepoRoot();
        List<Path> frontendLeaveDirs = Arrays.asList(
                repo.resolve("frontend/src/app/(dashboard)/college/leave"),
                repo.resolve("frontend/src/app/(dashboard)/faculty/leave"),
                repo.resolve("frontend/src/app/api/college/leave"),
                repo.resolve("frontend/src/app/api/faculty/leave")
        );
        for (Path dir : frontendLeaveDirs) {
            assertTrue("Frontend leave path must exist: " + dir, Files.exists(dir));
            Files.walk(dir).filter(Files::isRegularFile).forEach(f -> {
                try {
                    String content = new String(Files.readAllBytes(f), StandardCharsets.UTF_8);
                    assertFalse("Direct @/lib/db import forbidden in " + f, content.contains("@/lib/db"));
                } catch (Exception e) {
                    throw new RuntimeException(e);
                }
            });
        }

        Path hrm02Main = repo.resolve("services/hrm-services/hrm-02-leave-management-service/src/main");
        Files.walk(hrm02Main).filter(Files::isRegularFile).forEach(f -> {
            try {
                String content = new String(Files.readAllBytes(f), StandardCharsets.UTF_8);
                assertFalse("Kafka dependency forbidden in " + f, content.contains("org.apache.kafka"));
                assertFalse("RabbitMQ dependency forbidden in " + f, content.contains("com.rabbitmq"));
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
    }

    @Test
    public void genderNeverLoggedOrReturnedInDomainResponses_US074() throws Exception {
        Path repo = resolveRepoRoot();
        Path domainService = repo.resolve(
                "services/hrm-services/hrm-02-leave-management-service/src/main/java/com/campx/hrm/leave/service/Hrm02DomainService.java");
        String src = new String(Files.readAllBytes(domainService), StandardCharsets.UTF_8);
        assertFalse("Hrm02DomainService must not put gender into response/audit maps",
                src.contains("put(\"gender\"") || src.contains("log.info(\"gender"));
    }

    @Test
    public void forgedIdentityHeadersRejectedWithoutValidHmac_US019() {
        String prevEnabled = System.getProperty(GatewayHmacSecurityConfig.PROP_INTERNAL_AUTH_ENABLED);
        String prevSecret = System.getProperty("campx.gateway.hmac.secret");
        System.setProperty(GatewayHmacSecurityConfig.PROP_INTERNAL_AUTH_ENABLED, "true");
        System.setProperty("campx.gateway.hmac.secret", "unit-test-secret-key-32-chars-minimum");
        try {
            final Headers headers = new Headers();
            headers.add("X-User-Id", "00000000-0000-0000-0000-000000000001");
            headers.add("X-Tenant-Id", "00000000-0000-0000-0000-000000000002");
            headers.add("X-Role-Code", "HR_MANAGER");
            headers.add("X-Gateway-Timestamp", String.valueOf(System.currentTimeMillis()));
            headers.add("X-Gateway-Signature", "forged-invalid-signature");

            HttpExchange forgedExchange = new HttpExchange() {
                @Override public Headers getRequestHeaders() { return headers; }
                @Override public Headers getResponseHeaders() { return new Headers(); }
                @Override public URI getRequestURI() { return URI.create("/api/v1/hrm/02/applications"); }
                @Override public String getRequestMethod() { return "POST"; }
                @Override public HttpContext getHttpContext() { return null; }
                @Override public void close() {}
                @Override public InputStream getRequestBody() { return new ByteArrayInputStream(new byte[0]); }
                @Override public OutputStream getResponseBody() { return new ByteArrayOutputStream(); }
                @Override public void sendResponseHeaders(int rCode, long responseLength) {}
                @Override public InetSocketAddress getRemoteAddress() { return null; }
                @Override public int getResponseCode() { return 0; }
                @Override public InetSocketAddress getLocalAddress() { return null; }
                @Override public String getProtocol() { return "HTTP/1.1"; }
                @Override public Object getAttribute(String name) { return null; }
                @Override public void setAttribute(String name, Object value) {}
                @Override public void setStreams(InputStream i, OutputStream o) {}
                @Override public HttpPrincipal getPrincipal() { return null; }
            };

            try {
                Hrm02SecurityContext.authenticate(forgedExchange, new byte[0]);
                fail("Expected 401/403 when Gateway HMAC signature is forged");
            } catch (ProblemJson.ApiException ex) {
                assertTrue("Expected 401 or 403, got " + ex.getStatus(), ex.getStatus() == 401 || ex.getStatus() == 403);
            }
        } finally {
            if (prevEnabled == null) System.clearProperty(GatewayHmacSecurityConfig.PROP_INTERNAL_AUTH_ENABLED);
            else System.setProperty(GatewayHmacSecurityConfig.PROP_INTERNAL_AUTH_ENABLED, prevEnabled);
            if (prevSecret == null) System.clearProperty("campx.gateway.hmac.secret");
            else System.setProperty("campx.gateway.hmac.secret", prevSecret);
        }
    }
}
