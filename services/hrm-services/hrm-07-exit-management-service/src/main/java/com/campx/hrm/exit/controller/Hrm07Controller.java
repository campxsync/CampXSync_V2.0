package com.campx.hrm.exit.controller;

import com.campx.hrm.exit.persistence.Hrm07Database;
import com.campx.hrm.exit.security.Hrm07SecurityContext;
import com.campx.hrm.exit.security.Hrm07SecurityMasker;
import com.campx.hrm.exit.service.Hrm07ApprovalWorkflowService;
import com.campx.hrm.exit.service.Hrm07ClearanceInterviewClosureService;
import com.campx.hrm.exit.service.Hrm07DomainService;
import com.campx.hrm.exit.service.Hrm07IntegrationService;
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
    private final Hrm07ApprovalWorkflowService approvalService;
    private final Hrm07ClearanceInterviewClosureService workflowService;
    private final Hrm07IntegrationService integrationService;
    private final Hrm07Database db;

    public Hrm07Controller(Hrm07DomainService service, Hrm07Database db) {
        this.service = service;
        this.approvalService = new Hrm07ApprovalWorkflowService(service);
        this.workflowService = new Hrm07ClearanceInterviewClosureService(service);
        this.integrationService = new Hrm07IntegrationService(service);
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
            // US-038: Auditor (R28) is strictly read-only across all HRM-07 routes
            if (ctx.isAuditor() && !"GET".equalsIgnoreCase(method) && !"HEAD".equalsIgnoreCase(method)) {
                throw new ProblemJson.ApiException(403, "HRM07_AUDITOR_READ_ONLY", "Forbidden",
                        "Auditor (R28) is strictly read-only; mutations are prohibited.");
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
            if ("POST".equalsIgnoreCase(method) && rel.startsWith("/my/resignation/") && rel.endsWith("/withdraw")) {
                UUID caseId = parsePathUuid(rel.substring("/my/resignation/".length(), rel.length() - "/withdraw".length()));
                sendJson(exchange, 200, JsonUtil.toJson(approvalService.requestWithdrawal(ctx, caseId, jsonBody)), "application/json; charset=utf-8");
                return;
            }
            if ("POST".equalsIgnoreCase(method) && rel.startsWith("/my/exit-interview/")) {
                UUID caseId = parsePathUuid(rel.substring("/my/exit-interview/".length()));
                sendJson(exchange, 200, JsonUtil.toJson(workflowService.submitSelfExitInterview(ctx, caseId, jsonBody)), "application/json; charset=utf-8");
                return;
            }

            // US-018: R05-Only Delegations
            if ("/delegations".equals(rel)) {
                if ("GET".equalsIgnoreCase(method)) {
                    sendJson(exchange, 200, JsonUtil.toJson(approvalService.listDelegations(ctx)), "application/json; charset=utf-8");
                    return;
                }
                if ("POST".equalsIgnoreCase(method)) {
                    sendJson(exchange, 201, JsonUtil.toJson(approvalService.createDelegation(ctx, jsonBody)), "application/json; charset=utf-8");
                    return;
                }
            }
            if ("POST".equalsIgnoreCase(method) && rel.startsWith("/delegations/") && rel.endsWith("/revoke")) {
                UUID delId = parsePathUuid(rel.substring("/delegations/".length(), rel.length() - "/revoke".length()));
                sendJson(exchange, 200, JsonUtil.toJson(approvalService.revokeDelegation(ctx, delId)), "application/json; charset=utf-8");
                return;
            }

            // US-020..022: Scoped Clearances, Fallback & Dual Recovery
            if ("GET".equalsIgnoreCase(method) && "/clearances".equals(rel)) {
                UUID caseFilter = query.get("caseId") != null && !query.get("caseId").isEmpty() ? parsePathUuid(query.get("caseId")) : null;
                sendJson(exchange, 200, JsonUtil.toJson(workflowService.listClearances(ctx, caseFilter)), "application/json; charset=utf-8");
                return;
            }
            if (rel.startsWith("/clearances/")) {
                String tail = rel.substring("/clearances/".length());
                if (!tail.contains("/") && ("PATCH".equalsIgnoreCase(method) || "PUT".equalsIgnoreCase(method))) {
                    sendJson(exchange, 200, JsonUtil.toJson(workflowService.signOrReopenClearance(ctx, parsePathUuid(tail), jsonBody)), "application/json; charset=utf-8");
                    return;
                }
                if (tail.endsWith("/fallback-attest") && "POST".equalsIgnoreCase(method)) {
                    UUID itemId = parsePathUuid(tail.substring(0, tail.length() - "/fallback-attest".length()));
                    sendJson(exchange, 200, JsonUtil.toJson(workflowService.fallbackAttestClearance(ctx, itemId, jsonBody)), "application/json; charset=utf-8");
                    return;
                }
                if (tail.endsWith("/approve-recovery") && "POST".equalsIgnoreCase(method)) {
                    UUID itemId = parsePathUuid(tail.substring(0, tail.length() - "/approve-recovery".length()));
                    sendJson(exchange, 200, JsonUtil.toJson(workflowService.approveDuesRecovery(ctx, itemId, jsonBody)), "application/json; charset=utf-8");
                    return;
                }
            }

            // US-023: Handover Attestation
            if (rel.startsWith("/handovers/") && rel.endsWith("/attest") && ("PATCH".equalsIgnoreCase(method) || "POST".equalsIgnoreCase(method))) {
                UUID hoId = parsePathUuid(rel.substring("/handovers/".length(), rel.length() - "/attest".length()));
                sendJson(exchange, 200, JsonUtil.toJson(workflowService.attestHandover(ctx, hoId, jsonBody)), "application/json; charset=utf-8");
                return;
            }

            // US-031: R04 Strictly E1 Campus Offboarding Readiness
            if ("GET".equalsIgnoreCase(method) && "/campus-offboarding".equals(rel)) {
                sendJson(exchange, 200, JsonUtil.toJson(workflowService.getCampusOffboardingReadiness(ctx)), "application/json; charset=utf-8");
                return;
            }

            // US-009: Upcoming-Separation Worklist
            if ("GET".equalsIgnoreCase(method) && "/worklist/upcoming-separations".equals(rel)) {
                int days = 90;
                if (query.get("days") != null && !query.get("days").isEmpty()) {
                    try { days = Integer.parseInt(query.get("days")); } catch (NumberFormatException ignored) {}
                }
                sendJson(exchange, 200, JsonUtil.toJson(integrationService.getUpcomingSeparationsWorklist(ctx, days)), "application/json; charset=utf-8");
                return;
            }

            // US-026 & US-047: R27/CADM-02 IAM Revocation & Restore Ack
            if ("POST".equalsIgnoreCase(method) && rel.startsWith("/integrations/iam/revocations/") && rel.endsWith("/ack")) {
                UUID caseId = parsePathUuid(rel.substring("/integrations/iam/revocations/".length(), rel.length() - "/ack".length()));
                sendJson(exchange, 200, JsonUtil.toJson(integrationService.ackIamRevocation(ctx, caseId, jsonBody, idempotencyKey)), "application/json; charset=utf-8");
                return;
            }
            if ("POST".equalsIgnoreCase(method) && rel.startsWith("/integrations/iam/restores/") && rel.endsWith("/ack")) {
                UUID caseId = parsePathUuid(rel.substring("/integrations/iam/restores/".length(), rel.length() - "/ack".length()));
                sendJson(exchange, 200, JsonUtil.toJson(integrationService.ackIamRestore(ctx, caseId, jsonBody, idempotencyKey)), "application/json; charset=utf-8");
                return;
            }

            // US-030: R27 Outbox Polling & Ack Relay
            if ("GET".equalsIgnoreCase(method) && "/integrations/outbox/pending".equals(rel)) {
                int limit = 50;
                if (query.get("limit") != null && !query.get("limit").isEmpty()) {
                    try { limit = Integer.parseInt(query.get("limit")); } catch (NumberFormatException ignored) {}
                }
                sendJson(exchange, 200, JsonUtil.toJson(integrationService.pollPendingOutbox(ctx, limit)), "application/json; charset=utf-8");
                return;
            }
            if ("POST".equalsIgnoreCase(method) && rel.startsWith("/integrations/outbox/") && rel.endsWith("/ack")) {
                UUID eventId = parsePathUuid(rel.substring("/integrations/outbox/".length(), rel.length() - "/ack".length()));
                sendJson(exchange, 200, JsonUtil.toJson(integrationService.ackOutboxEvent(ctx, eventId)), "application/json; charset=utf-8");
                return;
            }

            // US-033: HRM-08 k-Anonymized Attrition Analytics Feed
            if ("GET".equalsIgnoreCase(method) && "/integrations/analytics/attrition-summary".equals(rel)) {
                sendJson(exchange, 200, JsonUtil.toJson(integrationService.getAttritionAnalyticsSummary(ctx)), "application/json; charset=utf-8");
                return;
            }

            // US-038: Auditor (R28) & HR Manager (R17) Read-Only Compliance Audit Trail (E3 narratives masked)
            if ("GET".equalsIgnoreCase(method) && "/audit-trail".equals(rel)) {
                UUID caseFilter = query.get("caseId") != null && !query.get("caseId").isEmpty() ? parsePathUuid(query.get("caseId")) : null;
                int limit = 100;
                if (query.get("limit") != null && !query.get("limit").isEmpty()) {
                    try { limit = Integer.parseInt(query.get("limit")); } catch (NumberFormatException ignored) {}
                }
                sendJson(exchange, 200, JsonUtil.toJson(integrationService.getComplianceAuditTrail(ctx, caseFilter, limit)), "application/json; charset=utf-8");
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
                if (tail.endsWith("/hod-review") && "POST".equalsIgnoreCase(method)) {
                    UUID caseId = parsePathUuid(tail.substring(0, tail.length() - "/hod-review".length()));
                    sendJson(exchange, 200, JsonUtil.toJson(approvalService.hodReview(ctx, caseId, jsonBody)), "application/json; charset=utf-8");
                    return;
                }
                if (tail.endsWith("/escalate-hod") && "POST".equalsIgnoreCase(method)) {
                    UUID caseId = parsePathUuid(tail.substring(0, tail.length() - "/escalate-hod".length()));
                    sendJson(exchange, 200, JsonUtil.toJson(approvalService.escalateAbsentHod(ctx, caseId, jsonBody)), "application/json; charset=utf-8");
                    return;
                }
                if (tail.endsWith("/approve") && "POST".equalsIgnoreCase(method)) {
                    UUID caseId = parsePathUuid(tail.substring(0, tail.length() - "/approve".length()));
                    Integer ifMatch = parseIfMatchVersion(exchange.getRequestHeaders().getFirst("If-Match"), jsonBody);
                    sendJson(exchange, 200, JsonUtil.toJson(approvalService.approveOrRejectCase(ctx, caseId, jsonBody, ifMatch, idempotencyKey)), "application/json; charset=utf-8");
                    return;
                }
                if (tail.endsWith("/lwd") && ("PATCH".equalsIgnoreCase(method) || "PUT".equalsIgnoreCase(method))) {
                    UUID caseId = parsePathUuid(tail.substring(0, tail.length() - "/lwd".length()));
                    Integer ifMatch = parseIfMatchVersion(exchange.getRequestHeaders().getFirst("If-Match"), jsonBody);
                    sendJson(exchange, 200, JsonUtil.toJson(approvalService.modifyApprovedLwd(ctx, caseId, jsonBody, ifMatch)), "application/json; charset=utf-8");
                    return;
                }
                if (tail.endsWith("/withdrawal-decision") && "POST".equalsIgnoreCase(method)) {
                    UUID caseId = parsePathUuid(tail.substring(0, tail.length() - "/withdrawal-decision".length()));
                    sendJson(exchange, 200, JsonUtil.toJson(approvalService.decideWithdrawal(ctx, caseId, jsonBody)), "application/json; charset=utf-8");
                    return;
                }
                if (tail.endsWith("/reverse") && "POST".equalsIgnoreCase(method)) {
                    UUID caseId = parsePathUuid(tail.substring(0, tail.length() - "/reverse".length()));
                    sendJson(exchange, 200, JsonUtil.toJson(approvalService.reverseTerminationOrAbsconding(ctx, caseId, jsonBody)), "application/json; charset=utf-8");
                    return;
                }
                if (tail.endsWith("/handovers") && "POST".equalsIgnoreCase(method)) {
                    UUID caseId = parsePathUuid(tail.substring(0, tail.length() - "/handovers".length()));
                    sendJson(exchange, 201, JsonUtil.toJson(workflowService.submitHandover(ctx, caseId, jsonBody)), "application/json; charset=utf-8");
                    return;
                }
                if (tail.endsWith("/exit-interview/schedule") && ("POST".equalsIgnoreCase(method) || "PATCH".equalsIgnoreCase(method))) {
                    UUID caseId = parsePathUuid(tail.substring(0, tail.length() - "/exit-interview/schedule".length()));
                    sendJson(exchange, 200, JsonUtil.toJson(workflowService.scheduleExitInterview(ctx, caseId, jsonBody)), "application/json; charset=utf-8");
                    return;
                }
                if (tail.endsWith("/exit-interview") && "GET".equalsIgnoreCase(method)) {
                    UUID caseId = parsePathUuid(tail.substring(0, tail.length() - "/exit-interview".length()));
                    sendJson(exchange, 200, JsonUtil.toJson(workflowService.readExitInterviewE3(ctx, caseId)), "application/json; charset=utf-8");
                    return;
                }
                if (tail.endsWith("/closer-eligibility") && "GET".equalsIgnoreCase(method)) {
                    UUID caseId = parsePathUuid(tail.substring(0, tail.length() - "/closer-eligibility".length()));
                    sendJson(exchange, 200, JsonUtil.toJson(workflowService.checkCloserEligibility(ctx, caseId)), "application/json; charset=utf-8");
                    return;
                }
                if (tail.endsWith("/close") && "POST".equalsIgnoreCase(method)) {
                    UUID caseId = parsePathUuid(tail.substring(0, tail.length() - "/close".length()));
                    sendJson(exchange, 200, JsonUtil.toJson(workflowService.closeExitCase(ctx, caseId, jsonBody, idempotencyKey)), "application/json; charset=utf-8");
                    return;
                }
                if (tail.endsWith("/retry-closure") && "POST".equalsIgnoreCase(method)) {
                    UUID caseId = parsePathUuid(tail.substring(0, tail.length() - "/retry-closure".length()));
                    sendJson(exchange, 200, JsonUtil.toJson(integrationService.retryClosure(ctx, caseId, idempotencyKey)), "application/json; charset=utf-8");
                    return;
                }
                if (tail.endsWith("/post-closure-addenda")) {
                    UUID caseId = parsePathUuid(tail.substring(0, tail.length() - "/post-closure-addenda".length()));
                    if ("GET".equalsIgnoreCase(method)) {
                        sendJson(exchange, 200, JsonUtil.toJson(integrationService.listPostClosureAddenda(ctx, caseId)), "application/json; charset=utf-8");
                        return;
                    }
                    if ("POST".equalsIgnoreCase(method)) {
                        sendJson(exchange, 201, JsonUtil.toJson(integrationService.createPostClosureAddendum(ctx, caseId, jsonBody, idempotencyKey)), "application/json; charset=utf-8");
                        return;
                    }
                }
                if (tail.endsWith("/letters/reissue") && "POST".equalsIgnoreCase(method)) {
                    UUID caseId = parsePathUuid(tail.substring(0, tail.length() - "/letters/reissue".length()));
                    sendJson(exchange, 200, JsonUtil.toJson(integrationService.reissueLetterToken(ctx, caseId)), "application/json; charset=utf-8");
                    return;
                }
                if (tail.endsWith("/letters/download") && "POST".equalsIgnoreCase(method)) {
                    UUID caseId = parsePathUuid(tail.substring(0, tail.length() - "/letters/download".length()));
                    sendJson(exchange, 200, JsonUtil.toJson(integrationService.redeemLetterDownload(ctx, caseId, jsonBody)), "application/json; charset=utf-8");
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

    private static Integer parseIfMatchVersion(String ifMatchHeader, Map<String, Object> body) {
        if (ifMatchHeader != null && !ifMatchHeader.trim().isEmpty()) {
            String cleaned = ifMatchHeader.trim().replace("\"", "").replace("W/", "");
            try { return Integer.valueOf(Integer.parseInt(cleaned)); } catch (NumberFormatException ignored) {}
        }
        return JsonUtil.integer(body, "rowVersion");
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
