package com.campx.cadm.resources.controller;

import com.campx.cadm.resources.adapter.SourceAdapterException;
import com.campx.cadm.resources.audit.DurableAuditWriter;
import com.campx.cadm.resources.security.Cadm05PermissionDeniedException;
import com.campx.cadm.resources.security.Cadm05PermissionMatrix;
import com.campx.cadm.resources.security.Cadm05RateLimiter;
import com.campx.cadm.resources.security.Cadm05SafeErrors;
import com.campx.cadm.resources.security.CollegeScopeGuard;
import com.campx.cadm.resources.security.GatewayHmacVerifier;
import com.campx.cadm.resources.service.Cadm05DomainService;
import com.campx.cadm.resources.util.SimpleJsonWriter;
import com.campx.logger.CampXLogger;
import com.campx.logger.CampXLoggerFactory;
import com.campx.logger.context.LogContext;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

public class Cadm05Controller implements HttpHandler {

    private static final CampXLogger logger = CampXLoggerFactory.getLogger(Cadm05Controller.class);

    private final Cadm05DomainService service;
    private final GatewayHmacVerifier hmacVerifier;
    private final Cadm05RateLimiter rateLimiter;

    public Cadm05Controller(Cadm05DomainService service) {
        this(service, new GatewayHmacVerifier(), new Cadm05RateLimiter());
    }

    public Cadm05Controller(Cadm05DomainService service, GatewayHmacVerifier hmacVerifier, Cadm05RateLimiter rateLimiter) {
        this.service = service;
        this.hmacVerifier = hmacVerifier;
        this.rateLimiter = rateLimiter;
    }

    @Override
    public void handle(HttpExchange exchange) throws IOException {
        String method = exchange.getRequestMethod();
        String path = exchange.getRequestURI().getPath();
        if (("/health".equals(path) || path.endsWith("/health")) && "GET".equalsIgnoreCase(method)) {
            Map<String, Object> health = new LinkedHashMap<String, Object>();
            health.put("status", "UP");
            health.put("service", "cadm-05-campus-resources-service");
            health.put("mode", "READ_ONLY");
            sendJson(exchange, 200, SimpleJsonWriter.toJson(health));
            return;
        }

        byte[] bodyBytes = readBody(exchange);
        String traceId = header(exchange, "X-Trace-Id");
        if (traceId == null || traceId.trim().isEmpty()) {
            traceId = UUID.randomUUID().toString();
        }
        GatewayHmacVerifier.VerificationResult auth = hmacVerifier.verify(exchange, method, path, bodyBytes);
        if (!auth.isSuccess()) {
            sendSafeError(exchange, auth.getStatus(), auth.getErrorCode(),
                    "You are not authorized for this action.", method, path, traceId);
            return;
        }

        LogContext.put(LogContext.KEY_SERVICE, "CADM-05");
        LogContext.put(LogContext.KEY_TRACE_ID, traceId);
        try {
            // US-005 / US-027: Zero writes enforced for every role including College Admin (R04)
            if (!"GET".equalsIgnoreCase(method)) {
                auditBestEffortOrFailClosed(auth, DurableAuditWriter.ACTION_WRITE_REFUSED,
                        "write_refused method=" + method + " path=" + path);
                sendSafeError(exchange, 405, "CADM05_READ_ONLY_V1",
                        "CADM-05 V1 is read-only. Create, update, delete, and mutation operations are disabled.",
                        method, path, traceId);
                return;
            }

            // US-028: No checklist, export, import, or bulk action in V1
            if (path.endsWith("/export") || path.endsWith("/download") || path.endsWith("/print-all")) {
                auditBestEffortOrFailClosed(auth, DurableAuditWriter.ACTION_DENIED, "export_disabled");
                sendSafeError(exchange, 403, "CADM05_EXPORT_DISABLED",
                        "Export and bulk download are disabled in CADM-05 V1.", method, path, traceId);
                return;
            }
            if (path.contains("/bulk") || path.endsWith("/import")) {
                auditBestEffortOrFailClosed(auth, DurableAuditWriter.ACTION_DENIED, "bulk_disabled");
                sendSafeError(exchange, 403, "CADM05_BULK_DISABLED",
                        "Bulk operations and imports are disabled in CADM-05 V1.", method, path, traceId);
                return;
            }
            if (path.contains("/checklist")) {
                auditBestEffortOrFailClosed(auth, DurableAuditWriter.ACTION_DENIED, "checklist_deferred");
                sendSafeError(exchange, 403, "CADM05_CHECKLIST_DEFERRED",
                        "Operational checklists are deferred and disabled in CADM-05 V1.", method, path, traceId);
                return;
            }

            String clientCollege = queryParam(exchange, "collegeId");
            if (clientCollege == null || clientCollege.trim().isEmpty()) {
                clientCollege = queryParam(exchange, "selectedCollegeId");
            }
            CollegeScopeGuard.Scope scope = service.requireScope(auth, clientCollege);

            // US-015 / BR-09: No department filtering; reject client-supplied departmentId
            String clientDept = queryParam(exchange, "departmentId");
            if (clientDept != null && !clientDept.trim().isEmpty()) {
                service.auditDenialOrWriteAttempt(scope.userId, scope.tenantId, scope.collegeId,
                        DurableAuditWriter.ACTION_DENIED, scope.collegeId.toString(),
                        "department_filter_rejected");
                sendSafeError(exchange, 400, "CADM05_DEPARTMENT_FILTER_UNSUPPORTED",
                        "Department filtering is not supported on Campus Resources.", method, path, traceId);
                return;
            }

            // US-029: Service-level rate limiting
            if (!rateLimiter.tryAcquire(scope.collegeId, scope.userId)) {
                service.auditDenialOrWriteAttempt(scope.userId, scope.tenantId, scope.collegeId,
                        DurableAuditWriter.ACTION_DENIED, scope.collegeId.toString(),
                        "rate_limit_exceeded");
                sendSafeError(exchange, 429, "CADM05_RATE_LIMITED",
                        "Too many resource requests. Please wait before trying again.", method, path, traceId);
                return;
            }

            if (path.endsWith("/overview")) {
                service.requireDbPermission(scope, Cadm05PermissionMatrix.RESOURCES_VIEW);
                sendJson(exchange, 200, SimpleJsonWriter.toJson(service.overview(scope)));
                return;
            }

            if (path.endsWith("/campuses")) {
                service.requireDbPermission(scope, Cadm05PermissionMatrix.RESOURCES_VIEW);
                String search = queryParam(exchange, "search");
                Integer limit = parseIntOrNull(queryParam(exchange, "limit"));
                Integer offset = parseIntOrNull(queryParam(exchange, "offset"));
                sendJson(exchange, 200, SimpleJsonWriter.toJson(service.listCampuses(scope, search, limit, offset)));
                return;
            }

            if (path.contains("/campuses/")) {
                service.requireDbPermission(scope, Cadm05PermissionMatrix.DETAIL_VIEW);
                UUID campusId = extractTrailingUuid(path);
                if (campusId == null) {
                    sendSafeError(exchange, 400, "CADM05_BAD_REQUEST", "Invalid campus identifier.", method, path, traceId);
                    return;
                }
                sendJson(exchange, 200, SimpleJsonWriter.toJson(service.getCampusDetail(scope, campusId)));
                return;
            }

            if (path.endsWith("/rooms")) {
                service.requireDbPermission(scope, Cadm05PermissionMatrix.RESOURCES_VIEW);
                String search = queryParam(exchange, "search");
                Integer limit = parseIntOrNull(queryParam(exchange, "limit"));
                Integer offset = parseIntOrNull(queryParam(exchange, "offset"));
                sendJson(exchange, 200, SimpleJsonWriter.toJson(service.searchRooms(scope, search, limit, offset)));
                return;
            }

            if (path.contains("/rooms/")) {
                service.requireDbPermission(scope, Cadm05PermissionMatrix.DETAIL_VIEW);
                UUID roomId = extractTrailingUuid(path);
                if (roomId == null) {
                    sendSafeError(exchange, 400, "CADM05_BAD_REQUEST", "Invalid room identifier.", method, path, traceId);
                    return;
                }
                sendJson(exchange, 200, SimpleJsonWriter.toJson(service.getRoomDetail(scope, roomId)));
                return;
            }

            if (path.endsWith("/decommissioned")) {
                service.requireDbPermission(scope, Cadm05PermissionMatrix.RESOURCES_VIEW);
                sendSafeError(exchange, 403, "CADM05_DECOMMISSIONED_HELD",
                        "Separate decommissioned view is HELD: source schemas do not provide a decommissioned status.",
                        method, path, traceId);
                return;
            }

            sendSafeError(exchange, 404, "CADM05_NOT_FOUND", "Endpoint not found.", method, path, traceId);
        } catch (CollegeScopeGuard.ScopeException ex) {
            auditBestEffortOrFailClosed(auth, DurableAuditWriter.ACTION_DENIED,
                    "scope_denied code=" + ex.getErrorCode());
            sendSafeError(exchange, 403, ex.getErrorCode(), ex.getMessage(), method, path, traceId);
        } catch (Cadm05PermissionDeniedException ex) {
            auditBestEffortOrFailClosed(auth, DurableAuditWriter.ACTION_DENIED,
                    "permission_denied key=" + ex.getPermissionCode());
            sendSafeError(exchange, 403, "CADM05_FORBIDDEN",
                    "You do not have permission for this Campus Resources action.", method, path, traceId);
        } catch (SourceAdapterException ex) {
            sendSafeError(exchange, ex.getHttpStatus(), ex.getErrorCode(), ex.getMessage(), method, path, traceId);
        } catch (DurableAuditWriter.AuditUnavailableException ex) {
            sendSafeError(exchange, 503, "CADM05_AUDIT_UNAVAILABLE",
                    "Shared audit is unavailable; denied operation failed closed.", method, path, traceId);
        } catch (Exception ex) {
            logger.error("CADM-05 unhandled error path={}", path, ex);
            sendSafeError(exchange, 500, "CADM05_INTERNAL_ERROR",
                    "An unexpected error occurred while reading campus resources.", method, path, traceId);
        } finally {
            LogContext.clear();
        }
    }

    private void auditBestEffortOrFailClosed(
            GatewayHmacVerifier.VerificationResult auth,
            String action,
            String note) {
        UUID userId = parseUuidOrNull(auth.getUserId());
        UUID tenantId = parseUuidOrNull(auth.getTenantId());
        UUID collegeId = parseUuidOrNull(auth.getCollegeId());
        if (userId != null && tenantId != null) {
            service.auditDenialOrWriteAttempt(userId, tenantId, collegeId, action,
                    collegeId != null ? collegeId.toString() : tenantId.toString(), note);
        }
    }

    private static UUID parseUuidOrNull(String raw) {
        if (raw == null || raw.trim().isEmpty()) return null;
        try { return UUID.fromString(raw.trim()); } catch (IllegalArgumentException e) { return null; }
    }

    private static UUID extractTrailingUuid(String path) {
        if (path == null) return null;
        String clean = path.endsWith("/") ? path.substring(0, path.length() - 1) : path;
        int idx = clean.lastIndexOf('/');
        if (idx < 0 || idx == clean.length() - 1) return null;
        try {
            return UUID.fromString(clean.substring(idx + 1));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static Integer parseIntOrNull(String raw) {
        if (raw == null || raw.trim().isEmpty()) return null;
        try { return Integer.valueOf(Integer.parseInt(raw.trim())); } catch (NumberFormatException e) { return null; }
    }

    private static String header(HttpExchange exchange, String name) {
        return exchange.getRequestHeaders().getFirst(name);
    }

    private static String queryParam(HttpExchange exchange, String name) {
        String q = exchange.getRequestURI().getRawQuery();
        if (q == null || q.isEmpty()) return null;
        for (String pair : q.split("&")) {
            int eq = pair.indexOf('=');
            String k = eq >= 0 ? pair.substring(0, eq) : pair;
            try {
                if (name.equals(URLDecoder.decode(k, "UTF-8"))) {
                    return eq >= 0 ? URLDecoder.decode(pair.substring(eq + 1), "UTF-8") : "";
                }
            } catch (Exception ignored) {
            }
        }
        return null;
    }

    private static byte[] readBody(HttpExchange exchange) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (InputStream in = exchange.getRequestBody()) {
            byte[] buf = new byte[4096];
            int n;
            while ((n = in.read(buf)) >= 0) {
                out.write(buf, 0, n);
            }
        }
        return out.toByteArray();
    }

    private void sendSafeError(HttpExchange exchange, int status, String code, String msg,
                               String method, String path, String traceId) throws IOException {
        sendJson(exchange, status, SimpleJsonWriter.toJson(Cadm05SafeErrors.envelope(status, code, msg, traceId)));
    }

    private static void sendJson(HttpExchange exchange, int status, String json) throws IOException {
        byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json; charset=UTF-8");
        exchange.sendResponseHeaders(status, bytes.length);
        exchange.getResponseBody().write(bytes);
        exchange.getResponseBody().close();
    }
}
