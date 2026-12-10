package com.campx.hrm.leave.controller;

import com.campx.hrm.leave.persistence.Hrm02Database;
import com.campx.hrm.leave.security.Hrm02SecurityContext;
import com.campx.hrm.leave.service.Hrm02DomainService;
import com.campx.hrm.leave.util.JsonUtil;
import com.campx.hrm.leave.util.ProblemJson;
import com.campx.logger.CampXLogger;
import com.campx.logger.CampXLoggerFactory;
import com.campx.logger.context.SecurityMasker;
import com.sun.net.httpserver.HttpExchange;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * REST/JSON controller for HRM-02 Leave Management Service on JDK HttpServer (:8116).
 */
public class Hrm02Controller {

    private static final CampXLogger logger = CampXLoggerFactory.getLogger(Hrm02Controller.class);
    private static final String BASE = "/api/v1/hrm/02";

    private final Hrm02DomainService service;
    private final Hrm02Database db;

    public Hrm02Controller(Hrm02DomainService service, Hrm02Database db) {
        this.service = service;
        this.db = db;
    }

    public void handleHealth(HttpExchange exchange) throws IOException {
        boolean dbOk = db.isHealthy();
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("service", "hrm-02-leave-management-service");
        body.put("status", dbOk ? "UP" : "DOWN");
        body.put("database", dbOk ? "UP" : "DOWN");
        sendJson(exchange, dbOk ? 200 : 503, JsonUtil.toJson(body), "application/json");
    }

    public void handleMetrics(HttpExchange exchange) throws IOException {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("service", "hrm-02-leave-management-service");
        body.put("port", 8116);
        body.put("status", "UP");
        sendJson(exchange, 200, JsonUtil.toJson(body), "application/json");
    }

    public void handleApi(HttpExchange exchange) throws IOException {
        String method = exchange.getRequestMethod().toUpperCase();
        String fullPath = exchange.getRequestURI().getPath();
        String subPath = fullPath.startsWith(BASE) ? fullPath.substring(BASE.length()) : fullPath;
        if (subPath.isEmpty()) subPath = "/";

        String correlationId = exchange.getRequestHeaders().getFirst("X-Correlation-Id");
        try {
            byte[] bodyBytes = readBody(exchange);
            Hrm02SecurityContext ctx = Hrm02SecurityContext.authenticate(exchange, bodyBytes);
            correlationId = ctx.getCorrelationId();
            Map<String, String> query = parseQuery(exchange.getRequestURI().getRawQuery());
            Map<String, Object> body = bodyBytes.length > 0
                    ? JsonUtil.parseObject(new String(bodyBytes, StandardCharsets.UTF_8))
                    : new LinkedHashMap<String, Object>();
            String idemKey = exchange.getRequestHeaders().getFirst("Idempotency-Key");

            // Leave Types
            if ("/leave-types".equals(subPath) && "GET".equals(method)) {
                sendJson(exchange, 200, JsonUtil.toJson(service.listLeaveTypes(ctx)), "application/json");
                return;
            }
            if ("/leave-types".equals(subPath) && "POST".equals(method)) {
                sendJson(exchange, 201, JsonUtil.toJson(service.createLeaveType(ctx, body)), "application/json");
                return;
            }
            if (subPath.startsWith("/leave-types/") && "PATCH".equals(method)) {
                UUID id = UUID.fromString(subPath.substring("/leave-types/".length()));
                sendJson(exchange, 200, JsonUtil.toJson(service.updateLeaveType(ctx, id, body)), "application/json");
                return;
            }

            // Policies & Versions
            if ("/policies".equals(subPath) && "GET".equals(method)) {
                sendJson(exchange, 200, JsonUtil.toJson(service.listPolicies(ctx)), "application/json");
                return;
            }
            if ("/policies".equals(subPath) && "POST".equals(method)) {
                sendJson(exchange, 201, JsonUtil.toJson(service.createPolicy(ctx, body)), "application/json");
                return;
            }
            if (subPath.startsWith("/policies/") && subPath.endsWith("/versions")) {
                UUID polId = UUID.fromString(subPath.substring("/policies/".length(), subPath.length() - "/versions".length()));
                if ("GET".equals(method)) {
                    sendJson(exchange, 200, JsonUtil.toJson(service.listPolicyVersions(ctx, polId)), "application/json");
                    return;
                }
                if ("POST".equals(method)) {
                    sendJson(exchange, 201, JsonUtil.toJson(service.publishPolicyVersion(ctx, polId, body)), "application/json");
                    return;
                }
            }

            // Holiday Calendars
            if ("/holidays".equals(subPath) && "GET".equals(method)) {
                Integer year = query.containsKey("year") ? Integer.parseInt(query.get("year")) : null;
                sendJson(exchange, 200, JsonUtil.toJson(service.listHolidays(ctx, year)), "application/json");
                return;
            }
            if ("/holidays".equals(subPath) && "POST".equals(method)) {
                sendJson(exchange, 201, JsonUtil.toJson(service.createHoliday(ctx, body)), "application/json");
                return;
            }

            // Entitlements, Balances & Ledger
            if ("/entitlements/allocate".equals(subPath) && "POST".equals(method)) {
                sendJson(exchange, 201, JsonUtil.toJson(service.allocateEntitlement(ctx, body, idemKey, method, fullPath)), "application/json");
                return;
            }
            if ("/entitlements/allocate:bulk".equals(subPath) && "POST".equals(method)) {
                sendJson(exchange, 200, JsonUtil.toJson(service.allocateEntitlementBulk(ctx, body, idemKey, method, fullPath)), "application/json");
                return;
            }
            if ("/balances".equals(subPath) && "GET".equals(method)) {
                UUID empId = optUuid(query.get("employeeId"));
                Integer year = query.containsKey("year") ? Integer.parseInt(query.get("year")) : null;
                sendJson(exchange, 200, JsonUtil.toJson(service.getBalances(ctx, empId, year)), "application/json");
                return;
            }
            if ("/balances/opening-import".equals(subPath) && "POST".equals(method)) {
                sendJson(exchange, 200, JsonUtil.toJson(service.openingBalanceImport(ctx, body, idemKey, method, fullPath)), "application/json");
                return;
            }
            if ("/balances/adjustments".equals(subPath) && "POST".equals(method)) {
                sendJson(exchange, 201, JsonUtil.toJson(service.adjustBalance(ctx, body)), "application/json");
                return;
            }
            if ("/balances/rollover".equals(subPath) && "POST".equals(method)) {
                sendJson(exchange, 200, JsonUtil.toJson(service.rolloverPeriod(ctx, body)), "application/json");
                return;
            }
            if ("/ledger".equals(subPath) && "GET".equals(method)) {
                UUID empId = optUuid(query.get("employeeId"));
                int limit = parseIntOr(query.get("limit"), 50);
                int offset = parseIntOr(query.get("offset"), 0);
                sendJson(exchange, 200, JsonUtil.toJson(service.getLedger(ctx, empId, limit, offset)), "application/json");
                return;
            }

            // Leave Applications & Lifecycle
            if ("/applications/preview".equals(subPath) && "POST".equals(method)) {
                sendJson(exchange, 200, JsonUtil.toJson(service.previewApplication(ctx, body)), "application/json");
                return;
            }
            if ("/applications".equals(subPath) && "GET".equals(method)) {
                sendJson(exchange, 200, JsonUtil.toJson(service.searchApplications(ctx, query.get("status"),
                        parseIntOr(query.get("limit"), 50), parseIntOr(query.get("offset"), 0))), "application/json");
                return;
            }
            if ("/applications".equals(subPath) && "POST".equals(method)) {
                sendJson(exchange, 201, JsonUtil.toJson(service.createDraft(ctx, body)), "application/json");
                return;
            }
            if (subPath.startsWith("/applications/")) {
                String rest = subPath.substring("/applications/".length());
                String[] parts = rest.split("/");
                UUID appId = UUID.fromString(parts[0]);
                if (parts.length == 1 && "GET".equals(method)) {
                    sendJson(exchange, 200, JsonUtil.toJson(service.getApplication(ctx, appId)), "application/json");
                    return;
                }
                if (parts.length == 2 && "POST".equals(method)) {
                    String action = parts[1];
                    if ("submit".equals(action)) {
                        sendJson(exchange, 200, JsonUtil.toJson(service.submitApplication(ctx, appId, idemKey, method, fullPath)), "application/json");
                        return;
                    }
                    if ("approve".equals(action)) {
                        sendJson(exchange, 200, JsonUtil.toJson(service.decideApplication(ctx, appId, "APPROVED", body, idemKey, method, fullPath)), "application/json");
                        return;
                    }
                    if ("reject".equals(action)) {
                        sendJson(exchange, 200, JsonUtil.toJson(service.decideApplication(ctx, appId, "REJECTED", body, idemKey, method, fullPath)), "application/json");
                        return;
                    }
                    if ("return".equals(action)) {
                        sendJson(exchange, 200, JsonUtil.toJson(service.decideApplication(ctx, appId, "RETURNED", body, idemKey, method, fullPath)), "application/json");
                        return;
                    }
                    if ("withdraw".equals(action)) {
                        sendJson(exchange, 200, JsonUtil.toJson(service.withdrawApplication(ctx, appId)), "application/json");
                        return;
                    }
                    if ("modify".equals(action)) {
                        sendJson(exchange, 200, JsonUtil.toJson(service.modifyApplication(ctx, appId, body, idemKey, method, fullPath)), "application/json");
                        return;
                    }
                    if ("record-external-approval".equals(action)) {
                        sendJson(exchange, 200, JsonUtil.toJson(service.recordPrincipalExternalApproval(ctx, appId, body)), "application/json");
                        return;
                    }
                }
            }

            // Delegations
            if ("/delegations".equals(subPath) && "GET".equals(method)) {
                sendJson(exchange, 200, JsonUtil.toJson(service.listDelegations(ctx)), "application/json");
                return;
            }
            if ("/delegations".equals(subPath) && "POST".equals(method)) {
                sendJson(exchange, 201, JsonUtil.toJson(service.createDelegation(ctx, body)), "application/json");
                return;
            }
            if (subPath.startsWith("/delegations/") && subPath.endsWith("/revoke") && "POST".equals(method)) {
                UUID delId = UUID.fromString(subPath.substring("/delegations/".length(), subPath.length() - "/revoke".length()));
                sendJson(exchange, 200, JsonUtil.toJson(service.revokeDelegation(ctx, delId)), "application/json");
                return;
            }

            // Scheduler, Views & Downstream / Inbound Contracts
            if ("/scheduler/progress-lifecycle".equals(subPath) && "POST".equals(method)) {
                LocalDate asOf = query.containsKey("asOfDate") ? LocalDate.parse(query.get("asOfDate")) : LocalDate.now();
                sendJson(exchange, 200, JsonUtil.toJson(service.progressLifecycleTail(ctx, asOf)), "application/json");
                return;
            }
            if (("/views/away-calendar".equals(subPath) || "/views/register".equals(subPath)) && "GET".equals(method)) {
                LocalDate from = query.containsKey("fromDate") ? LocalDate.parse(query.get("fromDate")) : null;
                LocalDate to = query.containsKey("toDate") ? LocalDate.parse(query.get("toDate")) : null;
                sendJson(exchange, 200, JsonUtil.toJson(service.getAwayCalendar(ctx, from, to)), "application/json");
                return;
            }
            if ("/integrations/attendance/leave-outcomes".equals(subPath) && "GET".equals(method)) {
                LocalDate from = query.containsKey("fromDate") ? LocalDate.parse(query.get("fromDate")) : null;
                LocalDate to = query.containsKey("toDate") ? LocalDate.parse(query.get("toDate")) : null;
                sendJson(exchange, 200, JsonUtil.toJson(service.getAttendanceLeaveOutcomes(ctx, from, to)), "application/json");
                return;
            }
            if ("/integrations/payroll/lwp-impact".equals(subPath) && "GET".equals(method)) {
                int year = parseIntOr(query.get("year"), LocalDate.now().getYear());
                sendJson(exchange, 200, JsonUtil.toJson(service.getPayrollLwpImpact(ctx, year)), "application/json");
                return;
            }
            if ("/integrations/exit/leave-summary".equals(subPath) && "GET".equals(method)) {
                UUID empId = UUID.fromString(query.get("employeeId"));
                sendJson(exchange, 200, JsonUtil.toJson(service.getExitLeaveSummary(ctx, empId)), "application/json");
                return;
            }
            if ("/integrations/hrm01/events".equals(subPath) && "POST".equals(method)) {
                sendJson(exchange, 200, JsonUtil.toJson(service.processHrm01Event(ctx, body)), "application/json");
                return;
            }
            if ("/integrations/employees/summary:batch".equals(subPath) && "POST".equals(method)) {
                List<String> ids = JsonUtil.stringList(body, "employeeIds");
                sendJson(exchange, 200, JsonUtil.toJson(service.getEmployeeSummaryBatch(ctx, ids)), "application/json");
                return;
            }

            sendJson(exchange, 404, ProblemJson.build(404, "HRM02_ENDPOINT_NOT_FOUND", "Not Found",
                    "Unknown endpoint: " + method + " " + fullPath, fullPath, correlationId), "application/problem+json");
        } catch (ProblemJson.ApiException ex) {
            logger.warn("HRM-02 rejected {} {} status={} code={} corr={}", method, fullPath, ex.getStatus(), ex.getCode(), correlationId);
            sendJson(exchange, ex.getStatus(), ProblemJson.build(ex.getStatus(), ex.getCode(), ex.getTitle(),
                    SecurityMasker.mask(ex.getMessage()), fullPath, correlationId), "application/problem+json");
        } catch (IllegalArgumentException ex) {
            logger.warn("HRM-02 bad request {} {} corr={}", method, fullPath, correlationId);
            sendJson(exchange, 400, ProblemJson.build(400, "HRM02_BAD_REQUEST", "Bad Request",
                    SecurityMasker.mask(ex.getMessage()), fullPath, correlationId), "application/problem+json");
        } catch (Exception ex) {
            logger.error("HRM-02 internal error {} {} corr={}: {}", method, fullPath, correlationId, SecurityMasker.mask(ex.getMessage()));
            sendJson(exchange, 500, ProblemJson.build(500, "HRM02_INTERNAL_ERROR", "Internal Server Error",
                    "An unexpected error occurred.", fullPath, correlationId), "application/problem+json");
        }
    }

    private static void sendJson(HttpExchange exchange, int status, String json, String contentType) throws IOException {
        byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", contentType + "; charset=UTF-8");
        exchange.sendResponseHeaders(status, bytes.length);
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(bytes);
        }
    }

    private static byte[] readBody(HttpExchange exchange) throws IOException {
        InputStream is = exchange.getRequestBody();
        if (is == null) return new byte[0];
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        int r;
        while ((r = is.read(buf)) != -1) bos.write(buf, 0, r);
        return bos.toByteArray();
    }

    private static Map<String, String> parseQuery(String raw) {
        Map<String, String> m = new LinkedHashMap<>();
        if (raw == null || raw.isEmpty()) return m;
        for (String pair : raw.split("&")) {
            int idx = pair.indexOf('=');
            if (idx > 0) {
                try {
                    String k = URLDecoder.decode(pair.substring(0, idx), "UTF-8");
                    String v = URLDecoder.decode(pair.substring(idx + 1), "UTF-8");
                    m.put(k, v);
                } catch (Exception ignored) {}
            }
        }
        return m;
    }

    private static int parseIntOr(String raw, int fallback) {
        if (raw == null || raw.trim().isEmpty()) return fallback;
        try { return Integer.parseInt(raw.trim()); } catch (NumberFormatException e) { return fallback; }
    }

    private static UUID optUuid(String raw) {
        if (raw == null || raw.trim().isEmpty()) return null;
        try { return UUID.fromString(raw.trim()); } catch (IllegalArgumentException e) { return null; }
    }
}
