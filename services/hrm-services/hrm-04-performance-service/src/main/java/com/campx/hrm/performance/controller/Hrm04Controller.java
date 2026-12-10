package com.campx.hrm.performance.controller;

import com.campx.hrm.performance.integration.Hrm04OutboxDispatcher;
import com.campx.hrm.performance.persistence.Hrm04Database;
import com.campx.hrm.performance.security.Hrm04SecurityContext;
import com.campx.hrm.performance.service.Hrm04DomainService;
import com.campx.hrm.performance.util.JsonUtil;
import com.campx.hrm.performance.util.ProblemJson;
import com.campx.logger.CampXLogger;
import com.campx.logger.CampXLoggerFactory;
import com.campx.logger.context.SecurityMasker;
import com.sun.net.httpserver.HttpExchange;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * REST Controller for HRM-04 Performance Management Service (:8118).
 */
public class Hrm04Controller {

    private static final CampXLogger logger = CampXLoggerFactory.getLogger(Hrm04Controller.class);
    private static final String PREFIX = "/api/v1/hrm/04";

    private final Hrm04DomainService service;
    private final Hrm04Database db;
    private final Hrm04OutboxDispatcher dispatcher;

    public Hrm04Controller(Hrm04DomainService service, Hrm04Database db, Hrm04OutboxDispatcher dispatcher) {
        this.service = service;
        this.db = db;
        this.dispatcher = dispatcher;
    }

    public void handleHealth(HttpExchange exchange) throws IOException {
        boolean dbOk = db.isHealthy();
        int status = dbOk ? 200 : 503;
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("service", "hrm-04-performance-service");
        body.put("status", dbOk ? "UP" : "DOWN");
        body.put("port", 8118);
        body.put("database", dbOk ? "UP" : "DOWN");
        sendJson(exchange, status, JsonUtil.toJson(body), "application/json");
    }

    public void handleMetrics(HttpExchange exchange) throws IOException {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("service", "hrm-04-performance-service");
        body.put("outboxDispatched", dispatcher != null ? dispatcher.getDispatchedCount() : 0L);
        sendJson(exchange, 200, JsonUtil.toJson(body), "application/json");
    }

    @SuppressWarnings("unchecked")
    public void handleApi(HttpExchange exchange) throws IOException {
        String method = exchange.getRequestMethod();
        String fullPath = exchange.getRequestURI().getPath();
        String subPath = fullPath.startsWith(PREFIX) ? fullPath.substring(PREFIX.length()) : fullPath;
        if (subPath.isEmpty()) subPath = "/";
        Map<String, String> qp = parseQuery(exchange.getRequestURI().getRawQuery());
        String corrId = exchange.getRequestHeaders().getFirst("X-Correlation-Id");
        if (corrId == null || corrId.trim().isEmpty()) corrId = UUID.randomUUID().toString();

        try {
            byte[] rawBody = readBytes(exchange.getRequestBody());
            Hrm04SecurityContext ctx = Hrm04SecurityContext.authenticate(exchange, rawBody);
            corrId = ctx.getCorrelationId();

            Map<String, Object> body = Collections.emptyMap();
            if (rawBody.length > 0) {
                Object parsed = JsonUtil.parse(new String(rawBody, StandardCharsets.UTF_8));
                if (parsed instanceof Map) body = (Map<String, Object>) parsed;
            }
            String idemKey = exchange.getRequestHeaders().getFirst("Idempotency-Key");

            // Cycles
            if ("/cycles".equals(subPath) && "GET".equals(method)) {
                sendJson(exchange, 200, JsonUtil.toJson(service.listCycles(ctx)), "application/json");
                return;
            }
            if ("/cycles".equals(subPath) && "POST".equals(method)) {
                sendJson(exchange, 201, JsonUtil.toJson(service.createCycle(ctx, body)), "application/json");
                return;
            }
            if (subPath.startsWith("/cycles/") && subPath.endsWith("/phase") && "POST".equals(method)) {
                UUID cycleId = UUID.fromString(subPath.substring("/cycles/".length(), subPath.length() - "/phase".length()));
                sendJson(exchange, 200, JsonUtil.toJson(service.transitionCyclePhase(ctx, cycleId, body)), "application/json");
                return;
            }
            if (subPath.startsWith("/cycles/") && subPath.endsWith("/participants") && "POST".equals(method)) {
                UUID cycleId = UUID.fromString(subPath.substring("/cycles/".length(), subPath.length() - "/participants".length()));
                sendJson(exchange, 200, JsonUtil.toJson(service.enrollParticipants(ctx, cycleId, body)), "application/json");
                return;
            }
            if (subPath.startsWith("/cycles/") && subPath.endsWith("/goals") && "POST".equals(method)) {
                UUID cycleId = UUID.fromString(subPath.substring("/cycles/".length(), subPath.length() - "/goals".length()));
                sendJson(exchange, 200, JsonUtil.toJson(service.saveAndSubmitGoals(ctx, cycleId, body)), "application/json");
                return;
            }
            if (subPath.startsWith("/cycles/") && subPath.contains("/goals/") && subPath.endsWith("/decide") && "POST".equals(method)) {
                String rest = subPath.substring("/cycles/".length());
                String[] parts = rest.split("/");
                UUID cycleId = UUID.fromString(parts[0]);
                UUID empId = UUID.fromString(parts[2]);
                sendJson(exchange, 200, JsonUtil.toJson(service.decideGoals(ctx, cycleId, empId, body)), "application/json");
                return;
            }

            // Delegations
            if ("/delegations".equals(subPath) && "POST".equals(method)) {
                sendJson(exchange, 201, JsonUtil.toJson(service.createDelegation(ctx, body)), "application/json");
                return;
            }

            // Appraisals
            if (subPath.startsWith("/appraisals/")) {
                String rest = subPath.substring("/appraisals/".length());
                String[] parts = rest.split("/");
                UUID appraisalId = UUID.fromString(parts[0]);
                if (parts.length == 1 && "GET".equals(method)) {
                    sendJson(exchange, 200, JsonUtil.toJson(service.getAppraisalWorkspace(ctx, appraisalId)), "application/json");
                    return;
                }
                if (parts.length == 2 && "POST".equals(method)) {
                    String action = parts[1];
                    if ("self-review".equals(action)) {
                        sendJson(exchange, 200, JsonUtil.toJson(service.submitSelfAppraisal(ctx, appraisalId, body)), "application/json");
                        return;
                    }
                    if ("review".equals(action)) {
                        sendJson(exchange, 200, JsonUtil.toJson(service.submitManagerOrPeerReview(ctx, appraisalId, body)), "application/json");
                        return;
                    }
                    if ("calibrate".equals(action)) {
                        sendJson(exchange, 200, JsonUtil.toJson(service.calibrateAppraisal(ctx, appraisalId, body)), "application/json");
                        return;
                    }
                    if ("finalize".equals(action)) {
                        sendJson(exchange, 200, JsonUtil.toJson(service.finalizeAppraisal(ctx, appraisalId, idemKey, body)), "application/json");
                        return;
                    }
                    if ("override".equals(action)) {
                        sendJson(exchange, 200, JsonUtil.toJson(service.postLockOverride(ctx, appraisalId, body)), "application/json");
                        return;
                    }
                    if ("acknowledge".equals(action)) {
                        sendJson(exchange, 200, JsonUtil.toJson(service.acknowledgeOrAppeal(ctx, appraisalId, body)), "application/json");
                        return;
                    }
                }
            }

            // PIP
            if ("/pips".equals(subPath) && "POST".equals(method)) {
                sendJson(exchange, 200, JsonUtil.toJson(service.createOrClosePip(ctx, body)), "application/json");
                return;
            }

            // Audit trail (R28)
            if ("/audit".equals(subPath) && "GET".equals(method)) {
                sendJson(exchange, 200, JsonUtil.toJson(service.listAuditTrail(ctx)), "application/json");
                return;
            }

            // Cross-service projections & inbound HRM-01
            if ("/integrations/payroll/ratings".equals(subPath) && "GET".equals(method)) {
                sendJson(exchange, 200, JsonUtil.toJson(service.getPayrollRatingsProjection(ctx, parseOptUuid(qp.get("cycleId")))), "application/json");
                return;
            }
            if ("/integrations/training/skill-gaps".equals(subPath) && "GET".equals(method)) {
                sendJson(exchange, 200, JsonUtil.toJson(service.getTrainingSkillGapsProjection(ctx, parseOptUuid(qp.get("cycleId")))), "application/json");
                return;
            }
            if ("/integrations/analytics/summary".equals(subPath) && "GET".equals(method)) {
                sendJson(exchange, 200, JsonUtil.toJson(service.getAnalyticsSummary(ctx, parseOptUuid(qp.get("cycleId")))), "application/json");
                return;
            }
            if ("/integrations/hrm01/events".equals(subPath) && "POST".equals(method)) {
                sendJson(exchange, 200, JsonUtil.toJson(service.handleHrm01LifecycleEvent(ctx, body)), "application/json");
                return;
            }

            sendProblem(exchange, 404, "HRM04_NOT_FOUND", "Not Found", "Endpoint not found: " + subPath, fullPath, corrId);
        } catch (ProblemJson.ApiException ex) {
            sendProblem(exchange, ex.getStatus(), ex.getCode(), ex.getTitle(), SecurityMasker.mask(ex.getMessage()), fullPath, corrId);
        } catch (IllegalArgumentException ex) {
            sendProblem(exchange, 400, "HRM04_BAD_REQUEST", "Bad Request", SecurityMasker.mask(ex.getMessage()), fullPath, corrId);
        } catch (Exception ex) {
            logger.error("HRM-04 internal error [corr={}, path={}]: {}", corrId, subPath, SecurityMasker.mask(ex.getMessage()));
            sendProblem(exchange, 500, "HRM04_INTERNAL_ERROR", "Internal Server Error", "Unexpected internal error", fullPath, corrId);
        }
    }

    private static void sendProblem(HttpExchange exchange, int status, String code, String title, String detail, String instance, String corrId) throws IOException {
        sendJson(exchange, status, ProblemJson.build(status, code, title, detail, instance, corrId), "application/problem+json");
    }

    private static void sendJson(HttpExchange exchange, int status, String body, String contentType) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", contentType + "; charset=utf-8");
        exchange.sendResponseHeaders(status, bytes.length);
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(bytes);
        }
    }

    private static byte[] readBytes(InputStream is) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        int n;
        while ((n = is.read(buf)) != -1) out.write(buf, 0, n);
        return out.toByteArray();
    }

    private static Map<String, String> parseQuery(String raw) {
        Map<String, String> m = new LinkedHashMap<>();
        if (raw == null || raw.isEmpty()) return m;
        for (String pair : raw.split("&")) {
            int eq = pair.indexOf('=');
            if (eq > 0) m.put(pair.substring(0, eq), pair.substring(eq + 1));
        }
        return m;
    }

    private static UUID parseOptUuid(String s) {
        if (s == null || s.trim().isEmpty()) return null;
        return UUID.fromString(s.trim());
    }
}
