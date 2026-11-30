package com.campx.cadm.profile.controller;

import com.campx.cadm.profile.security.GatewayHmacVerifier;
import com.campx.cadm.profile.security.UserSecurityContext;
import com.campx.cadm.profile.service.Cadm01DomainService;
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
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * CADM-01 HTTP controller. Safe client messages only; detail stays in server logs.
 */
public class Cadm01Controller implements HttpHandler {
    private static final CampXLogger logger = CampXLoggerFactory.getLogger(Cadm01Controller.class);
    private final Cadm01DomainService service;
    private final GatewayHmacVerifier hmacVerifier = new GatewayHmacVerifier();

    public Cadm01Controller(Cadm01DomainService service) {
        this.service = service == null ? new Cadm01DomainService() : service;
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
        LogContext.put(LogContext.KEY_SERVICE, "CADM-01");
        LogContext.put(LogContext.KEY_TRACE_ID, traceId);
        try {
            UserSecurityContext ctx = UserSecurityContext.fromPlatformHeaders(
                    auth.getUserId(), auth.getTenantId(), auth.getCollegeId());
            String role = auth.getUserRole() == null ? "COLLEGE_ADMIN" : auth.getUserRole().trim().toUpperCase();
            String selectedCollegeId = queryParam(exchange, "selectedCollegeId");
            String fault = queryParam(exchange, "fault");

            if ("GET".equalsIgnoreCase(method) && path.endsWith("/overview")) {
                sendJson(exchange, 200, toJson(service.overview(ctx, role, selectedCollegeId, fault)));
                return;
            }
            if ("GET".equalsIgnoreCase(method) && path.endsWith("/profile")) {
                sendJson(exchange, 200, toJson(service.profile(ctx, role, selectedCollegeId, fault)));
                return;
            }
            if ("GET".equalsIgnoreCase(method) && path.endsWith("/effective-config")) {
                sendJson(exchange, 200, toJson(service.effectiveConfig(ctx, role, selectedCollegeId, fault)));
                return;
            }
            if ("GET".equalsIgnoreCase(method) && path.endsWith("/colleges")) {
                sendJson(exchange, 200, toJson(service.listColleges(ctx, role, fault)));
                return;
            }
            if ("GET".equalsIgnoreCase(method) && path.endsWith("/history")) {
                boolean reveal = "true".equalsIgnoreCase(queryParam(exchange, "revealValues"));
                sendJson(exchange, 200, toJson(service.history(ctx, role, selectedCollegeId, fault, reveal)));
                return;
            }
            if ("POST".equalsIgnoreCase(method) && path.endsWith("/audit-probe")) {
                String outcome = queryParam(exchange, "outcome");
                sendJson(exchange, 200, toJson(service.auditProbe(ctx, role, outcome)));
                return;
            }
            if ("POST".equalsIgnoreCase(method) && path.endsWith("/version-check")) {
                Map<String, Object> body = parseSimpleJson(new String(bodyBytes, StandardCharsets.UTF_8));
                sendJson(exchange, 200, toJson(service.versionCheck(body)));
                return;
            }
            if (("POST".equalsIgnoreCase(method) || "PUT".equalsIgnoreCase(method))
                    && (path.endsWith("/profile") || path.endsWith("/save"))) {
                Map<String, Object> body = parseSimpleJson(new String(bodyBytes, StandardCharsets.UTF_8));
                if (selectedCollegeId != null && body.get("selectedCollegeId") == null) {
                    body.put("selectedCollegeId", selectedCollegeId);
                }
                if (fault != null && body.get("fault") == null) {
                    // fault stays query-only; body must not invent authority
                }
                Map<String, Object> result = service.saveProfileField(ctx, role, body, fault);
                sendJson(exchange, statusForSave(result), toJson(result));
                return;
            }
            if (("POST".equalsIgnoreCase(method) || "PUT".equalsIgnoreCase(method))
                    && path.endsWith("/settings")) {
                Map<String, Object> refused = service.refuseSave(ctx, role, "setting");
                int status = "CADM01_AUDIT_UNAVAILABLE".equals(String.valueOf(refused.get("code"))) ? 503 : 403;
                sendJson(exchange, status, toJson(refused));
                return;
            }
            sendSafeError(exchange, 404, "CADM01_NOT_FOUND",
                    "That page or action could not be found. Try returning to College Profile.",
                    path, "route not found");
        } catch (IllegalStateException ex) {
            String code = ex.getMessage() == null ? "CADM01_ERROR" : ex.getMessage();
            logger.warn("CADM-01 request failed path={} error={} trace={}", path, code, traceId);
            sendSafeError(exchange, statusFor(code), code, clientMessage(code), path, code);
        } catch (Exception ex) {
            logger.error("CADM-01 unexpected error path={} trace={}", path, traceId, ex);
            sendSafeError(exchange, 503, "CADM01_SERVICE_UNAVAILABLE",
                    "College Profile could not complete this action. Try again shortly. Reference: " + traceId,
                    path, ex.getMessage());
        } finally {
            LogContext.clear();
        }
    }

    private static int statusForSave(Map<String, Object> result) {
        String outcome = result == null ? "" : String.valueOf(result.get("outcome"));
        String code = result == null ? "" : String.valueOf(result.get("code"));
        if ("saved".equals(outcome)) return 200;
        if ("conflict".equals(outcome) || "CADM01_VERSION_CONFLICT".equals(code)) return 409;
        if ("validation".equals(outcome) || "CADM01_VALIDATION".equals(code)) return 400;
        if ("technical".equals(outcome) || "CADM01_AUDIT_UNAVAILABLE".equals(code)
                || "CADM01_SERVICE_UNAVAILABLE".equals(code)) {
            return 503;
        }
        return 403;
    }

    private static int statusFor(String code) {
        if ("CADM01_SCOPE_DENIED".equals(code) || "CADM01_FORBIDDEN".equals(code)
                || "CADM01_HISTORY_FORBIDDEN".equals(code) || "CADM01_SELECTOR_FORBIDDEN".equals(code)
                || "CADM01_CONTRACT_PENDING".equals(code) || "CADM01_NOT_DELEGATED".equals(code)
                || "CADM01_SETTING_WRITE_DEFERRED".equals(code)) {
            return 403;
        }
        if ("CADM01_SERVICE_UNAVAILABLE".equals(code) || "CADM01_AUDIT_UNAVAILABLE".equals(code)) {
            return 503;
        }
        if ("CADM01_VERSION_CONFLICT".equals(code)) {
            return 409;
        }
        if ("CADM01_NOT_FOUND".equals(code)) {
            return 404;
        }
        return 400;
    }

    private static String clientMessage(String code) {
        if ("CADM01_SCOPE_DENIED".equals(code)) {
            return "You cannot open that college. Returning to a college you are allowed to see.";
        }
        if ("CADM01_HISTORY_FORBIDDEN".equals(code) || "CADM01_FORBIDDEN".equals(code)
                || "CADM01_SELECTOR_FORBIDDEN".equals(code)) {
            return "You are not authorized for this action.";
        }
        if ("CADM01_SERVICE_UNAVAILABLE".equals(code)) {
            return "College Profile is temporarily unavailable. Try again shortly.";
        }
        if ("CADM01_AUDIT_UNAVAILABLE".equals(code)) {
            return "The change was not reported as successful because audit recording could not be confirmed.";
        }
        if ("CADM01_NOT_DELEGATED".equals(code)) {
            return "Save blocked — this field is not delegated to your college.";
        }
        if ("CADM01_VERSION_CONFLICT".equals(code)) {
            return "The data changed since you loaded it. Reload and try again.";
        }
        return "This action could not be completed. Try again or contact your institute administrator.";
    }

    private void sendSafeError(HttpExchange exchange, int status, String code, String detail,
                               String path, String serverDetail) throws IOException {
        logger.warn("CADM-01 safe error path={} code={} serverDetail={}", path, code, serverDetail);
        Map<String, Object> body = new LinkedHashMap<String, Object>();
        body.put("errorCode", code);
        body.put("detail", detail);
        body.put("nextStep", "Reload the page or contact your institute administrator if this continues.");
        sendJson(exchange, status, toJson(body));
    }

    private static String header(HttpExchange exchange, String name) {
        return exchange.getRequestHeaders().getFirst(name);
    }

    private static String queryParam(HttpExchange exchange, String key) {
        String q = exchange.getRequestURI().getRawQuery();
        if (q == null || q.isEmpty()) return null;
        for (String part : q.split("&")) {
            int idx = part.indexOf('=');
            if (idx > 0 && key.equals(part.substring(0, idx))) {
                try {
                    return java.net.URLDecoder.decode(part.substring(idx + 1), "UTF-8");
                } catch (java.io.UnsupportedEncodingException e) {
                    return part.substring(idx + 1);
                }
            }
        }
        return null;
    }

    /** Minimal JSON object parser for flat string/number fields used by CADM-01 saves. */
    static Map<String, Object> parseSimpleJson(String raw) {
        Map<String, Object> out = new LinkedHashMap<String, Object>();
        if (raw == null || raw.trim().isEmpty()) return out;
        String s = raw.trim();
        if (s.startsWith("{") && s.endsWith("}")) {
            s = s.substring(1, s.length() - 1);
        }
        int i = 0;
        while (i < s.length()) {
            while (i < s.length() && (Character.isWhitespace(s.charAt(i)) || s.charAt(i) == ',')) i++;
            if (i >= s.length()) break;
            if (s.charAt(i) != '"') break;
            i++;
            StringBuilder key = new StringBuilder();
            while (i < s.length() && s.charAt(i) != '"') {
                if (s.charAt(i) == '\\' && i + 1 < s.length()) {
                    key.append(s.charAt(i + 1));
                    i += 2;
                    continue;
                }
                key.append(s.charAt(i++));
            }
            if (i < s.length() && s.charAt(i) == '"') i++;
            while (i < s.length() && (Character.isWhitespace(s.charAt(i)) || s.charAt(i) == ':')) i++;
            if (i >= s.length()) break;
            String value;
            if (s.charAt(i) == '"') {
                i++;
                StringBuilder vb = new StringBuilder();
                while (i < s.length() && s.charAt(i) != '"') {
                    if (s.charAt(i) == '\\' && i + 1 < s.length()) {
                        vb.append(s.charAt(i + 1));
                        i += 2;
                        continue;
                    }
                    vb.append(s.charAt(i++));
                }
                if (i < s.length() && s.charAt(i) == '"') i++;
                value = vb.toString();
            } else {
                int start = i;
                while (i < s.length() && s.charAt(i) != ',') i++;
                value = s.substring(start, i).trim();
            }
            out.put(key.toString(), value);
        }
        return out;
    }

    private static byte[] readAll(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[2048];
        int n;
        while ((n = in.read(buf)) >= 0) out.write(buf, 0, n);
        return out.toByteArray();
    }

    private static void sendJson(HttpExchange exchange, int status, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
        exchange.sendResponseHeaders(status, bytes.length);
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(bytes);
        }
    }

    private static String toJson(Object value) {
        if (value instanceof Map) {
            StringBuilder sb = new StringBuilder("{");
            boolean first = true;
            for (Object eObj : ((Map<?, ?>) value).entrySet()) {
                Map.Entry<?, ?> e = (Map.Entry<?, ?>) eObj;
                if (!first) sb.append(',');
                first = false;
                sb.append('"').append(String.valueOf(e.getKey())).append('"').append(':').append(toJson(e.getValue()));
            }
            return sb.append('}').toString();
        }
        if (value instanceof Iterable) {
            StringBuilder sb = new StringBuilder("[");
            boolean first = true;
            for (Object item : (Iterable<?>) value) {
                if (!first) sb.append(',');
                first = false;
                sb.append(toJson(item));
            }
            return sb.append(']').toString();
        }
        if (value instanceof Object[]) {
            StringBuilder sb = new StringBuilder("[");
            Object[] arr = (Object[]) value;
            for (int i = 0; i < arr.length; i++) {
                if (i > 0) sb.append(',');
                sb.append(toJson(arr[i]));
            }
            return sb.append(']').toString();
        }
        if (value instanceof String) {
            return "\"" + ((String) value).replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
        }
        if (value == null) return "null";
        if (value instanceof Number || value instanceof Boolean) return String.valueOf(value);
        return "\"" + String.valueOf(value).replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
    }
}
