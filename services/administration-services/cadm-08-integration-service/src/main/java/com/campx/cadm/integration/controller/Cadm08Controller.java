package com.campx.cadm.integration.controller;

import com.campx.cadm.integration.audit.DurableAuditWriter;
import com.campx.cadm.integration.courseimport.CourseCsvIntake;
import com.campx.cadm.integration.courseimport.CourseImportGatewayClient;
import com.campx.cadm.integration.security.Cadm08FeatureFlags;
import com.campx.cadm.integration.security.Cadm08PermissionDeniedException;
import com.campx.cadm.integration.security.Cadm08RateLimiter;
import com.campx.cadm.integration.security.Cadm08SafeErrors;
import com.campx.cadm.integration.security.CollegeScopeGuard;
import com.campx.cadm.integration.security.EndpointAllowlistSsrfGuard;
import com.campx.cadm.integration.security.GatewayHmacVerifier;
import com.campx.cadm.integration.security.UploadContentGuard;
import com.campx.cadm.integration.service.Cadm08DomainService;
import com.campx.cadm.integration.util.SimpleJsonParser;
import com.campx.cadm.integration.util.SimpleJsonWriter;
import com.campx.logger.CampXLogger;
import com.campx.logger.CampXLoggerFactory;
import com.campx.logger.context.LogContext;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * HTTP surface for CADM-08 Integration & Data Sync (:8114, /api/v1/cadm/08).
 */
public class Cadm08Controller implements HttpHandler {

    private static final CampXLogger logger = CampXLoggerFactory.getLogger(Cadm08Controller.class);

    private final Cadm08DomainService service;
    private final GatewayHmacVerifier hmacVerifier;
    private final Cadm08RateLimiter rateLimiter;

    public Cadm08Controller(Cadm08DomainService service) {
        this(service, new GatewayHmacVerifier(), new Cadm08RateLimiter());
    }

    public Cadm08Controller(Cadm08DomainService service, GatewayHmacVerifier hmacVerifier) {
        this(service, hmacVerifier, new Cadm08RateLimiter());
    }

    public Cadm08Controller(Cadm08DomainService service, GatewayHmacVerifier hmacVerifier, Cadm08RateLimiter rateLimiter) {
        this.service = service;
        this.hmacVerifier = hmacVerifier;
        this.rateLimiter = rateLimiter;
    }

    @Override
    public void handle(HttpExchange exchange) throws IOException {
        String method = exchange.getRequestMethod();
        String path = exchange.getRequestURI().getPath();
        String traceId = header(exchange, "X-Correlation-Id");
        if (traceId == null || traceId.trim().isEmpty()) {
            traceId = UUID.randomUUID().toString();
        }
        LogContext.put(LogContext.KEY_SERVICE, "CADM-08");
        LogContext.put(LogContext.KEY_TRACE_ID, traceId);

        try {
            if ("OPTIONS".equalsIgnoreCase(method)) {
                sendJson(exchange, 204, "");
                return;
            }
            if (("/health".equals(path) || path.endsWith("/health")) && "GET".equalsIgnoreCase(method)) {
                sendJson(exchange, 200, SimpleJsonWriter.toJson(service.health()));
                return;
            }
            if (path.endsWith("/openapi.json") && "GET".equalsIgnoreCase(method)) {
                sendJson(exchange, 200, openApiSkeleton());
                return;
            }

            byte[] bodyBytes = readAll(exchange.getRequestBody());
            GatewayHmacVerifier.VerificationResult auth = hmacVerifier.verify(exchange, method, path, bodyBytes);
            if (!auth.isSuccess()) {
                sendSafeError(exchange, auth.getStatus(), auth.getErrorCode(), auth.getMessage(), method, path, traceId);
                return;
            }

            CollegeScopeGuard.Scope scope = CollegeScopeGuard.resolve(
                    auth.getUserId(), auth.getTenantId(), auth.getCollegeId(), auth.getUserRole(),
                    queryParam(exchange, "collegeId"), queryParam(exchange, "tenantId"));

            if ("GET".equalsIgnoreCase(method) && path.endsWith("/overview")) {
                sendJson(exchange, 200, SimpleJsonWriter.toJson(service.overview(scope)));
                return;
            }
            if ("GET".equalsIgnoreCase(method) && path.endsWith("/catalogue")) {
                sendJson(exchange, 200, SimpleJsonWriter.toJson(service.catalogue(scope)));
                return;
            }
            if ("GET".equalsIgnoreCase(method) && path.endsWith("/fixture/catalogue")) {
                sendJson(exchange, 200, SimpleJsonWriter.toJson(service.fixtureCatalogue(scope)));
                return;
            }
            if ("POST".equalsIgnoreCase(method) && path.endsWith("/intake/validate")) {
                Map<String, Object> body = parseBody(bodyBytes);
                sendJson(exchange, 200, SimpleJsonWriter.toJson(service.validateIntake(scope, body)));
                return;
            }
            String bearer = header(exchange, "Authorization");
            if ("POST".equalsIgnoreCase(method) && path.endsWith("/course-import/intake-check")) {
                Map<String, Object> body = parseBody(bodyBytes);
                sendJson(exchange, 200, SimpleJsonWriter.toJson(service.courseImportIntakeCheck(scope, body)));
                return;
            }
            if ("POST".equalsIgnoreCase(method) && path.endsWith("/course-import/validate")) {
                Map<String, Object> body = parseBody(bodyBytes);
                sendJson(exchange, 200, SimpleJsonWriter.toJson(service.courseImportValidate(scope, body, bearer)));
                return;
            }
            if ("POST".equalsIgnoreCase(method) && path.endsWith("/course-import/commit")) {
                Map<String, Object> body = parseBody(bodyBytes);
                sendJson(exchange, 200, SimpleJsonWriter.toJson(service.courseImportCommit(scope, body, bearer)));
                return;
            }
            if ("POST".equalsIgnoreCase(method) && path.endsWith("/fixture/import")) {
                if (!rateLimiter.tryAcquire(scope.collegeId, scope.userId)) {
                    sendSafeError(exchange, 429, "CADM08_RATE_LIMITED",
                            "Too many integration requests. Please wait before trying again.", method, path, traceId);
                    return;
                }
                Map<String, Object> body = parseBody(bodyBytes);
                sendJson(exchange, 200, SimpleJsonWriter.toJson(service.submitFixtureImport(scope, body)));
                return;
            }
            if ("GET".equalsIgnoreCase(method) && path.endsWith("/export/status")) {
                sendJson(exchange, 200, SimpleJsonWriter.toJson(service.exportStatus(scope)));
                return;
            }
            if ("POST".equalsIgnoreCase(method) && path.endsWith("/export")) {
                sendJson(exchange, 200, SimpleJsonWriter.toJson(service.exportStatus(scope)));
                return;
            }
            if ("POST".equalsIgnoreCase(method) && path.endsWith("/connector/test")) {
                if (!Cadm08FeatureFlags.isRealFlowsEnabled() && !Cadm08FeatureFlags.isTestFixtureEnabled()) {
                    sendSafeError(exchange, 403, "CADM08_REAL_FLOWS_DISABLED",
                            Cadm08DomainService.MSG_REAL_FLOWS_DISABLED, method, path, traceId);
                    return;
                }
                Map<String, Object> body = parseBody(bodyBytes);
                sendJson(exchange, 200, SimpleJsonWriter.toJson(service.connectionTest(scope, body)));
                return;
            }
            if ("GET".equalsIgnoreCase(method) && path.endsWith("/history")) {
                sendJson(exchange, 200, SimpleJsonWriter.toJson(service.history(scope)));
                return;
            }
            if ("POST".equalsIgnoreCase(method) && path.endsWith("/util/redact")) {
                Map<String, Object> body = parseBody(bodyBytes);
                sendJson(exchange, 200, SimpleJsonWriter.toJson(service.redactSecrets(body)));
                return;
            }
            if ("POST".equalsIgnoreCase(method) && path.endsWith("/util/formula-safe")) {
                Map<String, Object> body = parseBody(bodyBytes);
                Map<String, Object> out = new LinkedHashMap<String, Object>();
                out.put("value", service.formulaSafe(body.get("value") == null ? "" : String.valueOf(body.get("value"))));
                out.put("httpSuccess", Boolean.TRUE);
                sendJson(exchange, 200, SimpleJsonWriter.toJson(out));
                return;
            }

            sendSafeError(exchange, 404, "CADM08_NOT_FOUND", "Integration endpoint not found.", method, path, traceId);
        } catch (CourseCsvIntake.IntakeException ex) {
            sendSafeError(exchange, 400, ex.getErrorCode(), ex.getMessage(), method, path, traceId);
        } catch (CourseImportGatewayClient.DestinationException ex) {
            if (ex.getHttpStatus() == 429 && ex.getRetryAfter() != null) {
                exchange.getResponseHeaders().set("Retry-After", ex.getRetryAfter());
            }
            sendSafeError(exchange, ex.getHttpStatus(), ex.getErrorCode(), ex.getMessage(), method, path, traceId);
        } catch (UploadContentGuard.GuardException ex) {
            sendSafeError(exchange, 400, ex.getErrorCode(), ex.getMessage(), method, path, traceId);
        } catch (EndpointAllowlistSsrfGuard.GuardException ex) {
            sendSafeError(exchange, 400, ex.getErrorCode(), ex.getMessage(), method, path, traceId);
        } catch (IllegalStateException ex) {
            String msg = ex.getMessage() == null ? "" : ex.getMessage();
            String code = "CADM08_STATE";
            String body = msg;
            int colon = msg.indexOf(':');
            if (colon > 0 && msg.substring(0, colon).startsWith("CADM08_")) {
                code = msg.substring(0, colon);
                body = msg.substring(colon + 1);
            }
            sendSafeError(exchange, 403, code, body, method, path, traceId);
        } catch (IllegalArgumentException ex) {
            sendSafeError(exchange, 400, "CADM08_BAD_REQUEST", ex.getMessage(), method, path, traceId);
        } catch (CollegeScopeGuard.ScopeException ex) {
            sendSafeError(exchange, 403, ex.getErrorCode(), ex.getMessage(), method, path, traceId);
        } catch (Cadm08PermissionDeniedException ex) {
            sendSafeError(exchange, 403, "CADM08_FORBIDDEN",
                    Cadm08SafeErrors.sanitize(ex.getMessage()), method, path, traceId);
        } catch (DurableAuditWriter.AuditUnavailableException ex) {
            sendSafeError(exchange, 503, "CADM08_AUDIT_UNAVAILABLE",
                    "Shared audit service is unavailable; action aborted.", method, path, traceId);
        } catch (Exception ex) {
            logger.error("CADM-08 unhandled error method={} path={} traceId={}", method, path, traceId);
            sendSafeError(exchange, 500, "CADM08_INTERNAL", Cadm08SafeErrors.sanitize(ex.getMessage()), method, path, traceId);
        } finally {
            LogContext.clear();
        }
    }

    private static Map<String, Object> parseBody(byte[] bodyBytes) {
        if (bodyBytes == null || bodyBytes.length == 0) {
            return new LinkedHashMap<String, Object>();
        }
        return SimpleJsonParser.parseObject(new String(bodyBytes, StandardCharsets.UTF_8));
    }

    private static String openApiSkeleton() {
        Map<String, Object> doc = new LinkedHashMap<String, Object>();
        doc.put("openapi", "3.0.3");
        doc.put("info", mapOf("title", "CADM-08 Integration & Data Sync", "version", "1.0.0-v1-fixture"));
        Map<String, Object> paths = new LinkedHashMap<String, Object>();
        paths.put("/api/v1/cadm/08/health", mapOf("get", mapOf("summary", "Health")));
        paths.put("/api/v1/cadm/08/overview", mapOf("get", mapOf("summary", "College integration overview")));
        paths.put("/api/v1/cadm/08/catalogue", mapOf("get", mapOf("summary", "Empty real catalogue")));
        paths.put("/api/v1/cadm/08/fixture/catalogue", mapOf("get", mapOf("summary", "Synthetic fixtures (test profile)")));
        paths.put("/api/v1/cadm/08/intake/validate", mapOf("post", mapOf("summary", "Validate intake content")));
        paths.put("/api/v1/cadm/08/fixture/import", mapOf("post", mapOf("summary", "Submit fixture import")));
        paths.put("/api/v1/cadm/08/course-import/intake-check", mapOf("post", mapOf("summary", "CSV text intake check for ACD-01")));
        paths.put("/api/v1/cadm/08/course-import/validate", mapOf("post", mapOf("summary", "Validate via ACD-01 through Gateway")));
        paths.put("/api/v1/cadm/08/course-import/commit", mapOf("post", mapOf("summary", "Commit via ACD-01 through Gateway")));
        paths.put("/api/v1/cadm/08/export/status", mapOf("get", mapOf("summary", "Export disabled status")));
        paths.put("/api/v1/cadm/08/connector/test", mapOf("post", mapOf("summary", "SSRF-guarded connector test")));
        paths.put("/api/v1/cadm/08/history", mapOf("get", mapOf("summary", "Operation history (SWITCH-OFF)")));
        doc.put("paths", paths);
        return SimpleJsonWriter.toJson(doc);
    }

    private static Map<String, Object> mapOf(String k, Object v) {
        Map<String, Object> m = new LinkedHashMap<String, Object>();
        m.put(k, v);
        return m;
    }

    private static Map<String, Object> mapOf(String k1, Object v1, String k2, Object v2) {
        Map<String, Object> m = new LinkedHashMap<String, Object>();
        m.put(k1, v1);
        m.put(k2, v2);
        return m;
    }

    private void sendSafeError(HttpExchange exchange, int status, String code, String message,
                               String method, String path, String traceId) throws IOException {
        Map<String, Object> err = new LinkedHashMap<String, Object>();
        err.put("error", code);
        err.put("message", Cadm08SafeErrors.sanitize(message));
        err.put("path", path);
        err.put("method", method);
        err.put("traceId", traceId);
        sendJson(exchange, status, SimpleJsonWriter.toJson(err));
    }

    private static void sendJson(HttpExchange exchange, int status, String body) throws IOException {
        byte[] bytes = body == null ? new byte[0] : body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json; charset=UTF-8");
        if (status == 204) {
            exchange.sendResponseHeaders(204, -1);
            return;
        }
        exchange.sendResponseHeaders(status, bytes.length);
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(bytes);
        }
    }

    private static byte[] readAll(InputStream in) throws IOException {
        if (in == null) return new byte[0];
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        int n;
        while ((n = in.read(buf)) >= 0) {
            out.write(buf, 0, n);
        }
        return out.toByteArray();
    }

    private static String header(HttpExchange exchange, String name) {
        return exchange.getRequestHeaders().getFirst(name);
    }

    private static String queryParam(HttpExchange exchange, String key) {
        String rawQuery = exchange.getRequestURI().getRawQuery();
        if (rawQuery == null || rawQuery.isEmpty()) return null;
        for (String pair : rawQuery.split("&")) {
            int idx = pair.indexOf('=');
            String k = idx > 0 ? pair.substring(0, idx) : pair;
            if (key.equals(k)) {
                String v = idx > 0 ? pair.substring(idx + 1) : "";
                try {
                    return URLDecoder.decode(v, "UTF-8");
                } catch (Exception e) {
                    return v;
                }
            }
        }
        return null;
    }
}
