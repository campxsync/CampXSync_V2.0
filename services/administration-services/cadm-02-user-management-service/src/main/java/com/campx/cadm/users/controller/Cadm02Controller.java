package com.campx.cadm.users.controller;

import com.campx.cadm.users.security.Cadm02PermissionDeniedException;
import com.campx.cadm.users.security.Cadm02PermissionMatrix;
import com.campx.cadm.users.security.CollegeScopeGuard;
import com.campx.cadm.users.security.GatewayHmacVerifier;
import com.campx.cadm.users.security.HandoverGate;
import com.campx.cadm.users.service.Cadm02DomainService;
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
 * CADM-02 HTTP controller. Gateway HMAC required when internal auth is enabled.
 */
public class Cadm02Controller implements HttpHandler {
    private static final CampXLogger logger = CampXLoggerFactory.getLogger(Cadm02Controller.class);
    private final Cadm02DomainService service;
    private final GatewayHmacVerifier hmacVerifier = new GatewayHmacVerifier();

    public Cadm02Controller(Cadm02DomainService service) {
        this.service = service == null ? new Cadm02DomainService() : service;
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
        GatewayHmacVerifier.VerificationResult auth = hmacVerifier.verify(exchange, method, path, bodyBytes);
        if (!auth.isSuccess()) {
            sendSafeError(exchange, auth.getStatus(), auth.getErrorCode(),
                    "You are not authorized for this action.", path, auth.getMessage());
            return;
        }
        String traceId = header(exchange, "X-Trace-Id");
        if (traceId == null || traceId.trim().isEmpty()) traceId = UUID.randomUUID().toString();
        LogContext.put(LogContext.KEY_SERVICE, "CADM-02");
        LogContext.put(LogContext.KEY_TRACE_ID, traceId);
        try {
            String clientCollege = queryParam(exchange, "collegeId");
            if (clientCollege == null || clientCollege.trim().isEmpty()) {
                clientCollege = queryParam(exchange, "selectedCollegeId");
            }
            boolean handoverCompleted = service.isHandoverCompleted(auth);
            CollegeScopeGuard.Scope scope = service.requireScope(auth, clientCollege, handoverCompleted);
            if (!handoverCompleted) {
                throw new HandoverGate.HandoverException(
                        HandoverGate.ERROR_CODE,
                        "College user administration is available only after the first College Admin handover is completed.");
            }

            if ("GET".equalsIgnoreCase(method) && path.endsWith("/overview")) {
                service.requireDbPermission(scope, Cadm02PermissionMatrix.USERS_VIEW);
                sendJson(exchange, 200, toJson(service.overview(scope)));
                return;
            }
            if ("GET".equalsIgnoreCase(method) && path.endsWith("/users")) {
                service.requireDbPermission(scope, Cadm02PermissionMatrix.USERS_VIEW);
                sendJson(exchange, 200, toJson(service.listUsers(scope)));
                return;
            }
            if ("GET".equalsIgnoreCase(method) && path.endsWith("/history")) {
                service.requireDbPermission(scope, Cadm02PermissionMatrix.HISTORY_VIEW);
                sendJson(exchange, 200, toJson(service.history(scope)));
                return;
            }
            if ("POST".equalsIgnoreCase(method) && path.endsWith("/invite/audit-sequence")) {
                service.requireDbPermission(scope, Cadm02PermissionMatrix.USERS_MANAGE);
                String idem = queryParam(exchange, "idempotencyRef");
                String fault = queryParam(exchange, "fault");
                Map<String, Object> seq = service.runInviteAuditSequence(scope, idem, fault);
                int status = Boolean.TRUE.equals(seq.get("success")) ? 200 : 409;
                if ("CADM02_AUDIT_UNAVAILABLE".equals(seq.get("errorCode"))
                        || "CADM02_AUDIT_OUTCOME_UNCONFIRMED".equals(seq.get("errorCode"))) {
                    status = 503;
                }
                sendJson(exchange, status, toJson(seq));
                return;
            }
            sendSafeError(exchange, 404, "CADM02_NOT_FOUND",
                    "That page or action could not be found.", path, "route not found");
        } catch (CollegeScopeGuard.ScopeException scopeEx) {
            logger.warn("CADM-02 scope refused path={} code={} trace={}", path, scopeEx.getCode(), traceId);
            sendSafeError(exchange, 403, scopeEx.getCode(), scopeEx.getMessage(), path, scopeEx.getCode());
        } catch (HandoverGate.HandoverException handEx) {
            logger.warn("CADM-02 handover gate path={} code={} trace={}", path, handEx.getCode(), traceId);
            sendSafeError(exchange, 403, handEx.getCode(), handEx.getMessage(), path, handEx.getCode());
        } catch (Cadm02PermissionDeniedException permEx) {
            logger.warn("CADM-02 permission denied path={} key={} trace={}", path, permEx.getPermissionCode(), traceId);
            sendSafeError(exchange, 403, permEx.getErrorCode(),
                    "You do not have permission for this action.", path, "missing " + permEx.getPermissionCode());
        } catch (Exception ex) {
            logger.error("CADM-02 unexpected error path={} trace={}", path, traceId, ex);
            sendSafeError(exchange, 503, "CADM02_SERVICE_UNAVAILABLE",
                    "User administration is temporarily unavailable. Try again shortly.",
                    path, ex.getMessage());
        } finally {
            LogContext.clear();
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

    private static void sendSafeError(HttpExchange exchange, int status, String code, String detail,
                                      String path, String serverDetail) throws IOException {
        logger.warn("CADM-02 refused path={} code={} detail={}", path, code, serverDetail);
        String json = "{\"errorCode\":\"" + escape(code) + "\",\"detail\":\"" + escape(detail) + "\"}";
        sendJson(exchange, status, json);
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
