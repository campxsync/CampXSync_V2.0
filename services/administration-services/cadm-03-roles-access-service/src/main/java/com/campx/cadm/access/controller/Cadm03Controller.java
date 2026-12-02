package com.campx.cadm.access.controller;

import com.campx.cadm.access.security.Cadm03PermissionDeniedException;
import com.campx.cadm.access.security.Cadm03PermissionMatrix;
import com.campx.cadm.access.security.Cadm03SafeErrors;
import com.campx.cadm.access.security.CollegeScopeGuard;
import com.campx.cadm.access.security.GatewayHmacVerifier;
import com.campx.cadm.access.service.Cadm03DomainService;
import com.campx.cadm.access.service.Cadm03MutationService;
import com.campx.cadm.access.workflow.Cadm03WorkflowException;
import com.campx.logger.CampXLogger;
import com.campx.logger.CampXLoggerFactory;
import com.campx.logger.context.LogContext;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.UUID;

/**
 * CADM-03 HTTP controller. Mutations return 501; reads require gateway HMAC when internal auth is enabled.
 */
public class Cadm03Controller implements HttpHandler {
    private static final CampXLogger logger = CampXLoggerFactory.getLogger(Cadm03Controller.class);
    private final Cadm03DomainService service;
    private final Cadm03MutationService mutations;
    private final GatewayHmacVerifier hmacVerifier = new GatewayHmacVerifier();

    public Cadm03Controller(Cadm03DomainService service) {
        this(service, new Cadm03MutationService());
    }

    public Cadm03Controller(Cadm03DomainService service, Cadm03MutationService mutations) {
        this.service = service == null ? new Cadm03DomainService() : service;
        this.mutations = mutations == null ? new Cadm03MutationService() : mutations;
    }

    @Override
    public void handle(HttpExchange exchange) throws IOException {
        String method = exchange.getRequestMethod();
        String path = exchange.getRequestURI().getPath();
        if ("GET".equalsIgnoreCase(method) && (path.endsWith("/health") || "/health".equals(path))) {
            sendJson(exchange, 200, toJson(service.health()));
            return;
        }

        byte[] bodyBytes = readAll(exchange.getRequestBody());
        String traceId = header(exchange, "X-Trace-Id");
        if (traceId == null || traceId.trim().isEmpty()) traceId = UUID.randomUUID().toString();

        if (isMutation(method)) {
            GatewayHmacVerifier.VerificationResult auth = hmacVerifier.verify(exchange, method, path, bodyBytes);
            if (!auth.isSuccess()) {
                sendSafeError(exchange, auth.getStatus(), auth.getErrorCode(),
                        "You are not authorized for this action.", method, path, "hmac-refused", traceId);
                return;
            }
            LogContext.put(LogContext.KEY_SERVICE, "CADM-03");
            LogContext.put(LogContext.KEY_TRACE_ID, traceId);
            try {
                String clientCollege = queryParam(exchange, "collegeId");
                CollegeScopeGuard.Scope scope = service.requireScope(auth, clientCollege);
                if ("POST".equalsIgnoreCase(method) && path.endsWith("/requests")) {
                    sendJson(exchange, 201, toJson(mutations.submit(scope, bodyBytes, traceId)));
                    return;
                }
                if ("POST".equalsIgnoreCase(method) && path.endsWith("/delegations")) {
                    sendJson(exchange, 201, toJson(mutations.issueDelegation(scope, bodyBytes, traceId)));
                    return;
                }
                UUID delegationIdMut = extractDelegationIdIfRevoke(path);
                if (delegationIdMut != null && "POST".equalsIgnoreCase(method)
                        && path.contains("/delegations/") && path.endsWith("/revoke")) {
                    sendJson(exchange, 200, toJson(mutations.revokeDelegationRecord(scope, delegationIdMut, traceId)));
                    return;
                }
                UUID requestId = extractRequestId(path);
                if (requestId != null && "POST".equalsIgnoreCase(method)) {
                    if (path.endsWith("/cancel")) {
                        sendJson(exchange, 200, toJson(mutations.cancel(scope, requestId, traceId)));
                        return;
                    }
                    if (path.endsWith("/approve")) {
                        sendJson(exchange, 200, toJson(mutations.approve(scope, requestId, bodyBytes, traceId)));
                        return;
                    }
                    if (path.endsWith("/reject")) {
                        sendJson(exchange, 200, toJson(mutations.reject(scope, requestId, bodyBytes, traceId)));
                        return;
                    }
                    if (path.endsWith("/apply")) {
                        sendJson(exchange, 200, toJson(mutations.apply(scope, requestId, traceId)));
                        return;
                    }
                }
                UUID assignmentId = extractAssignmentIdIfRevoke(path);
                if (assignmentId != null && "POST".equalsIgnoreCase(method) && path.contains("/assignments/")
                        && path.endsWith("/revoke")) {
                    sendJson(exchange, 200, toJson(mutations.revoke(scope, assignmentId, traceId)));
                    return;
                }
                sendSafeError(exchange, 404, "CADM03_NOT_FOUND",
                        "That path is not available on CADM-03.", method, path, "unknown mutation", traceId);
            } catch (CollegeScopeGuard.ScopeException scopeEx) {
                sendSafeError(exchange, 403, scopeEx.getCode(), scopeEx.getMessage(), method, path, scopeEx.getMessage(), traceId);
            } catch (Cadm03PermissionDeniedException denied) {
                sendSafeError(exchange, 403, denied.getErrorCode(),
                        "You do not have permission for this action.", method, path,
                        denied.getPermissionCode(), traceId);
            } catch (Cadm03WorkflowException wf) {
                sendSafeError(exchange, wf.getHttpStatus(), wf.getErrorCode(), wf.getMessage(), method, path,
                        wf.getMessage(), traceId);
            } catch (RuntimeException ex) {
                if (isConflictException(ex)) {
                    logger.warn("CADM-03 concurrency conflict path={} requestRef={}", path, traceId);
                    sendSafeError(exchange, 409, "CADM03_STATUS_CONFLICT",
                            "This request or assignment was updated concurrently. Reload and try again.",
                            method, path, "CADM03_STATUS_CONFLICT", traceId);
                } else {
                    logger.error("CADM-03 mutation error path={} requestRef={}", path, traceId, ex);
                    sendSafeError(exchange, 503, "CADM03_SERVICE_UNAVAILABLE",
                            "Roles and access action is temporarily unavailable.", method, path, ex.getMessage(), traceId);
                }
            }
            return;
        }

        GatewayHmacVerifier.VerificationResult auth = hmacVerifier.verify(exchange, method, path, bodyBytes);
        if (!auth.isSuccess()) {
            sendSafeError(exchange, auth.getStatus(), auth.getErrorCode(),
                    "You are not authorized for this action.", method, path, "hmac-refused", traceId);
            return;
        }
        LogContext.put(LogContext.KEY_SERVICE, "CADM-03");
        LogContext.put(LogContext.KEY_TRACE_ID, traceId);
        try {
            String clientCollege = queryParam(exchange, "collegeId");
            CollegeScopeGuard.Scope scope = service.requireScope(auth, clientCollege);

            if ("GET".equalsIgnoreCase(method) && path.endsWith("/overview")) {
                service.requireDbPermission(scope, Cadm03PermissionMatrix.ACCESS_VIEW);
                sendJson(exchange, 200, toJson(service.overview(scope)));
                return;
            }
            if ("GET".equalsIgnoreCase(method) && path.endsWith("/catalogue")) {
                sendJson(exchange, 200, toJson(service.catalogue(scope)));
                return;
            }
            if ("GET".equalsIgnoreCase(method) && path.endsWith("/audit-trail")) {
                service.requireDbPermission(scope, com.campx.cadm.access.security.Cadm03PermissionMatrix.ACCESS_VIEW);
                String prefix = queryParam(exchange, "actionPrefix");
                String limitRaw = queryParam(exchange, "limit");
                int limit = 100;
                try {
                    if (limitRaw != null) limit = Integer.parseInt(limitRaw);
                } catch (NumberFormatException ignored) { /* default */ }
                sendJson(exchange, 200, toJson(service.auditTrail(scope, prefix, limit)));
                return;
            }
            if ("GET".equalsIgnoreCase(method) && path.endsWith("/access-review")) {
                String status = queryParam(exchange, "status");
                String role = queryParam(exchange, "role");
                String expired = queryParam(exchange, "expiredOnly");
                Boolean expiredOnly = expired == null ? null : "true".equalsIgnoreCase(expired);
                sendJson(exchange, 200, toJson(service.accessReview(scope, status, role, expiredOnly)));
                return;
            }
            if ("GET".equalsIgnoreCase(method) && path.endsWith("/notifications")) {
                sendJson(exchange, 200, toJson(service.notificationQueue(scope)));
                return;
            }
            if ("GET".equalsIgnoreCase(method) && path.endsWith("/delegations")) {
                sendJson(exchange, 200, toJson(service.delegations(scope)));
                return;
            }
            if ("GET".equalsIgnoreCase(method) && path.endsWith("/assignments")) {
                sendJson(exchange, 200, toJson(service.assignments(scope)));
                return;
            }
            if ("GET".equalsIgnoreCase(method) && path.endsWith("/effective-access")) {
                UUID subject = parseSubjectUserId(exchange);
                if (subject == null) {
                    sendSafeError(exchange, 400, "CADM03_BAD_REQUEST",
                            "Query parameter subjectUserId is required.", method, path, "missing subject", traceId);
                    return;
                }
                sendJson(exchange, 200, toJson(service.effectiveAccess(scope, subject)));
                return;
            }
            if ("GET".equalsIgnoreCase(method) && pathContainsAssignmentId(path)) {
                UUID id = extractAssignmentId(path);
                Map<String, Object> detail = service.assignmentDetail(scope, id);
                if (detail.get("item") == null) {
                    sendSafeError(exchange, 404, "CADM03_NOT_FOUND",
                            "That assignment could not be found in this college.",
                            method, path, "assignment missing", traceId);
                    return;
                }
                sendJson(exchange, 200, toJson(detail));
                return;
            }
            sendSafeError(exchange, 404, "CADM03_NOT_FOUND",
                    "That path is not available on CADM-03.", method, path, "unknown path", traceId);
        } catch (CollegeScopeGuard.ScopeException scopeEx) {
            sendSafeError(exchange, 403, scopeEx.getCode(), scopeEx.getMessage(), method, path, scopeEx.getMessage(), traceId);
        } catch (Cadm03PermissionDeniedException denied) {
            sendSafeError(exchange, 403, denied.getErrorCode(),
                    "You do not have permission for this action.", method, path,
                    denied.getPermissionCode(), traceId);
        } catch (RuntimeException ex) {
            logger.error("CADM-03 unexpected error path={} requestRef={}", path, traceId, ex);
            sendSafeError(exchange, 503, "CADM03_SERVICE_UNAVAILABLE",
                    "Roles and access data is temporarily unavailable.", method, path, ex.getMessage(), traceId);
        }
    }

    private static boolean isMutation(String method) {
        if (method == null) return false;
        String m = method.toUpperCase();
        return "POST".equals(m) || "PUT".equals(m) || "PATCH".equals(m) || "DELETE".equals(m);
    }

    private static boolean pathContainsAssignmentId(String path) {
        if (path == null) return false;
        String marker = "/assignments/";
        int idx = path.indexOf(marker);
        if (idx < 0) return false;
        String rest = path.substring(idx + marker.length());
        if (rest.length() < 36) return false;
        String idPart = rest.length() == 36 ? rest : rest.substring(0, 36);
        try {
            UUID.fromString(idPart);
            return true;
        } catch (IllegalArgumentException ex) {
            return false;
        }
    }

    private static UUID extractAssignmentId(String path) {
        String marker = "/assignments/";
        int idx = path.indexOf(marker);
        String rest = path.substring(idx + marker.length());
        String id = rest.length() >= 36 ? rest.substring(0, 36) : rest;
        return UUID.fromString(id);
    }

    private static UUID extractRequestId(String path) {
        String marker = "/requests/";
        int idx = path.indexOf(marker);
        if (idx < 0) return null;
        String rest = path.substring(idx + marker.length());
        if (rest.length() < 36) return null;
        String idPart = rest.substring(0, 36);
        try {
            return UUID.fromString(idPart);
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    private static UUID extractAssignmentIdIfRevoke(String path) {
        if (path == null || !path.contains("/assignments/")) return null;
        try {
            return extractAssignmentId(path);
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    private static UUID extractDelegationIdIfRevoke(String path) {
        if (path == null || !path.contains("/delegations/")) return null;
        String marker = "/delegations/";
        int idx = path.indexOf(marker);
        if (idx < 0) return null;
        String rest = path.substring(idx + marker.length());
        if (rest.length() < 36) return null;
        try {
            return UUID.fromString(rest.substring(0, 36));
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    private static UUID parseSubjectUserId(HttpExchange exchange) {
        String raw = queryParam(exchange, "subjectUserId");
        if (raw == null || raw.trim().isEmpty()) return null;
        try {
            return UUID.fromString(raw.trim());
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    private static String queryParam(HttpExchange exchange, String name) {
        String q = exchange.getRequestURI().getRawQuery();
        if (q == null || q.isEmpty()) return null;
        String[] parts = q.split("&");
        for (String part : parts) {
            int eq = part.indexOf('=');
            if (eq <= 0) continue;
            String key = part.substring(0, eq);
            if (name.equals(key)) {
                try {
                    return java.net.URLDecoder.decode(part.substring(eq + 1), "UTF-8");
                } catch (Exception e) {
                    return part.substring(eq + 1);
                }
            }
        }
        return null;
    }

    private static String header(HttpExchange exchange, String name) {
        return exchange.getRequestHeaders().getFirst(name);
    }

    private static byte[] readAll(InputStream in) throws IOException {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        int n;
        while ((n = in.read(buf)) >= 0) {
            if (n > 0) bos.write(buf, 0, n);
        }
        return bos.toByteArray();
    }

    private static boolean isConflictException(Throwable ex) {
        return Cadm03MutationService.isStatusConflict(ex);
    }

    private static void sendSafeError(HttpExchange exchange, int status, String code, String detail,
                                      String method, String path, String serverDetail, String requestRef)
            throws IOException {
        String scrubbed = Cadm03SafeErrors.scrubForLog(serverDetail);
        logger.warn("CADM-03 refused path={} code={} requestRef={} detail={}", path, code, requestRef, scrubbed);
        Map<String, Object> body = Cadm03SafeErrors.envelope(code, detail, method, path, requestRef);
        sendJson(exchange, status, toJson(body));
    }

    private static void sendJson(HttpExchange exchange, int status, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
        exchange.sendResponseHeaders(status, bytes.length);
        OutputStream os = exchange.getResponseBody();
        os.write(bytes);
        os.close();
    }

    private static String toJson(Map<String, Object> map) {
        return writeValue(map);
    }

    @SuppressWarnings("unchecked")
    private static String writeValue(Object v) {
        if (v == null) return "null";
        if (v instanceof Number || v instanceof Boolean) return v.toString();
        if (v instanceof Map) {
            StringBuilder sb = new StringBuilder("{");
            boolean first = true;
            for (Map.Entry<String, Object> e : ((Map<String, Object>) v).entrySet()) {
                if (!first) sb.append(',');
                first = false;
                sb.append('"').append(escape(e.getKey())).append("\":").append(writeValue(e.getValue()));
            }
            sb.append('}');
            return sb.toString();
        }
        if (v instanceof java.util.List) {
            StringBuilder sb = new StringBuilder("[");
            boolean first = true;
            for (Object item : (java.util.List<?>) v) {
                if (!first) sb.append(',');
                first = false;
                sb.append(writeValue(item));
            }
            sb.append(']');
            return sb.toString();
        }
        return "\"" + escape(String.valueOf(v)) + "\"";
    }

    private static String escape(String s) {
        if (s == null) return "";
        return s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n").replace("\r", "\\r");
    }
}