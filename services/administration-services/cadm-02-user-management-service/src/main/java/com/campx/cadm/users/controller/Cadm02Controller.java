package com.campx.cadm.users.controller;

import com.campx.cadm.users.exception.ProfileVersionConflictException;
import com.campx.cadm.users.idempotency.IdempotentOperations;
import com.campx.cadm.users.security.Cadm02AuthorityRevokedException;
import com.campx.cadm.users.security.Cadm02DevFaults;
import com.campx.cadm.users.security.Cadm02PermissionDeniedException;
import com.campx.cadm.users.security.Cadm02PermissionMatrix;
import com.campx.cadm.users.security.Cadm02SafeErrors;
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
        String traceId = header(exchange, "X-Trace-Id");
        if (traceId == null || traceId.trim().isEmpty()) traceId = UUID.randomUUID().toString();
        GatewayHmacVerifier.VerificationResult auth = hmacVerifier.verify(exchange, method, path, bodyBytes);
        if (!auth.isSuccess()) {
            sendSafeError(exchange, auth.getStatus(), auth.getErrorCode(),
                    "You are not authorized for this action.", method, path, "hmac-refused", traceId);
            return;
        }
        LogContext.put(LogContext.KEY_SERVICE, "CADM-02");
        LogContext.put(LogContext.KEY_TRACE_ID, traceId);
        try {
            String clientCollege = queryParam(exchange, "collegeId");
            if (clientCollege == null || clientCollege.trim().isEmpty()) {
                clientCollege = queryParam(exchange, "selectedCollegeId");
            }
            boolean handoverCompleted = service.isHandoverCompleted(auth);
            CollegeScopeGuard.Scope scope = service.requireScope(auth, clientCollege, handoverCompleted);
            boolean overviewGet = "GET".equalsIgnoreCase(method) && path.endsWith("/overview");
            String fault = queryParam(exchange, "fault");
            // US-031 DEV fault switch — hard errors before domain work (no production side effects).
            Cadm02DevFaults.FaultError hard = Cadm02DevFaults.hardError(fault);
            if (hard != null && !Cadm02DevFaults.HANDOVER_ABSENT.equals(Cadm02DevFaults.normalize(fault))) {
                sendSafeError(exchange, hard.status, hard.errorCode, hard.detail, method, path,
                        "dev-fault:" + fault, traceId);
                return;
            }
            // US-015: overview remains readable so S01 can show handover prerequisite; mutations stay gated.
            boolean forceHandoverAbsent = Cadm02DevFaults.HANDOVER_ABSENT.equals(Cadm02DevFaults.normalize(fault));
            if ((!handoverCompleted || forceHandoverAbsent) && !overviewGet) {
                throw new HandoverGate.HandoverException(
                        HandoverGate.ERROR_CODE,
                        Cadm02DevFaults.COPY_HANDOVER);
            }

            if (overviewGet) {
                service.requireDbPermission(scope, Cadm02PermissionMatrix.USERS_VIEW);
                boolean effectiveHandover = handoverCompleted && !forceHandoverAbsent;
                Map<String, Object> overview = service.overview(scope, effectiveHandover);
                if (forceHandoverAbsent) {
                    overview.put("demoFault", Cadm02DevFaults.HANDOVER_ABSENT);
                    overview.put("handoverMessage", Cadm02DevFaults.COPY_HANDOVER);
                }
                sendJson(exchange, 200, toJson(overview));
                return;
            }
            if ("GET".equalsIgnoreCase(method) && path.endsWith("/users")) {
                service.requireDbPermission(scope, Cadm02PermissionMatrix.USERS_VIEW);
                Map<String, Object> list = service.listUsers(scope);
                Map<String, Object> soft = Cadm02DevFaults.softListPayload(fault, list);
                sendJson(exchange, 200, toJson(soft != null ? soft : list));
                return;
            }
            if ("GET".equalsIgnoreCase(method) && pathContainsUserId(path)
                    && !path.endsWith("/deactivate") && !path.endsWith("/reactivate")
                    && !path.endsWith("/action")) {
                service.requireDbPermission(scope, Cadm02PermissionMatrix.USERS_VIEW);
                UUID profileId = extractUserId(path);
                Map<String, Object> detail = service.getUser(scope, profileId);
                if (detail.get("item") == null) {
                    sendSafeError(exchange, 404, "CADM02_NOT_FOUND",
                            "That user account could not be found in this college.",
                            method, path, "profile missing", traceId);
                    return;
                }
                sendJson(exchange, 200, toJson(detail));
                return;
            }
            if ("GET".equalsIgnoreCase(method) && path.endsWith("/history")) {
                service.requireDbPermission(scope, Cadm02PermissionMatrix.HISTORY_VIEW);
                Map<String, Object> hist = service.history(scope);
                Map<String, Object> softHist = Cadm02DevFaults.softHistoryPayload(fault, hist);
                sendJson(exchange, 200, toJson(softHist != null ? softHist : hist));
                return;
            }
            if ("GET".equalsIgnoreCase(method) && path.endsWith("/auth/capabilities")) {
                // Capabilities are not secrets; still require authenticated college actor.
                service.requireDbPermission(scope, Cadm02PermissionMatrix.USERS_VIEW);
                sendJson(exchange, 200, toJson(service.authCapabilities()));
                return;
            }
            if ("POST".equalsIgnoreCase(method) && path.endsWith("/invite/audit-sequence")) {
                String idem = firstNonBlank(queryParam(exchange, "idempotencyRef"), jsonField(bodyBytes, "idempotencyRef"));
                String email = firstNonBlank(queryParam(exchange, "email"), jsonField(bodyBytes, "email"));
                String displayName = firstNonBlank(queryParam(exchange, "fullName"), jsonField(bodyBytes, "fullName"));
                Map<String, Object> seq = service.runInviteAuditSequence(scope, idem, fault, email, displayName);
                sendJson(exchange, inviteStatus(seq), toJson(seq));
                return;
            }
            if ("POST".equalsIgnoreCase(method) && (path.endsWith("/invite") || path.endsWith("/users/invite"))) {
                String idem = firstNonBlank(queryParam(exchange, "idempotencyRef"), jsonField(bodyBytes, "idempotencyRef"));
                String email = firstNonBlank(queryParam(exchange, "email"), jsonField(bodyBytes, "email"));
                String fullName = firstNonBlank(queryParam(exchange, "fullName"), jsonField(bodyBytes, "fullName"));
                String category = firstNonBlank(queryParam(exchange, "accountCategory"), jsonField(bodyBytes, "accountCategory"));
                if (category == null) {
                    category = firstNonBlank(queryParam(exchange, "category"), jsonField(bodyBytes, "category"));
                }
                Map<String, Object> invited = service.inviteUser(scope, fullName, email, category, idem);
                sendJson(exchange, inviteStatus(invited), toJson(invited));
                return;
            }
            if ("PATCH".equalsIgnoreCase(method) && pathContainsUserId(path)) {
                UUID profileId = extractUserId(path);
                String idem = firstNonBlank(queryParam(exchange, "idempotencyRef"), jsonField(bodyBytes, "idempotencyRef"));
                String fullName = jsonField(bodyBytes, "fullName");
                String username = jsonField(bodyBytes, "username");
                String versionRaw = firstNonBlank(queryParam(exchange, "expectedVersion"), jsonField(bodyBytes, "expectedVersion"));
                int expectedVersion = Integer.parseInt(versionRaw);
                Map<String, Object> updated = service.updateDisplayFields(
                        scope, profileId, fullName, username, expectedVersion, idem);
                sendJson(exchange, inviteStatus(updated), toJson(updated));
                return;
            }
            if ("POST".equalsIgnoreCase(method) && path.endsWith("/deactivate")) {
                String idem = firstNonBlank(queryParam(exchange, "idempotencyRef"), jsonField(bodyBytes, "idempotencyRef"));
                String targetRaw = firstNonBlank(queryParam(exchange, "userId"), jsonField(bodyBytes, "userId"));
                if (targetRaw == null && pathContainsUserId(path)) {
                    targetRaw = extractUserId(path).toString();
                }
                UUID targetId = UUID.fromString(targetRaw);
                Map<String, Object> out = service.lifecycleMutation(
                        scope, targetId, IdempotentOperations.DEACTIVATE, idem, fault);
                int status = Boolean.TRUE.equals(out.get("blocked")) ? 403
                        : Boolean.TRUE.equals(out.get("unsupported")) ? 501 : inviteStatus(out);
                sendJson(exchange, status, toJson(out));
                return;
            }
            if ("POST".equalsIgnoreCase(method) && path.endsWith("/reactivate")) {
                String idem = firstNonBlank(queryParam(exchange, "idempotencyRef"), jsonField(bodyBytes, "idempotencyRef"));
                String targetRaw = firstNonBlank(queryParam(exchange, "userId"), jsonField(bodyBytes, "userId"));
                if (targetRaw == null && pathContainsUserId(path)) {
                    targetRaw = extractUserId(path).toString();
                }
                UUID targetId = UUID.fromString(targetRaw);
                Map<String, Object> out = service.lifecycleMutation(
                        scope, targetId, IdempotentOperations.REACTIVATE, idem, fault);
                int status = Boolean.TRUE.equals(out.get("blocked")) ? 403
                        : Boolean.TRUE.equals(out.get("unsupported")) ? 501 : inviteStatus(out);
                sendJson(exchange, status, toJson(out));
                return;
            }
            sendSafeError(exchange, 404, "CADM02_NOT_FOUND",
                    "That page or action could not be found.", method, path, "route not found", traceId);
        } catch (CollegeScopeGuard.ScopeException scopeEx) {
            logger.warn("CADM-02 scope refused path={} code={} requestRef={}", path, scopeEx.getCode(), traceId);
            sendSafeError(exchange, 403, scopeEx.getCode(), scopeEx.getMessage(),
                    method, path, scopeEx.getCode(), traceId);
        } catch (HandoverGate.HandoverException handEx) {
            logger.warn("CADM-02 handover gate path={} code={} requestRef={}", path, handEx.getCode(), traceId);
            sendSafeError(exchange, 403, handEx.getCode(), handEx.getMessage(),
                    method, path, handEx.getCode(), traceId);
        } catch (Cadm02AuthorityRevokedException revokedEx) {
            // US-032 — authority withdrawn after screen load; Panel 8 copy, no internals.
            logger.warn("CADM-02 authority revoked path={} key={} requestRef={}",
                    path, revokedEx.getPermissionCode(), traceId);
            sendSafeError(exchange, 403, revokedEx.getErrorCode(),
                    revokedEx.getSafeDetail(), method, path,
                    "authority-revoked " + revokedEx.getPermissionCode(), traceId);
        } catch (Cadm02PermissionDeniedException permEx) {
            logger.warn("CADM-02 permission denied path={} key={} requestRef={}",
                    path, permEx.getPermissionCode(), traceId);
            sendSafeError(exchange, 403, permEx.getErrorCode(),
                    "You do not have permission for this action.", method, path,
                    "missing " + permEx.getPermissionCode(), traceId);
        } catch (ProfileVersionConflictException conflict) {
            logger.warn("CADM-02 version conflict path={} expected={} current={} requestRef={}",
                    path, Integer.valueOf(conflict.getExpectedVersion()), conflict.getCurrentVersion(), traceId);
            Map<String, Object> body = Cadm02SafeErrors.envelope(
                    conflict.getErrorCode(),
                    "That change conflicts with a newer version.",
                    method,
                    path,
                    traceId);
            body.put("expectedVersion", Integer.valueOf(conflict.getExpectedVersion()));
            body.put("currentVersion", conflict.getCurrentVersion());
            sendJson(exchange, 409, toJson(body));
        } catch (IllegalArgumentException bad) {
            String msg = bad.getMessage() == null ? "" : bad.getMessage();
            String detail = msg.contains("fullName") || msg.contains("email") || msg.contains("accountCategory")
                    || msg.contains("idempotencyRef")
                    ? msg
                    : "A required reference or version was missing.";
            sendSafeError(exchange, 400, "CADM02_BAD_REQUEST", detail, method, path,
                    Cadm02SafeErrors.scrubForLog(msg), traceId);
        } catch (Exception ex) {
            logger.error("CADM-02 unexpected error path={} requestRef={}", path, traceId, ex);
            sendSafeError(exchange, 503, "CADM02_SERVICE_UNAVAILABLE",
                    "User administration is temporarily unavailable. Try again shortly.",
                    method, path, Cadm02SafeErrors.scrubForLog(ex.getMessage()), traceId);
        } finally {
            LogContext.clear();
        }
    }

    private static int inviteStatus(Map<String, Object> seq) {
        if (seq == null) return 503;
        if (Boolean.TRUE.equals(seq.get("success")) || Boolean.TRUE.equals(seq.get("resumed"))) return 200;
        String code = seq.get("errorCode") == null ? "" : String.valueOf(seq.get("errorCode"));
        if ("CADM02_AUDIT_UNAVAILABLE".equals(code) || "CADM02_AUDIT_OUTCOME_UNCONFIRMED".equals(code)) {
            return 503;
        }
        if ("CADM02_EMAIL_EXISTS".equals(code) || "CADM02_PROFILE_WRITE_FAILED".equals(code)
                || "CADM02_AUTH_FAILED".equals(code)) {
            return 409;
        }
        return 409;
    }

    private static boolean pathContainsUserId(String path) {
        // /api/v1/cadm/02/users/{uuid} or .../users/{uuid}/deactivate
        if (path == null) return false;
        String marker = "/users/";
        int idx = path.indexOf(marker);
        if (idx < 0) return false;
        String rest = path.substring(idx + marker.length());
        if (rest.length() < 36) return false;
        String idPart = rest.length() == 36 ? rest : rest.substring(0, 36);
        if (idPart.length() < 36) return false;
        try {
            UUID.fromString(idPart);
            return true;
        } catch (IllegalArgumentException ex) {
            return false;
        }
    }

    private static UUID extractUserId(String path) {
        String marker = "/users/";
        int idx = path.indexOf(marker);
        String rest = path.substring(idx + marker.length());
        String id = rest.length() >= 36 ? rest.substring(0, 36) : rest;
        int slash = id.indexOf('/');
        if (slash >= 0) id = id.substring(0, slash);
        return UUID.fromString(id);
    }

    private static String firstNonBlank(String a, String b) {
        if (a != null && !a.trim().isEmpty()) return a.trim();
        if (b != null && !b.trim().isEmpty()) return b.trim();
        return null;
    }

    private static String jsonField(byte[] body, String field) {
        if (body == null || body.length == 0 || field == null) return null;
        String s = new String(body, StandardCharsets.UTF_8);
        String needle = "\"" + field + "\"";
        int i = s.indexOf(needle);
        if (i < 0) return null;
        int colon = s.indexOf(':', i + needle.length());
        if (colon < 0) return null;
        int start = colon + 1;
        while (start < s.length() && Character.isWhitespace(s.charAt(start))) start++;
        if (start >= s.length()) return null;
        if (s.charAt(start) == '"') {
            int end = s.indexOf('"', start + 1);
            if (end < 0) return null;
            return s.substring(start + 1, end);
        }
        int end = start;
        while (end < s.length()) {
            char c = s.charAt(end);
            if (c == ',' || c == '}' || Character.isWhitespace(c)) break;
            end++;
        }
        return s.substring(start, end);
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
                                      String method, String path, String serverDetail, String requestRef)
            throws IOException {
        String scrubbed = Cadm02SafeErrors.scrubForLog(serverDetail);
        logger.warn("CADM-02 refused path={} code={} requestRef={} detail={}", path, code, requestRef, scrubbed);
        Map<String, Object> body = Cadm02SafeErrors.envelope(code, detail, method, path, requestRef);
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
