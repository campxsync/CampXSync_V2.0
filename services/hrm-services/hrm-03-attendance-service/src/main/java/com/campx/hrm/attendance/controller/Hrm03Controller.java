package com.campx.hrm.attendance.controller;

import com.campx.hrm.attendance.integration.Hrm03OutboxDispatcher;
import com.campx.hrm.attendance.persistence.Hrm03Database;
import com.campx.hrm.attendance.security.Hrm03SecurityContext;
import com.campx.hrm.attendance.service.Hrm03DomainService;
import com.campx.hrm.attendance.util.JsonUtil;
import com.campx.hrm.attendance.util.ProblemJson;
import com.campx.logger.CampXLogger;
import com.campx.logger.CampXLoggerFactory;
import com.sun.net.httpserver.HttpExchange;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * HTTP controller for HRM-03 Attendance Management Service (/api/v1/hrm/03/*).
 */
public class Hrm03Controller {

    private static final CampXLogger logger = CampXLoggerFactory.getLogger(Hrm03Controller.class);
    private static final String BASE = "/api/v1/hrm/03";

    private final Hrm03DomainService service;
    private final Hrm03Database db;
    private final Hrm03OutboxDispatcher outboxDispatcher;

    public Hrm03Controller(Hrm03DomainService service, Hrm03Database db, Hrm03OutboxDispatcher outboxDispatcher) {
        this.service = service;
        this.db = db;
        this.outboxDispatcher = outboxDispatcher;
    }

    public void handleHealth(HttpExchange exchange) throws IOException {
        boolean healthy = db.isHealthy();
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("status", healthy ? "UP" : "DOWN");
        body.put("service", "hrm-03-attendance-service");
        body.put("port", 8117);
        body.put("database", healthy ? "UP" : "DOWN");
        sendJson(exchange, healthy ? 200 : 503, JsonUtil.toJson(body), "application/json");
    }

    public void handleMetrics(HttpExchange exchange) throws IOException {
        Map<String, Object> m = service.getMetricsSnapshot();
        if (outboxDispatcher != null) {
            m.put("outboxDispatchedTotal", outboxDispatcher.getDispatchedCount());
            m.put("outboxRetryTotal", outboxDispatcher.getRetryCount());
            m.put("outboxDeadLetterTotal", outboxDispatcher.getDeadLetterCount());
        }
        sendJson(exchange, 200, JsonUtil.toJson(m), "application/json");
    }

    public void handleApi(HttpExchange exchange) throws IOException {
        String method = exchange.getRequestMethod();
        String fullPath = exchange.getRequestURI().getPath();
        String subPath = fullPath.startsWith(BASE) ? fullPath.substring(BASE.length()) : fullPath;
        String query = exchange.getRequestURI().getRawQuery();
        Map<String, String> qp = parseQuery(query);
        byte[] bodyBytes = readBytes(exchange.getRequestBody());
        String corrId = exchange.getRequestHeaders().getFirst("X-Correlation-Id");

        try {
            Hrm03SecurityContext ctx = Hrm03SecurityContext.authenticate(exchange, bodyBytes);
            corrId = ctx.getCorrelationId();
            String idemKey = exchange.getRequestHeaders().getFirst("Idempotency-Key");
            Map<String, Object> body = bodyBytes.length > 0 ? JsonUtil.parseObject(new String(bodyBytes, StandardCharsets.UTF_8)) : new LinkedHashMap<>();

            // Schedules
            if ("/schedules".equals(subPath) && "GET".equals(method)) {
                sendJson(exchange, 200, JsonUtil.toJson(service.listSchedules(ctx)), "application/json");
                return;
            }
            if ("/schedules".equals(subPath) && "POST".equals(method)) {
                sendJson(exchange, 201, JsonUtil.toJson(service.createSchedule(ctx, body)), "application/json");
                return;
            }

            // Shifts & Shift Assignments
            if ("/shifts".equals(subPath) && "GET".equals(method)) {
                sendJson(exchange, 200, JsonUtil.toJson(service.listShifts(ctx)), "application/json");
                return;
            }
            if ("/shifts".equals(subPath) && "POST".equals(method)) {
                sendJson(exchange, 201, JsonUtil.toJson(service.createShift(ctx, body)), "application/json");
                return;
            }
            if ("/shift-assignments".equals(subPath) && "GET".equals(method)) {
                UUID empId = parseOptUuid(qp.get("employeeId"));
                sendJson(exchange, 200, JsonUtil.toJson(service.listShiftAssignments(ctx, empId)), "application/json");
                return;
            }
            if ("/shift-assignments".equals(subPath) && "POST".equals(method)) {
                sendJson(exchange, 201, JsonUtil.toJson(service.createShiftAssignment(ctx, body)), "application/json");
                return;
            }

            // Policies & Policy Versions
            if ("/policies".equals(subPath) && "GET".equals(method)) {
                sendJson(exchange, 200, JsonUtil.toJson(service.listPolicies(ctx)), "application/json");
                return;
            }
            if ("/policies".equals(subPath) && "POST".equals(method)) {
                sendJson(exchange, 201, JsonUtil.toJson(service.createPolicy(ctx, body)), "application/json");
                return;
            }
            if (subPath.startsWith("/policies/") && subPath.endsWith("/versions") && "POST".equals(method)) {
                String idStr = subPath.substring("/policies/".length(), subPath.length() - "/versions".length());
                sendJson(exchange, 201, JsonUtil.toJson(service.publishPolicyVersion(ctx, UUID.fromString(idStr), body)), "application/json");
                return;
            }

            // Daily Record Generator, Check-in, Check-out, Records, Punches
            if ("/daily-records/generate".equals(subPath) && "POST".equals(method)) {
                sendJson(exchange, 200, JsonUtil.toJson(service.generateDailyRecords(ctx, body)), "application/json");
                return;
            }
            if ("/punches/check-in".equals(subPath) && "POST".equals(method)) {
                sendJson(exchange, 201, JsonUtil.toJson(service.recordPunch(ctx, "IN", body, idemKey)), "application/json");
                return;
            }
            if ("/punches/check-out".equals(subPath) && "POST".equals(method)) {
                sendJson(exchange, 201, JsonUtil.toJson(service.recordPunch(ctx, "OUT", body, idemKey)), "application/json");
                return;
            }
            if ("/punches".equals(subPath) && "GET".equals(method)) {
                UUID empId = parseOptUuid(qp.get("employeeId"));
                sendJson(exchange, 200, JsonUtil.toJson(service.listPunches(ctx, empId)), "application/json");
                return;
            }
            if ("/records".equals(subPath) && "GET".equals(method)) {
                LocalDate from = qp.containsKey("fromDate") ? LocalDate.parse(qp.get("fromDate")) : null;
                LocalDate to = qp.containsKey("toDate") ? LocalDate.parse(qp.get("toDate")) : null;
                UUID empId = parseOptUuid(qp.get("employeeId"));
                sendJson(exchange, 200, JsonUtil.toJson(service.listAttendanceRecords(ctx, from, to, empId)), "application/json");
                return;
            }

            // Regularizations & Approvals
            if ("/regularizations".equals(subPath) && "GET".equals(method)) {
                sendJson(exchange, 200, JsonUtil.toJson(service.listRegularizations(ctx, qp.get("status"))), "application/json");
                return;
            }
            if ("/regularizations".equals(subPath) && "POST".equals(method)) {
                sendJson(exchange, 201, JsonUtil.toJson(service.createRegularization(ctx, body)), "application/json");
                return;
            }
            if (subPath.startsWith("/regularizations/") && "POST".equals(method)) {
                String rest = subPath.substring("/regularizations/".length());
                String[] parts = rest.split("/");
                if (parts.length == 2) {
                    UUID regId = UUID.fromString(parts[0]);
                    String action = parts[1];
                    if ("submit".equals(action)) {
                        sendJson(exchange, 200, JsonUtil.toJson(service.submitRegularization(ctx, regId, idemKey)), "application/json");
                        return;
                    }
                    sendJson(exchange, 200, JsonUtil.toJson(service.decideRegularization(ctx, regId, action, body, idemKey)), "application/json");
                    return;
                }
            }

            // Adjustments, Delegations, Finalization, Reconciliation, Summaries
            if ("/adjustments".equals(subPath) && "POST".equals(method)) {
                sendJson(exchange, 200, JsonUtil.toJson(service.adminAdjustAttendance(ctx, body, idemKey)), "application/json");
                return;
            }
            if ("/delegations".equals(subPath) && "POST".equals(method)) {
                sendJson(exchange, 201, JsonUtil.toJson(service.createDelegation(ctx, body)), "application/json");
                return;
            }
            if ("/finalization/lock".equals(subPath) && "POST".equals(method)) {
                sendJson(exchange, 200, JsonUtil.toJson(service.finalizePeriod(ctx, body)), "application/json");
                return;
            }
            if ("/reconciliation/run".equals(subPath) && "POST".equals(method)) {
                sendJson(exchange, 200, JsonUtil.toJson(service.runAbsenceReconciliation(ctx, body)), "application/json");
                return;
            }
            if ("/summaries/rebuild".equals(subPath) && "POST".equals(method)) {
                int year = qp.containsKey("year") ? Integer.parseInt(qp.get("year")) : LocalDate.now().getYear();
                int month = qp.containsKey("month") ? Integer.parseInt(qp.get("month")) : LocalDate.now().getMonthValue();
                sendJson(exchange, 200, JsonUtil.toJson(service.rebuildSummaries(ctx, year, month)), "application/json");
                return;
            }
            if ("/summaries/monthly".equals(subPath) && "GET".equals(method)) {
                int year = qp.containsKey("year") ? Integer.parseInt(qp.get("year")) : LocalDate.now().getYear();
                int month = qp.containsKey("month") ? Integer.parseInt(qp.get("month")) : LocalDate.now().getMonthValue();
                UUID empId = parseOptUuid(qp.get("employeeId"));
                sendJson(exchange, 200, JsonUtil.toJson(service.getMonthlySummaries(ctx, year, month, empId)), "application/json");
                return;
            }

            // Cross-service integrations
            if ("/integrations/leave/presence".equals(subPath) && "GET".equals(method)) {
                UUID empId = UUID.fromString(qp.get("employeeId"));
                LocalDate from = LocalDate.parse(qp.get("fromDate"));
                LocalDate to = LocalDate.parse(qp.get("toDate"));
                sendJson(exchange, 200, JsonUtil.toJson(service.getLeavePresenceLookup(ctx, empId, from, to)), "application/json");
                return;
            }
            if ("/integrations/payroll/facts".equals(subPath) && "GET".equals(method)) {
                LocalDate from = LocalDate.parse(qp.get("fromDate"));
                LocalDate to = LocalDate.parse(qp.get("toDate"));
                sendJson(exchange, 200, JsonUtil.toJson(service.getPayrollFacts(ctx, from, to)), "application/json");
                return;
            }
            if ("/integrations/payroll/acknowledge".equals(subPath) && "POST".equals(method)) {
                sendJson(exchange, 200, JsonUtil.toJson(service.acknowledgePayroll(ctx, body)), "application/json");
                return;
            }
            if ("/integrations/analytics/projections".equals(subPath) && "GET".equals(method)) {
                LocalDate from = LocalDate.parse(qp.get("fromDate"));
                LocalDate to = LocalDate.parse(qp.get("toDate"));
                sendJson(exchange, 200, JsonUtil.toJson(service.getAnalyticsProjections(ctx, from, to)), "application/json");
                return;
            }
            if ("/integrations/hrm01/events".equals(subPath) && "POST".equals(method)) {
                sendJson(exchange, 200, JsonUtil.toJson(service.handleHrm01Event(ctx, body)), "application/json");
                return;
            }
            if ("/integrations/hrm02/events".equals(subPath) && "POST".equals(method)) {
                sendJson(exchange, 200, JsonUtil.toJson(service.handleHrm02Event(ctx, body)), "application/json");
                return;
            }

            sendProblem(exchange, 404, "HRM03_NOT_FOUND", "Not Found", "Endpoint not found: " + subPath, fullPath, corrId);
        } catch (ProblemJson.ApiException ex) {
            sendProblem(exchange, ex.getStatus(), ex.getCode(), ex.getTitle(), ex.getMessage(), fullPath, corrId);
        } catch (IllegalArgumentException ex) {
            sendProblem(exchange, 400, "HRM03_BAD_REQUEST", "Bad Request", ex.getMessage(), fullPath, corrId);
        } catch (Exception ex) {
            logger.error("HRM-03 internal error [correlationId={}, path={}]: {}", corrId, subPath, ex.getMessage());
            sendProblem(exchange, 500, "HRM03_INTERNAL_ERROR", "Internal Server Error", "Unexpected internal error", fullPath, corrId);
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
