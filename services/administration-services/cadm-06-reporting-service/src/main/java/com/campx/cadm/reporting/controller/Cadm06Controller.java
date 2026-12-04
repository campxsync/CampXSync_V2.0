package com.campx.cadm.reporting.controller;

import com.campx.cadm.reporting.audit.DurableAuditWriter;
import com.campx.cadm.reporting.registry.ParameterValidator;
import com.campx.cadm.reporting.security.Cadm06PermissionDeniedException;
import com.campx.cadm.reporting.security.Cadm06RateLimiter;
import com.campx.cadm.reporting.security.Cadm06SafeErrors;
import com.campx.cadm.reporting.security.CollegeScopeGuard;
import com.campx.cadm.reporting.security.GatewayHmacVerifier;
import com.campx.cadm.reporting.service.Cadm06DomainService;
import com.campx.cadm.reporting.util.SimpleJsonParser;
import com.campx.cadm.reporting.util.SimpleJsonWriter;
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

public class Cadm06Controller implements HttpHandler {

    private static final CampXLogger logger = CampXLoggerFactory.getLogger(Cadm06Controller.class);

    private final Cadm06DomainService service;
    private final GatewayHmacVerifier hmacVerifier;
    private final Cadm06RateLimiter rateLimiter;

    public Cadm06Controller(Cadm06DomainService service) {
        this(service, new GatewayHmacVerifier(), new Cadm06RateLimiter());
    }

    public Cadm06Controller(Cadm06DomainService service, GatewayHmacVerifier hmacVerifier) {
        this(service, hmacVerifier, new Cadm06RateLimiter());
    }

    public Cadm06Controller(Cadm06DomainService service, GatewayHmacVerifier hmacVerifier, Cadm06RateLimiter rateLimiter) {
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
        LogContext.put(LogContext.KEY_SERVICE, "CADM-06");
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
            String clientTenant = queryParam(exchange, "tenantId");
            CollegeScopeGuard.Scope scope = CollegeScopeGuard.resolve(
                    auth.getUserId(), auth.getTenantId(), auth.getCollegeId(), auth.getUserRole(),
                    clientCollege, clientTenant);

            if ("GET".equalsIgnoreCase(method) && path.endsWith("/overview")) {
                sendJson(exchange, 200, SimpleJsonWriter.toJson(service.overview(scope)));
                return;
            }
            if ("GET".equalsIgnoreCase(method) && path.endsWith("/available")) {
                sendJson(exchange, 200, SimpleJsonWriter.toJson(service.listAvailableReports(scope)));
                return;
            }
            if ("GET".equalsIgnoreCase(method) && path.endsWith("/catalogue")) {
                sendJson(exchange, 200, SimpleJsonWriter.toJson(service.getCatalogue(scope)));
                return;
            }
            if ("GET".equalsIgnoreCase(method) && path.endsWith("/dashboard")) {
                sendJson(exchange, 200, SimpleJsonWriter.toJson(service.getDashboard(scope)));
                return;
            }
            if ("POST".equalsIgnoreCase(method) && path.endsWith("/dashboard/arrangement/reset")) {
                sendJson(exchange, 200, SimpleJsonWriter.toJson(service.updateArrangement(scope, null, 0, true)));
                return;
            }
            if ("POST".equalsIgnoreCase(method) && path.endsWith("/dashboard/arrangement")) {
                Map<String, Object> bodyMap = SimpleJsonParser.parseObject(new String(bodyBytes, StandardCharsets.UTF_8));
                String code = bodyMap.get("reportCode") == null ? "" : String.valueOf(bodyMap.get("reportCode"));
                int pos = bodyMap.get("cardPosition") instanceof Number ? ((Number) bodyMap.get("cardPosition")).intValue() : 0;
                sendJson(exchange, 200, SimpleJsonWriter.toJson(service.updateArrangement(scope, code, pos, false)));
                return;
            }
            if ("POST".equalsIgnoreCase(method) && path.contains("/catalogue/") && path.endsWith("/enable")) {
                String code = extractMiddleCode(path, "/catalogue/", "/enable");
                sendJson(exchange, 200, SimpleJsonWriter.toJson(service.setReportEnabled(scope, code, true, false)));
                return;
            }
            if ("POST".equalsIgnoreCase(method) && path.contains("/catalogue/") && path.endsWith("/disable")) {
                String code = extractMiddleCode(path, "/catalogue/", "/disable");
                sendJson(exchange, 200, SimpleJsonWriter.toJson(service.setReportEnabled(scope, code, false, false)));
                return;
            }
            if ("POST".equalsIgnoreCase(method) && path.endsWith("/synthetic/settings")) {
                Map<String, Object> bodyMap = SimpleJsonParser.parseObject(new String(bodyBytes, StandardCharsets.UTF_8));
                boolean enabled = Boolean.TRUE.equals(bodyMap.get("enabled"));
                sendJson(exchange, 200, SimpleJsonWriter.toJson(service.setReportEnabled(
                        scope, com.campx.cadm.reporting.fixture.SyntheticStubSource.REPORT_CODE, enabled, true)));
                return;
            }
            if ("GET".equalsIgnoreCase(method) && path.endsWith("/schedules")) {
                sendJson(exchange, 200, SimpleJsonWriter.toJson(service.getScheduleStatus(scope)));
                return;
            }
            if ("POST".equalsIgnoreCase(method) && path.endsWith("/schedules")) {
                service.auditAction(scope, DurableAuditWriter.ACTION_DENIED, scope.collegeId.toString(),
                        "DENIED", "schedule_disabled_v1");
                sendSafeError(exchange, 403, "CADM06_SCHEDULING_DISABLED",
                        "Scheduled reports are not enabled.", method, path, traceId);
                return;
            }
            if ("POST".equalsIgnoreCase(method) && path.contains("/reports/") && path.endsWith("/export")) {
                String code = extractReportCode(path, "/export");
                sendJson(exchange, 200, SimpleJsonWriter.toJson(service.requestExport(scope, code, false)));
                return;
            }
            if ("GET".equalsIgnoreCase(method) && path.contains("/reports/") && !path.endsWith("/run") && !path.endsWith("/export")) {
                String code = extractReportCode(path, "");
                sendJson(exchange, 200, SimpleJsonWriter.toJson(service.getReportDetail(scope, code)));
                return;
            }
            if ("GET".equalsIgnoreCase(method) && path.endsWith("/synthetic/definition")) {
                sendJson(exchange, 200, SimpleJsonWriter.toJson(service.syntheticDefinition(scope)));
                return;
            }
            if ("POST".equalsIgnoreCase(method) && path.endsWith("/synthetic/run")) {
                if (!rateLimiter.tryAcquire(scope.collegeId, scope.userId)) {
                    service.auditAction(scope, DurableAuditWriter.ACTION_DENIED, scope.collegeId.toString(),
                            "DENIED", "rate_limit_exceeded");
                    sendSafeError(exchange, 429, "CADM06_RATE_LIMITED",
                            "Too many report requests. Please wait before trying again.", method, path, traceId);
                    return;
                }
                Map<String, Object> bodyMap = SimpleJsonParser.parseObject(new String(bodyBytes, StandardCharsets.UTF_8));
                @SuppressWarnings("unchecked")
                Map<String, Object> params = bodyMap.get("parameters") instanceof Map<?, ?>
                        ? (Map<String, Object>) bodyMap.get("parameters") : bodyMap;
                Integer page = parseIntOrNull(queryParam(exchange, "page"));
                Integer pageSize = parseIntOrNull(queryParam(exchange, "pageSize"));
                String clientDept = queryParam(exchange, "departmentId");
                if (clientDept == null && bodyMap.get("departmentId") != null) {
                    clientDept = String.valueOf(bodyMap.get("departmentId"));
                }
                UUID trustedTestDept = parseUuidOrNull(header(exchange, "X-Test-Department-Id"));
                sendJson(exchange, 200, SimpleJsonWriter.toJson(service.runSyntheticReport(
                        scope, params, page, pageSize, clientDept, trustedTestDept, traceId)));
                return;
            }
            if ("POST".equalsIgnoreCase(method) && path.contains("/reports/") && path.endsWith("/run")) {
                if (!rateLimiter.tryAcquire(scope.collegeId, scope.userId)) {
                    sendSafeError(exchange, 429, "CADM06_RATE_LIMITED",
                            "Too many report requests. Please wait before trying again.", method, path, traceId);
                    return;
                }
                String code = extractReportCode(path, "/run");
                Map<String, Object> bodyMap = SimpleJsonParser.parseObject(new String(bodyBytes, StandardCharsets.UTF_8));
                Integer page = parseIntOrNull(queryParam(exchange, "page"));
                Integer pageSize = parseIntOrNull(queryParam(exchange, "pageSize"));
                sendJson(exchange, 200, SimpleJsonWriter.toJson(service.runApprovedReport(
                        scope, code, bodyMap, page, pageSize, queryParam(exchange, "departmentId"), traceId)));
                return;
            }
            if ("GET".equalsIgnoreCase(method) && path.endsWith("/history")) {
                if (!rateLimiter.tryAcquire(scope.collegeId, scope.userId)) {
                    sendSafeError(exchange, 429, "CADM06_RATE_LIMITED",
                            "Too many history requests. Please wait before trying again.", method, path, traceId);
                    return;
                }
                Integer page = parseIntOrNull(queryParam(exchange, "page"));
                Integer pageSize = parseIntOrNull(queryParam(exchange, "pageSize"));
                sendJson(exchange, 200, SimpleJsonWriter.toJson(service.listHistory(
                        scope, queryParam(exchange, "reportCode"), queryParam(exchange, "runState"), page, pageSize)));
                return;
            }

            sendSafeError(exchange, 404, "CADM06_NOT_FOUND", "Reporting endpoint not found.", method, path, traceId);
        } catch (ParameterValidator.ValidationException ex) {
            sendSafeError(exchange, 400, "CADM06_INVALID_PARAMETER", ex.getMessage(), method, path, traceId);
        } catch (IllegalArgumentException ex) {
            String msg = ex.getMessage() == null ? "" : ex.getMessage();
            if (msg.startsWith("CADM06_REPORT_NOT_PUBLISHED:")) {
                sendSafeError(exchange, 404, "CADM06_REPORT_NOT_PUBLISHED", msg.substring("CADM06_REPORT_NOT_PUBLISHED:".length()), method, path, traceId);
            } else {
                sendSafeError(exchange, 400, "CADM06_BAD_REQUEST", msg, method, path, traceId);
            }
        } catch (CollegeScopeGuard.ScopeException ex) {
            sendSafeError(exchange, 403, ex.getErrorCode(), ex.getMessage(), method, path, traceId);
        } catch (Cadm06PermissionDeniedException ex) {
            sendSafeError(exchange, 403, "CADM06_FORBIDDEN", "Permission denied for reporting action.", method, path, traceId);
        } catch (DurableAuditWriter.AuditUnavailableException ex) {
            sendSafeError(exchange, 503, "CADM06_AUDIT_UNAVAILABLE", "Shared audit service is unavailable; action aborted.", method, path, traceId);
        } catch (Exception ex) {
            logger.error("CADM-06 unhandled error method={} path={} traceId={}", method, path, traceId);
            sendSafeError(exchange, 500, "CADM06_INTERNAL", Cadm06SafeErrors.sanitize(ex.getMessage()), method, path, traceId);
        } finally {
            LogContext.clear();
        }
    }

    private void sendSafeError(HttpExchange exchange, int status, String code, String message, String method, String path, String traceId) throws IOException {
        Map<String, Object> err = new LinkedHashMap<String, Object>();
        err.put("error", code);
        err.put("message", Cadm06SafeErrors.sanitize(message));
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

    private static String extractMiddleCode(String path, String prefix, String suffix) {
        int idx = path.indexOf(prefix);
        if (idx < 0) return "";
        String tail = path.substring(idx + prefix.length());
        if (tail.endsWith(suffix)) {
            return tail.substring(0, tail.length() - suffix.length());
        }
        return tail;
    }

    private static String extractReportCode(String path, String suffix) {
        int idx = path.indexOf("/reports/");
        if (idx < 0) return "";
        String tail = path.substring(idx + "/reports/".length());
        if (tail.endsWith(suffix)) {
            return tail.substring(0, tail.length() - suffix.length());
        }
        return tail;
    }

    private static Integer parseIntOrNull(String raw) {
        if (raw == null || raw.trim().isEmpty()) return null;
        try {
            return Integer.valueOf(Integer.parseInt(raw.trim()));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static UUID parseUuidOrNull(String raw) {
        if (raw == null || raw.trim().isEmpty()) return null;
        try {
            return UUID.fromString(raw.trim());
        } catch (IllegalArgumentException e) {
            return null;
        }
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
