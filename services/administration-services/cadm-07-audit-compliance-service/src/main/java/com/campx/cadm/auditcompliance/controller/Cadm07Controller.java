package com.campx.cadm.auditcompliance.controller;

import com.campx.cadm.auditcompliance.audit.DurableAuditWriter;
import com.campx.cadm.auditcompliance.security.Cadm07PermissionDeniedException;
import com.campx.cadm.auditcompliance.security.Cadm07RateLimiter;
import com.campx.cadm.auditcompliance.security.Cadm07SafeErrors;
import com.campx.cadm.auditcompliance.security.CollegeScopeGuard;
import com.campx.cadm.auditcompliance.security.GatewayHmacVerifier;
import com.campx.cadm.auditcompliance.service.Cadm07DomainService;
import com.campx.cadm.auditcompliance.util.SimpleJsonParser;
import com.campx.cadm.auditcompliance.util.SimpleJsonWriter;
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

public class Cadm07Controller implements HttpHandler {

    private static final CampXLogger logger = CampXLoggerFactory.getLogger(Cadm07Controller.class);

    private final Cadm07DomainService service;
    private final GatewayHmacVerifier hmacVerifier;
    private final Cadm07RateLimiter rateLimiter;

    public Cadm07Controller(Cadm07DomainService service) {
        this(service, new GatewayHmacVerifier(), new Cadm07RateLimiter());
    }

    public Cadm07Controller(Cadm07DomainService service, GatewayHmacVerifier hmacVerifier) {
        this(service, hmacVerifier, new Cadm07RateLimiter());
    }

    public Cadm07Controller(Cadm07DomainService service, GatewayHmacVerifier hmacVerifier, Cadm07RateLimiter rateLimiter) {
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
        LogContext.put(LogContext.KEY_SERVICE, "CADM-07");
        LogContext.put(LogContext.KEY_TRACE_ID, traceId);

        try {
            if ("OPTIONS".equalsIgnoreCase(method)) {
                sendJson(exchange, 204, "");
                return;
            }
            if ("/health".equals(path) && "GET".equalsIgnoreCase(method)) {
                sendJson(exchange, 200, SimpleJsonWriter.toJson(service.health()));
                return;
            }
            if (path.endsWith("/health") && "GET".equalsIgnoreCase(method)) {
                sendJson(exchange, 200, SimpleJsonWriter.toJson(service.health()));
                return;
            }

            byte[] bodyBytes = readAll(exchange.getRequestBody());
            GatewayHmacVerifier.VerificationResult auth = hmacVerifier.verify(exchange, method, path, bodyBytes);
            if (!auth.isSuccess()) {
                sendSafeError(exchange, auth.getStatus(), auth.getErrorCode(), auth.getMessage(), method, path, traceId);
                return;
            }

            String clientCollege = queryParam(exchange, "collegeId");
            if (clientCollege == null) clientCollege = queryParam(exchange, "college_id");
            String clientTenant = queryParam(exchange, "tenantId");
            if (clientTenant == null) clientTenant = queryParam(exchange, "tenant_id");
            CollegeScopeGuard.Scope scope = CollegeScopeGuard.resolve(
                    auth.getUserId(), auth.getTenantId(), auth.getCollegeId(), auth.getUserRole(),
                    clientCollege, clientTenant);

            if (hasClientDepartmentClaim(exchange)) {
                service.departmentScopeDenied(scope);
                sendSafeError(exchange, 403, "CADM07_DEPARTMENT_SCOPE_DENIED",
                        "Department scope cannot be supplied by the client for CADM-07 authorization.",
                        method, path, traceId);
                return;
            }

            Map<String, String> queryFilters = queryParams(exchange);

            if ("GET".equalsIgnoreCase(method) && path.endsWith("/overview")) {
                sendJson(exchange, 200, SimpleJsonWriter.toJson(service.overview(scope)));
                return;
            }

            if ("GET".equalsIgnoreCase(method) && path.endsWith("/synthetic/audit/search")) {
                handleAuditSearch(exchange, scope, queryFilters, true, method, path, traceId);
                return;
            }
            if ("GET".equalsIgnoreCase(method) && path.contains("/synthetic/audit/events/")) {
                String eventId = extractTail(path, "/synthetic/audit/events/");
                handleAuditDetail(exchange, scope, eventId, true, method, path, traceId);
                return;
            }
            if ("GET".equalsIgnoreCase(method) && path.endsWith("/synthetic/controls")) {
                handleControlList(exchange, scope, queryFilters, true, method, path, traceId);
                return;
            }
            if ("GET".equalsIgnoreCase(method) && path.contains("/synthetic/controls/")) {
                String controlId = extractTail(path, "/synthetic/controls/");
                handleControlDetail(exchange, scope, controlId, true, method, path, traceId);
                return;
            }

            if ("GET".equalsIgnoreCase(method) && path.endsWith("/audit/search")) {
                handleAuditSearch(exchange, scope, queryFilters, false, method, path, traceId);
                return;
            }
            if ("GET".equalsIgnoreCase(method) && path.contains("/audit/events/") && !path.contains("/synthetic/")) {
                String eventId = extractTail(path, "/audit/events/");
                handleAuditDetail(exchange, scope, eventId, false, method, path, traceId);
                return;
            }
            if (("PUT".equalsIgnoreCase(method) || "PATCH".equalsIgnoreCase(method))
                    && path.contains("/audit/events/") && !path.contains("/synthetic/")) {
                String eventId = extractTail(path, "/audit/events/");
                sendJson(exchange, 405, SimpleJsonWriter.toJson(service.appendOnlyDenied(scope, eventId, method)));
                return;
            }
            if ("DELETE".equalsIgnoreCase(method) && path.contains("/audit/events/") && !path.contains("/synthetic/")) {
                String eventId = extractTail(path, "/audit/events/");
                sendJson(exchange, 404, SimpleJsonWriter.toJson(service.appendOnlyDenied(scope, eventId, method)));
                return;
            }

            if ("GET".equalsIgnoreCase(method) && path.endsWith("/controls") && !path.contains("/synthetic/")) {
                handleControlList(exchange, scope, queryFilters, false, method, path, traceId);
                return;
            }
            if ("GET".equalsIgnoreCase(method) && path.contains("/controls/") && !path.contains("/synthetic/")) {
                String controlId = extractTail(path, "/controls/");
                handleControlDetail(exchange, scope, controlId, false, method, path, traceId);
                return;
            }

            String bodyText = new String(bodyBytes, StandardCharsets.UTF_8);

            if ("GET".equalsIgnoreCase(method) && path.endsWith("/history")) {
                sendJson(exchange, 200, SimpleJsonWriter.toJson(service.workflow().listHistory(scope, queryFilters)));
                return;
            }

            if ("POST".equalsIgnoreCase(method) && path.endsWith("/evidence") && !path.contains("/evidence/")) {
                sendJson(exchange, 200, SimpleJsonWriter.toJson(service.workflow().submitEvidence(scope, bodyText)));
                return;
            }
            if ("POST".equalsIgnoreCase(method) && path.endsWith("/evidence/review")) {
                sendJson(exchange, 200, SimpleJsonWriter.toJson(service.workflow().reviewEvidence(scope, bodyText)));
                return;
            }
            if ("POST".equalsIgnoreCase(method) && path.endsWith("/evidence/approve")) {
                sendJson(exchange, 200, SimpleJsonWriter.toJson(service.workflow().approveEvidence(scope, bodyText)));
                return;
            }
            if ("POST".equalsIgnoreCase(method) && path.contains("/evidence/") && path.endsWith("/download")) {
                String submissionId = extractBetween(path, "/evidence/", "/download");
                sendJson(exchange, 200, SimpleJsonWriter.toJson(service.workflow().downloadEvidence(scope, submissionId)));
                return;
            }
            if ("POST".equalsIgnoreCase(method) && path.endsWith("/export")) {
                sendJson(exchange, 200, SimpleJsonWriter.toJson(service.workflow().exportEvidenceZip(scope, bodyText)));
                return;
            }
            if ("POST".equalsIgnoreCase(method) && path.endsWith("/remediation") && !path.contains("/remediation/")) {
                sendJson(exchange, 200, SimpleJsonWriter.toJson(service.workflow().createRemediation(scope, bodyText)));
                return;
            }
            if ("POST".equalsIgnoreCase(method) && path.contains("/remediation/") && path.endsWith("/transition")) {
                String remediationId = extractBetween(path, "/remediation/", "/transition");
                sendJson(exchange, 200, SimpleJsonWriter.toJson(
                        service.workflow().transitionRemediation(scope, remediationId, bodyText)));
                return;
            }
            if ("GET".equalsIgnoreCase(method) && path.contains("/remediation/") && !path.endsWith("/transition")) {
                String remediationId = extractTail(path, "/remediation/");
                sendJson(exchange, 200, SimpleJsonWriter.toJson(service.workflow().getRemediation(scope, remediationId)));
                return;
            }
            if ("POST".equalsIgnoreCase(method) && path.endsWith("/notes")) {
                sendJson(exchange, 200, SimpleJsonWriter.toJson(service.workflow().createNote(scope, bodyText)));
                return;
            }
            if ("GET".equalsIgnoreCase(method) && path.endsWith("/notes")) {
                sendJson(exchange, 200, SimpleJsonWriter.toJson(service.workflow().listNotes(scope, queryFilters)));
                return;
            }
            if ("POST".equalsIgnoreCase(method) && path.endsWith("/authority/grants")) {
                sendJson(exchange, 200, SimpleJsonWriter.toJson(service.workflow().grantAuthority(scope, bodyText)));
                return;
            }

            sendSafeError(exchange, 404, "CADM07_NOT_FOUND", "Audit & Compliance endpoint not found.", method, path, traceId);
        } catch (IllegalArgumentException ex) {
            String msg = ex.getMessage() == null ? "" : ex.getMessage();
            if (msg.startsWith("CADM07_UNKNOWN_FILTER:")) {
                sendSafeError(exchange, 400, "CADM07_UNKNOWN_FILTER", msg.substring("CADM07_UNKNOWN_FILTER:".length()), method, path, traceId);
            } else {
                sendSafeError(exchange, 400, "CADM07_BAD_REQUEST", msg, method, path, traceId);
            }
        } catch (IllegalStateException ex) {
            String msg = ex.getMessage() == null ? "" : ex.getMessage();
            if (msg.startsWith("CADM07_FIXTURE_DISABLED:")) {
                sendSafeError(exchange, 403, "CADM07_FIXTURE_DISABLED", msg.substring("CADM07_FIXTURE_DISABLED:".length()), method, path, traceId);
            } else if (msg.startsWith("CADM07_SOD_VIOLATION:")) {
                sendSafeError(exchange, 403, "CADM07_SOD_VIOLATION", msg.substring("CADM07_SOD_VIOLATION:".length()), method, path, traceId);
            } else if (msg.startsWith("CADM07_CONCURRENCY:")) {
                sendSafeError(exchange, 409, "CADM07_CONCURRENCY", msg.substring("CADM07_CONCURRENCY:".length()), method, path, traceId);
            } else if (msg.startsWith("CADM07_NOTE_IMMUTABLE:")) {
                sendSafeError(exchange, 409, "CADM07_NOTE_IMMUTABLE", msg.substring("CADM07_NOTE_IMMUTABLE:".length()), method, path, traceId);
            } else if (msg.contains("AUDIT_SOURCE_UNAVAILABLE") || msg.contains("CONTROL_SOURCE_UNAVAILABLE")
                    || msg.contains("STORAGE_UNAVAILABLE")) {
                sendSafeError(exchange, 503, "CADM07_SOURCE_UNAVAILABLE",
                        msg.contains("STORAGE") ? "Evidence storage unavailable. Try again later."
                                : Cadm07DomainService.MSG_AUDIT_UNAVAILABLE, method, path, traceId);
            } else {
                sendSafeError(exchange, 500, "CADM07_INTERNAL", Cadm07SafeErrors.sanitize(msg), method, path, traceId);
            }
        } catch (CollegeScopeGuard.ScopeException ex) {
            sendSafeError(exchange, 403, ex.getErrorCode(), ex.getMessage(), method, path, traceId);
        } catch (Cadm07PermissionDeniedException ex) {
            sendSafeError(exchange, 403, "CADM07_FORBIDDEN", "Permission denied for Audit & Compliance action.", method, path, traceId);
        } catch (DurableAuditWriter.AuditUnavailableException ex) {
            sendSafeError(exchange, 503, "CADM07_AUDIT_UNAVAILABLE",
                    "Shared audit service is unavailable; action aborted.", method, path, traceId);
        } catch (Exception ex) {
            logger.error("CADM-07 unhandled error method={} path={} traceId={}", method, path, traceId);
            sendSafeError(exchange, 500, "CADM07_INTERNAL", Cadm07SafeErrors.sanitize(ex.getMessage()), method, path, traceId);
        } finally {
            LogContext.clear();
        }
    }

    private void handleAuditSearch(HttpExchange exchange, CollegeScopeGuard.Scope scope, Map<String, String> filters,
                                   boolean synthetic, String method, String path, String traceId) throws IOException {
        if (!rateLimiter.tryAcquire(scope.collegeId, scope.userId)) {
            sendSafeError(exchange, 429, "CADM07_RATE_LIMITED",
                    "Too many audit search requests. Please wait before trying again.", method, path, traceId);
            return;
        }
        Map<String, Object> payload = service.searchAudit(scope, filters, synthetic);
        int status = Boolean.FALSE.equals(payload.get("httpSuccess")) ? 503 : 200;
        sendJson(exchange, status, SimpleJsonWriter.toJson(payload));
    }

    private void handleAuditDetail(HttpExchange exchange, CollegeScopeGuard.Scope scope, String eventId,
                                   boolean synthetic, String method, String path, String traceId) throws IOException {
        Map<String, Object> payload = service.getAuditEvent(scope, eventId, synthetic);
        int status = Boolean.FALSE.equals(payload.get("httpSuccess")) ? 503 : 200;
        sendJson(exchange, status, SimpleJsonWriter.toJson(payload));
    }

    private void handleControlList(HttpExchange exchange, CollegeScopeGuard.Scope scope, Map<String, String> filters,
                                   boolean synthetic, String method, String path, String traceId) throws IOException {
        if (!rateLimiter.tryAcquire(scope.collegeId, scope.userId)) {
            sendSafeError(exchange, 429, "CADM07_RATE_LIMITED",
                    "Too many checklist requests. Please wait before trying again.", method, path, traceId);
            return;
        }
        Map<String, Object> payload = service.listControls(scope, filters, synthetic);
        int status = Boolean.FALSE.equals(payload.get("httpSuccess")) ? 503 : 200;
        sendJson(exchange, status, SimpleJsonWriter.toJson(payload));
    }

    private void handleControlDetail(HttpExchange exchange, CollegeScopeGuard.Scope scope, String controlId,
                                     boolean synthetic, String method, String path, String traceId) throws IOException {
        Map<String, Object> payload = service.getControl(scope, controlId, synthetic);
        int status = Boolean.FALSE.equals(payload.get("httpSuccess")) ? 503 : 200;
        sendJson(exchange, status, SimpleJsonWriter.toJson(payload));
    }

    private static boolean hasClientDepartmentClaim(HttpExchange exchange) {
        String dept = queryParam(exchange, "departmentId");
        if (dept == null || dept.trim().isEmpty()) {
            dept = queryParam(exchange, "department_id");
        }
        if (dept != null && !dept.trim().isEmpty()) return true;
        String headerDept = exchange.getRequestHeaders().getFirst("X-Department-Id");
        return headerDept != null && !headerDept.trim().isEmpty();
    }

    private void sendSafeError(HttpExchange exchange, int status, String code, String message, String method, String path, String traceId) throws IOException {
        Map<String, Object> err = new LinkedHashMap<String, Object>();
        err.put("error", code);
        err.put("message", Cadm07SafeErrors.sanitize(message));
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

    private static String extractTail(String path, String marker) {
        int idx = path.indexOf(marker);
        if (idx < 0) return "";
        return path.substring(idx + marker.length());
    }

    private static String extractBetween(String path, String startMarker, String endMarker) {
        int start = path.indexOf(startMarker);
        if (start < 0) return "";
        start += startMarker.length();
        int end = path.indexOf(endMarker, start);
        if (end < 0) return path.substring(start);
        return path.substring(start, end);
    }

    private static Map<String, String> queryParams(HttpExchange exchange) {
        Map<String, String> out = new LinkedHashMap<String, String>();
        String rawQuery = exchange.getRequestURI().getRawQuery();
        if (rawQuery == null || rawQuery.isEmpty()) return out;
        for (String pair : rawQuery.split("&")) {
            int idx = pair.indexOf('=');
            String k = idx > 0 ? pair.substring(0, idx) : pair;
            String v = idx > 0 ? pair.substring(idx + 1) : "";
            try {
                out.put(k, URLDecoder.decode(v, "UTF-8"));
            } catch (Exception e) {
                out.put(k, v);
            }
        }
        return out;
    }

    private static String queryParam(HttpExchange exchange, String key) {
        return queryParams(exchange).get(key);
    }
}