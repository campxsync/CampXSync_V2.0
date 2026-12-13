package com.campx.hrm.exit.controller;

import com.campx.hrm.exit.persistence.Hrm07Database;
import com.campx.hrm.exit.security.Hrm07SecurityContext;
import com.campx.hrm.exit.security.Hrm07SecurityMasker;
import com.campx.hrm.exit.service.Hrm07DomainService;
import com.campx.hrm.exit.util.JsonUtil;
import com.campx.hrm.exit.util.ProblemJson;
import com.campx.logger.CampXLogger;
import com.campx.logger.CampXLoggerFactory;
import com.sun.net.httpserver.HttpExchange;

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
 * Plain JDK HttpServer REST controller for HRM-07 Exit Management Service (:8121, /api/v1/hrm/07/*).
 */
public class Hrm07Controller {

    private static final CampXLogger logger = CampXLoggerFactory.getLogger(Hrm07Controller.class);
    private static final String PREFIX = "/api/v1/hrm/07";

    private final Hrm07DomainService service;
    private final Hrm07Database db;

    public Hrm07Controller(Hrm07DomainService service, Hrm07Database db) {
        this.service = service;
        this.db = db;
    }

    public void handleHealth(HttpExchange exchange) throws IOException {
        Map<String, Object> body = new LinkedHashMap<String, Object>();
        body.put("service", "hrm-07-exit-management-service");
        body.put("status", "UP");
        body.put("port", Integer.valueOf(8121));
        sendJson(exchange, 200, JsonUtil.toJson(body), "application/json; charset=utf-8");
    }

    public void handleReady(HttpExchange exchange) throws IOException {
        boolean healthy = db != null && db.isHealthy();
        Map<String, Object> body = new LinkedHashMap<String, Object>();
        body.put("service", "hrm-07-exit-management-service");
        body.put("ready", Boolean.valueOf(healthy));
        sendJson(exchange, healthy ? 200 : 503, JsonUtil.toJson(body), "application/json; charset=utf-8");
    }

    public void handleMetrics(HttpExchange exchange) throws IOException {
        Map<String, Object> body = new LinkedHashMap<String, Object>();
        body.put("service", "hrm-07-exit-management-service");
        body.put("runtime", "jdk-1.8-httpserver");
        sendJson(exchange, 200, JsonUtil.toJson(body), "application/json; charset=utf-8");
    }

    public void handleApi(HttpExchange exchange) throws IOException {
        String method = exchange.getRequestMethod();
        String fullPath = exchange.getRequestURI().getPath();
        String corrId = exchange.getRequestHeaders().getFirst("X-Correlation-Id");
        if (corrId == null || corrId.trim().isEmpty()) corrId = UUID.randomUUID().toString();

        try {
            byte[] bodyBytes = readBody(exchange.getRequestBody());
            Hrm07SecurityContext ctx = Hrm07SecurityContext.authenticate(exchange, bodyBytes);
            corrId = ctx.getCorrelationId();

            String rel = fullPath.startsWith(PREFIX) ? fullPath.substring(PREFIX.length()) : fullPath;
            if (rel.endsWith("/") && rel.length() > 1) rel = rel.substring(0, rel.length() - 1);

            Map<String, String> query = parseQuery(exchange.getRequestURI().getRawQuery());
            Map<String, Object> jsonBody = bodyBytes.length > 0
                    ? JsonUtil.parseObject(new String(bodyBytes, StandardCharsets.UTF_8))
                    : new LinkedHashMap<String, Object>();
            String idempotencyKey = exchange.getRequestHeaders().getFirst("Idempotency-Key");

            // Sole unauthenticated public endpoint (US-029)
            if ("GET".equalsIgnoreCase(method) && "/public/verify-letter".equals(rel)) {
                Map<String, Object> res = service.verifyLetterPublic(query.get("code"));
                sendJson(exchange, 200, JsonUtil.toJson(res), "application/json; charset=utf-8");
                return;
            }
            if (ctx.isPublicVerifyLetter()) {
                throw new ProblemJson.ApiException(401, "HRM07_UNAUTHORIZED", "Unauthorized", "Authentication required.");
            }

            // US-007: Exit Policies
            if ("/policies".equals(rel)) {
                if ("GET".equalsIgnoreCase(method)) {
                    sendJson(exchange, 200, JsonUtil.toJson(service.getActivePolicy(ctx)), "application/json; charset=utf-8");
                    return;
                }
                if ("POST".equalsIgnoreCase(method) || "PUT".equalsIgnoreCase(method)) {
                    sendJson(exchange, 200, JsonUtil.toJson(service.upsertPolicy(ctx, jsonBody)), "application/json; charset=utf-8");
                    return;
                }
            }

            // US-008: Clearance Units & Templates
            if ("/clearance-units".equals(rel)) {
                if ("GET".equalsIgnoreCase(method)) {
                    sendJson(exchange, 200, JsonUtil.toJson(service.listClearanceUnits(ctx)), "application/json; charset=utf-8");
                    return;
                }
                if ("POST".equalsIgnoreCase(method) || "PUT".equalsIgnoreCase(method)) {
                    sendJson(exchange, 200, JsonUtil.toJson(service.upsertClearanceUnit(ctx, jsonBody)), "application/json; charset=utf-8");
                    return;
                }
            }
            if ("/templates".equals(rel)) {
                if ("GET".equalsIgnoreCase(method)) {
                    sendJson(exchange, 200, JsonUtil.toJson(service.listTemplates(ctx)), "application/json; charset=utf-8");
                    return;
                }
                if ("POST".equalsIgnoreCase(method) || "PUT".equalsIgnoreCase(method)) {
                    sendJson(exchange, 200, JsonUtil.toJson(service.upsertTemplate(ctx, jsonBody)), "application/json; charset=utf-8");
                    return;
                }
            }

            // US-012: IST Notice Preview
            if ("POST".equalsIgnoreCase(method) && "/notice/preview".equals(rel)) {
                sendJson(exchange, 200, JsonUtil.toJson(service.previewNotice(ctx, jsonBody)), "application/json; charset=utf-8");
                return;
            }

            // US-010: Self-Service Resignation & Email OTP
            if ("GET".equalsIgnoreCase(method) && "/my/exit".equals(rel)) {
                sendJson(exchange, 200, JsonUtil.toJson(service.getMyExitCases(ctx)), "application/json; charset=utf-8");
                return;
            }
            if ("POST".equalsIgnoreCase(method) && "/my/resignation".equals(rel)) {
                sendJson(exchange, 201, JsonUtil.toJson(service.submitSelfResignation(ctx, jsonBody, idempotencyKey)), "application/json; charset=utf-8");
                return;
            }
            if ("POST".equalsIgnoreCase(method) && rel.startsWith("/my/resignation/") && rel.endsWith("/verify-email-otp")) {
                UUID caseId = parsePathUuid(rel.substring("/my/resignation/".length(), rel.length() - "/verify-email-otp".length()));
                sendJson(exchange, 200, JsonUtil.toJson(service.verifyPersonalEmailOtp(ctx, caseId, jsonBody)), "application/json; charset=utf-8");
                return;
            }
            if ("POST".equalsIgnoreCase(method) && rel.startsWith("/my/resignation/") && rel.endsWith("/cancel")) {
                UUID caseId = parsePathUuid(rel.substring("/my/resignation/".length(), rel.length() - "/cancel".length()));
                sendJson(exchange, 200, JsonUtil.toJson(service.cancelPreApprovalCase(ctx, caseId, jsonBody)), "application/json; charset=utf-8");
                return;
            }

            // US-011 / US-013: Separation Cases
            if ("/cases".equals(rel)) {
                if ("GET".equalsIgnoreCase(method)) {
                    sendJson(exchange, 200, JsonUtil.toJson(service.listCases(ctx)), "application/json; charset=utf-8");
                    return;
                }
                if ("POST".equalsIgnoreCase(method)) {
                    sendJson(exchange, 201, JsonUtil.toJson(service.createHrSeparationCase(ctx, jsonBody, idempotencyKey)), "application/json; charset=utf-8");
                    return;
                }
            }
            if (rel.startsWith("/cases/")) {
                String tail = rel.substring("/cases/".length());
                if (!tail.contains("/") && "GET".equalsIgnoreCase(method)) {
                    sendJson(exchange, 200, JsonUtil.toJson(service.getCase(ctx, parsePathUuid(tail))), "application/json; charset=utf-8");
                    return;
                }
                if (tail.endsWith("/submit") && "POST".equalsIgnoreCase(method)) {
                    UUID caseId = parsePathUuid(tail.substring(0, tail.length() - "/submit".length()));
                    sendJson(exchange, 200, JsonUtil.toJson(service.submitDraftCase(ctx, caseId)), "application/json; charset=utf-8");
                    return;
                }
                if (tail.endsWith("/cancel") && "POST".equalsIgnoreCase(method)) {
                    UUID caseId = parsePathUuid(tail.substring(0, tail.length() - "/cancel".length()));
                    sendJson(exchange, 200, JsonUtil.toJson(service.cancelPreApprovalCase(ctx, caseId, jsonBody)), "application/json; charset=utf-8");
                    return;
                }
                if (tail.endsWith("/history") && "GET".equalsIgnoreCase(method)) {
                    UUID caseId = parsePathUuid(tail.substring(0, tail.length() - "/history".length()));
                    sendJson(exchange, 200, JsonUtil.toJson(service.getCaseHistory(ctx, caseId)), "application/json; charset=utf-8");
                    return;
                }
            }

            throw new ProblemJson.ApiException(404, "HRM07_ROUTE_NOT_FOUND", "Not Found",
                    "No HRM-07 endpoint matches " + method + " " + rel);
        } catch (ProblemJson.ApiException ex) {
            String payload = ProblemJson.build(ex.getStatus(), ex.getCode(), ex.getTitle(), ex.getMessage(), fullPath, corrId);
            sendJson(exchange, ex.getStatus(), payload, "application/problem+json; charset=utf-8");
        } catch (IllegalArgumentException ex) {
            String payload = ProblemJson.build(400, "HRM07_BAD_REQUEST", "Bad Request", ex.getMessage(), fullPath, corrId);
            sendJson(exchange, 400, payload, "application/problem+json; charset=utf-8");
        } catch (Exception ex) {
            logger.error("HRM-07 unhandled error [corrId={}]: {}", corrId, Hrm07SecurityMasker.maskSensitive(ex.getMessage()));
            String payload = ProblemJson.build(500, "HRM07_INTERNAL_ERROR", "Internal Server Error",
                    "An unexpected error occurred.", fullPath, corrId);
            sendJson(exchange, 500, payload, "application/problem+json; charset=utf-8");
        }
    }

    private static UUID parsePathUuid(String raw) {
        try { return UUID.fromString(raw.trim()); }
        catch (IllegalArgumentException ex) {
            throw new ProblemJson.ApiException(400, "HRM07_INVALID_ID", "Bad Request", "Invalid UUID path parameter.");
        }
    }

    private static byte[] readBody(InputStream in) throws IOException {
        if (in == null) return new byte[0];
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        int n;
        while ((n = in.read(buf)) != -1) {
            out.write(buf, 0, n);
        }
        return out.toByteArray();
    }

    private static Map<String, String> parseQuery(String raw) {
        Map<String, String> map = new LinkedHashMap<String, String>();
        if (raw == null || raw.isEmpty()) return map;
        String[] parts = raw.split("&");
        for (String p : parts) {
            int eq = p.indexOf('=');
            try {
                if (eq > 0) {
                    map.put(URLDecoder.decode(p.substring(0, eq), "UTF-8"),
                            URLDecoder.decode(p.substring(eq + 1), "UTF-8"));
                } else if (!p.isEmpty()) {
                    map.put(URLDecoder.decode(p, "UTF-8"), "");
                }
            } catch (Exception ignored) {}
        }
        return map;
    }

    private static void sendJson(HttpExchange exchange, int status, String json, String contentType) throws IOException {
        byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", contentType);
        exchange.getResponseHeaders().set("X-Content-Type-Options", "nosniff");
        exchange.sendResponseHeaders(status, bytes.length);
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(bytes);
        }
    }
}
