package com.campx.hrm.employee.controller;

import com.campx.hrm.employee.persistence.Hrm01Database;
import com.campx.hrm.employee.security.Hrm01SecurityContext;
import com.campx.hrm.employee.service.Hrm01DomainService;
import com.campx.hrm.employee.util.JsonUtil;
import com.campx.hrm.employee.util.ProblemJson;
import com.campx.logger.CampXLogger;
import com.campx.logger.CampXLoggerFactory;
import com.sun.net.httpserver.HttpExchange;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * REST/JSON controller for HRM-01 Employee Information Service on JDK HttpServer.
 */
public class Hrm01Controller {

    private static final CampXLogger logger = CampXLoggerFactory.getLogger(Hrm01Controller.class);
    private static final String BASE = "/api/v1/hrm/01";

    private final Hrm01DomainService service;
    private final Hrm01Database db;

    public Hrm01Controller(Hrm01DomainService service, Hrm01Database db) {
        this.service = service;
        this.db = db;
    }

    public void handleHealth(HttpExchange exchange) throws IOException {
        boolean dbOk = db.isHealthy();
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("service", "hrm-01-employee-info-service");
        body.put("status", dbOk ? "UP" : "DOWN");
        body.put("database", dbOk ? "UP" : "DOWN");
        sendJson(exchange, dbOk ? 200 : 503, JsonUtil.toJson(body), "application/json");
    }

    public void handleMetrics(HttpExchange exchange) throws IOException {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("service", "hrm-01-employee-info-service");
        body.put("port", 8115);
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
            Hrm01SecurityContext ctx = Hrm01SecurityContext.authenticate(exchange, bodyBytes);
            correlationId = ctx.getCorrelationId();
            Map<String, String> query = parseQuery(exchange.getRequestURI().getRawQuery());
            Map<String, Object> body = bodyBytes.length > 0
                    ? JsonUtil.parseObject(new String(bodyBytes, StandardCharsets.UTF_8))
                    : new LinkedHashMap<String, Object>();

            if ("/employees".equals(subPath) && "GET".equals(method)) {
                int limit = parseIntOr(query.get("limit"), 20);
                int offset = parseIntOr(query.get("offset"), 0);
                Map<String, Object> res = service.searchEmployees(
                        ctx, query.get("q"), query.get("status"),
                        optUuid(query.get("departmentId")), optUuid(query.get("collegeId")), limit, offset);
                sendJson(exchange, 200, JsonUtil.toJson(res), "application/json");
                return;
            }
            if ("/employees".equals(subPath) && "POST".equals(method)) {
                String idemKey = exchange.getRequestHeaders().getFirst("Idempotency-Key");
                Map<String, Object> res = service.createEmployee(ctx, body, idemKey, method, fullPath);
                sendJson(exchange, 201, JsonUtil.toJson(res), "application/json");
                return;
            }
            if ("/employees/context:batch".equals(subPath) && "POST".equals(method)) {
                List<String> ids = JsonUtil.stringList(body, "employeeIds");
                sendJson(exchange, 200, JsonUtil.toJson(service.getEmployeeContextBatch(ctx, ids)), "application/json");
                return;
            }
            if ("/directory".equals(subPath) && "GET".equals(method)) {
                sendJson(exchange, 200, JsonUtil.toJson(
                        service.getDirectoryProjection(ctx, optUuid(query.get("collegeId")), query.get("q"), parseIntOr(query.get("limit"), 50))),
                        "application/json");
                return;
            }
            if ("/faculty/active".equals(subPath) && "GET".equals(method)) {
                sendJson(exchange, 200, JsonUtil.toJson(service.getActiveFacultyForAcademic(ctx, optUuid(query.get("collegeId")))),
                        "application/json");
                return;
            }
            if ("/designations".equals(subPath) && "GET".equals(method)) {
                sendJson(exchange, 200, JsonUtil.toJson(service.listDesignations(ctx)), "application/json");
                return;
            }
            if ("/onboarding-handoff".equals(subPath) && "POST".equals(method)) {
                String idemKey = exchange.getRequestHeaders().getFirst("Idempotency-Key");
                Map<String, Object> res = service.createEmployee(ctx, body, idemKey, method, fullPath);
                sendJson(exchange, 201, JsonUtil.toJson(res), "application/json");
                return;
            }
            if ("/exit-outcome".equals(subPath) && "POST".equals(method)) {
                UUID empId = UUID.fromString(JsonUtil.str(body, "employeeId"));
                sendJson(exchange, 200, JsonUtil.toJson(service.transitionStatus(ctx, empId, body)), "application/json");
                return;
            }
            if ("/integrations/hrm07/status-handoff".equals(subPath) && "POST".equals(method)) {
                sendJson(exchange, 200, JsonUtil.toJson(service.handleHrm07StatusHandoff(ctx, body)), "application/json");
                return;
            }
            if ("/integrations/hrm07/upcoming-separations".equals(subPath) && "GET".equals(method)) {
                int days = 90;
                if (query.get("days") != null && !query.get("days").trim().isEmpty()) {
                    days = Integer.parseInt(query.get("days").trim());
                }
                sendJson(exchange, 200, JsonUtil.toJson(service.listUpcomingSeparationsForHrm07(ctx, days)), "application/json");
                return;
            }
            if ("/analytics/workforce".equals(subPath) && "GET".equals(method)) {
                sendJson(exchange, 200, JsonUtil.toJson(
                        service.getDirectoryProjection(ctx, optUuid(query.get("collegeId")), null, 100)),
                        "application/json");
                return;
            }

            // /change-requests/{id}/approve
            if (subPath.startsWith("/change-requests/") && subPath.endsWith("/approve") && "POST".equals(method)) {
                String idStr = subPath.substring("/change-requests/".length(), subPath.length() - "/approve".length());
                sendJson(exchange, 200, JsonUtil.toJson(service.approveChangeRequest(ctx, UUID.fromString(idStr), body)), "application/json");
                return;
            }

            // /employees/{id}/...
            if (subPath.startsWith("/employees/")) {
                String rest = subPath.substring("/employees/".length());
                String[] parts = rest.split("/", 2);
                UUID employeeId = UUID.fromString(parts[0]);
                if (parts.length == 1) {
                    if ("GET".equals(method)) {
                        sendJson(exchange, 200, JsonUtil.toJson(service.getEmployeeProfile(ctx, employeeId)), "application/json");
                        return;
                    }
                    if ("PATCH".equals(method) || "PUT".equals(method)) {
                        Map<String, Object> res = service.updateEmployee(ctx, employeeId, body);
                        int status = "PENDING_APPROVAL".equals(res.get("status")) ? 202 : 200;
                        sendJson(exchange, status, JsonUtil.toJson(res), "application/json");
                        return;
                    }
                    if ("DELETE".equals(method)) {
                        sendJson(exchange, 200, JsonUtil.toJson(service.deactivateEmployee(ctx, employeeId, query.get("reason"))), "application/json");
                        return;
                    }
                } else {
                    String action = parts[1];
                    if ("contacts".equals(action) && "POST".equals(method)) {
                        sendJson(exchange, 201, JsonUtil.toJson(service.addContact(ctx, employeeId, body)), "application/json");
                        return;
                    }
                    if ("emergency-contacts".equals(action) && "POST".equals(method)) {
                        sendJson(exchange, 201, JsonUtil.toJson(service.addEmergencyContact(ctx, employeeId, body)), "application/json");
                        return;
                    }
                    if ("qualifications".equals(action) && "POST".equals(method)) {
                        sendJson(exchange, 201, JsonUtil.toJson(service.addQualification(ctx, employeeId, body)), "application/json");
                        return;
                    }
                    if ("document-refs".equals(action) && "POST".equals(method)) {
                        sendJson(exchange, 201, JsonUtil.toJson(service.addDocumentRef(ctx, employeeId, body)), "application/json");
                        return;
                    }
                    if ("identifiers".equals(action) && "POST".equals(method)) {
                        sendJson(exchange, 201, JsonUtil.toJson(service.addIdentifier(ctx, employeeId, body)), "application/json");
                        return;
                    }
                    if ("assignments".equals(action) && "POST".equals(method)) {
                        sendJson(exchange, 201, JsonUtil.toJson(service.assignEmployee(ctx, employeeId, body)), "application/json");
                        return;
                    }
                    if ("assignments".equals(action) && "GET".equals(method)) {
                        sendJson(exchange, 200, JsonUtil.toJson(service.getAssignmentTimeline(ctx, employeeId, query.get("asOfDate"))), "application/json");
                        return;
                    }
                    if ("status".equals(action) && "POST".equals(method)) {
                        Map<String, Object> res = service.transitionStatus(ctx, employeeId, body);
                        int status = "PENDING_APPROVAL".equals(res.get("status")) ? 202 : 200;
                        sendJson(exchange, status, JsonUtil.toJson(res), "application/json");
                        return;
                    }
                    if ("context".equals(action) && "GET".equals(method)) {
                        sendJson(exchange, 200, JsonUtil.toJson(service.getEmployeeProfile(ctx, employeeId)), "application/json");
                        return;
                    }
                    if ("user-link".equals(action) && "POST".equals(method)) {
                        UUID userProfileId = UUID.fromString(JsonUtil.str(body, "userProfileId"));
                        sendJson(exchange, 200, JsonUtil.toJson(service.linkUserAccount(ctx, employeeId, userProfileId)), "application/json");
                        return;
                    }
                }
            }

            sendJson(exchange, 404, ProblemJson.build(404, "HRM01_ENDPOINT_NOT_FOUND", "Not Found",
                    "Unknown endpoint: " + method + " " + fullPath, fullPath, correlationId), "application/problem+json");
        } catch (ProblemJson.ApiException ex) {
            logger.warn("HRM-01 rejected {} {} status={} code={} corr={}", method, fullPath, ex.getStatus(), ex.getCode(), correlationId);
            sendJson(exchange, ex.getStatus(), ProblemJson.build(ex.getStatus(), ex.getCode(), ex.getTitle(),
                    ex.getMessage(), fullPath, correlationId), "application/problem+json");
        } catch (IllegalArgumentException ex) {
            logger.warn("HRM-01 bad request {} {} corr={}", method, fullPath, correlationId);
            sendJson(exchange, 400, ProblemJson.build(400, "HRM01_BAD_REQUEST", "Bad Request",
                    ex.getMessage(), fullPath, correlationId), "application/problem+json");
        } catch (Exception ex) {
            logger.error("HRM-01 internal error {} {} corr={}: {}", method, fullPath, correlationId, ex.getMessage());
            sendJson(exchange, 500, ProblemJson.build(500, "HRM01_INTERNAL_ERROR", "Internal Server Error",
                    "An unexpected error occurred.", fullPath, correlationId), "application/problem+json");
        }
    }

    private static byte[] readBody(HttpExchange exchange) throws IOException {
        try (InputStream is = exchange.getRequestBody();
             ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
            byte[] buf = new byte[4096];
            int n;
            while ((n = is.read(buf)) != -1) {
                bos.write(buf, 0, n);
            }
            return bos.toByteArray();
        }
    }

    private static void sendJson(HttpExchange exchange, int status, String json, String contentType) throws IOException {
        byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", contentType + "; charset=utf-8");
        exchange.sendResponseHeaders(status, bytes.length);
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(bytes);
        }
    }

    private static Map<String, String> parseQuery(String raw) {
        Map<String, String> map = new LinkedHashMap<>();
        if (raw == null || raw.isEmpty()) return map;
        for (String pair : raw.split("&")) {
            int eq = pair.indexOf('=');
            if (eq > 0) {
                map.put(pair.substring(0, eq), pair.substring(eq + 1));
            }
        }
        return map;
    }

    private static int parseIntOr(String val, int def) {
        if (val == null || val.isEmpty()) return def;
        try { return Integer.parseInt(val); } catch (NumberFormatException e) { return def; }
    }

    private static UUID optUuid(String val) {
        if (val == null || val.isEmpty()) return null;
        return UUID.fromString(val);
    }
}
