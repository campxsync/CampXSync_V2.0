package com.campx.hrm.recruitment.controller;

import com.campx.hrm.recruitment.persistence.Hrm06Database;
import com.campx.hrm.recruitment.security.Hrm06SecurityContext;
import com.campx.hrm.recruitment.security.SecurityMasker;
import com.campx.hrm.recruitment.service.Hrm06DomainService;
import com.campx.hrm.recruitment.util.JsonUtil;
import com.campx.hrm.recruitment.util.ProblemJson;
import com.campx.logger.CampXLogger;
import com.campx.logger.CampXLoggerFactory;
import com.sun.net.httpserver.HttpExchange;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

/**
 * HTTP router for HRM-06 Recruitment & Onboarding Service (:8120, /api/v1/hrm/06/*).
 * Enforces RFC 7807 application/problem+json and SecurityMasker on all error paths (US-004, US-040).
 */
public class Hrm06Controller {

    private static final CampXLogger logger = CampXLoggerFactory.getLogger(Hrm06Controller.class);
    private static final String PREFIX = "/api/v1/hrm/06";

    private final Hrm06DomainService service;
    private final Hrm06Database db;
    private final AtomicLong requestCount = new AtomicLong(0L);

    public Hrm06Controller(Hrm06DomainService service, Hrm06Database db) {
        this.service = service;
        this.db = db;
    }

    public void handleHealth(HttpExchange exchange) throws IOException {
        boolean healthy = db.isHealthy();
        Map<String, Object> body = new LinkedHashMap<String, Object>();
        body.put("service", "hrm-06-recruitment-onboarding-service");
        body.put("status", healthy ? "UP" : "DOWN");
        body.put("port", Integer.valueOf(8120));
        sendJson(exchange, healthy ? 200 : 503, JsonUtil.toJson(body), "application/json");
    }

    public void handleReady(HttpExchange exchange) throws IOException {
        handleHealth(exchange);
    }

    public void handleMetrics(HttpExchange exchange) throws IOException {
        Map<String, Object> body = new LinkedHashMap<String, Object>();
        body.put("service", "hrm-06-recruitment-onboarding-service");
        body.put("requestsTotal", Long.valueOf(requestCount.get()));
        body.put("dbHealthy", Boolean.valueOf(db.isHealthy()));
        sendJson(exchange, 200, JsonUtil.toJson(body), "application/json");
    }

    public void handleApi(HttpExchange exchange) throws IOException {
        requestCount.incrementAndGet();
        String method = exchange.getRequestMethod();
        String fullPath = exchange.getRequestURI().getPath();
        String subPath = fullPath.startsWith(PREFIX) ? fullPath.substring(PREFIX.length()) : fullPath;
        if (subPath.isEmpty()) subPath = "/";
        Map<String, String> qp = parseQuery(exchange.getRequestURI().getRawQuery());
        byte[] bodyBytes = readBytes(exchange.getRequestBody());
        String corrId = exchange.getRequestHeaders().getFirst("X-Correlation-Id");
        if (corrId == null || corrId.trim().isEmpty()) corrId = UUID.randomUUID().toString();

        try {
            if ("/health".equals(subPath) && "GET".equals(method)) { handleHealth(exchange); return; }
            if ("/ready".equals(subPath) && "GET".equals(method)) { handleReady(exchange); return; }

            Hrm06SecurityContext ctx = Hrm06SecurityContext.authenticate(exchange, bodyBytes);
            corrId = ctx.getCorrelationId();
            Map<String, Object> body = bodyBytes.length > 0
                    ? JsonUtil.parseObject(new String(bodyBytes, StandardCharsets.UTF_8))
                    : new LinkedHashMap<String, Object>();
            String idemKey = exchange.getRequestHeaders().getFirst("Idempotency-Key");

            // 1. Templates (US-007)
            if ("/templates".equals(subPath)) {
                if ("GET".equals(method)) { sendJson(exchange, 200, JsonUtil.toJson(service.listTemplates(ctx, qp.get("templateType"))), "application/json"); return; }
                if ("POST".equals(method) || "PUT".equals(method)) { sendJson(exchange, 201, JsonUtil.toJson(service.createTemplate(ctx, body)), "application/json"); return; }
            }

            // 2. Requisitions (US-008..010)
            if ("/requisitions".equals(subPath)) {
                if ("GET".equals(method)) { sendJson(exchange, 200, JsonUtil.toJson(service.listRequisitions(ctx, qp.get("status"))), "application/json"); return; }
                if ("POST".equals(method)) { sendJson(exchange, 201, JsonUtil.toJson(service.createRequisition(ctx, body)), "application/json"); return; }
            }
            if (subPath.startsWith("/requisitions/") && "POST".equals(method)) {
                String rest = subPath.substring("/requisitions/".length());
                String[] parts = rest.split("/", 2);
                UUID reqId = UUID.fromString(parts[0]);
                if (parts.length == 2) {
                    if ("submit".equals(parts[1])) { sendJson(exchange, 200, JsonUtil.toJson(service.submitRequisition(ctx, reqId)), "application/json"); return; }
                    if ("approve".equals(parts[1])) { sendJson(exchange, 200, JsonUtil.toJson(service.decideRequisition(ctx, reqId, true, null, JsonUtil.integer(body, "version"))), "application/json"); return; }
                    if ("reject".equals(parts[1])) { sendJson(exchange, 200, JsonUtil.toJson(service.decideRequisition(ctx, reqId, false, JsonUtil.str(body, "reason"), JsonUtil.integer(body, "version"))), "application/json"); return; }
                    if ("close".equals(parts[1])) { sendJson(exchange, 200, JsonUtil.toJson(service.closeOrCancelRequisition(ctx, reqId, "CLOSED", body)), "application/json"); return; }
                    if ("cancel".equals(parts[1])) { sendJson(exchange, 200, JsonUtil.toJson(service.closeOrCancelRequisition(ctx, reqId, "CANCELLED", body)), "application/json"); return; }
                }
            }

            // 3. Postings & Public/Internal Job Board (US-011..012)
            if ("/postings".equals(subPath) && "POST".equals(method)) {
                sendJson(exchange, 201, JsonUtil.toJson(service.createPosting(ctx, body)), "application/json");
                return;
            }
            if ("/public/postings".equals(subPath) && "GET".equals(method)) {
                sendJson(exchange, 200, JsonUtil.toJson(service.listPublicPostings(ctx)), "application/json");
                return;
            }
            if ("/internal/postings".equals(subPath) && "GET".equals(method)) {
                sendJson(exchange, 200, JsonUtil.toJson(service.listInternalPostings(ctx)), "application/json");
                return;
            }

            // 4. Candidate Portal & Applications (US-013..017)
            if ("/candidate/uploads/resume".equals(subPath) && "POST".equals(method)) {
                sendJson(exchange, 201, JsonUtil.toJson(service.uploadCandidateResume(ctx, body)), "application/json");
                return;
            }
            if ("/candidate/applications".equals(subPath)) {
                if ("GET".equals(method)) { sendJson(exchange, 200, JsonUtil.toJson(service.listApplications(ctx, qp.get("stage"), true)), "application/json"); return; }
                if ("POST".equals(method)) { sendJson(exchange, 201, JsonUtil.toJson(service.submitApplication(ctx, body, idemKey, false)), "application/json"); return; }
            }
            if ("/internal/applications".equals(subPath) && "POST".equals(method)) {
                sendJson(exchange, 201, JsonUtil.toJson(service.submitApplication(ctx, body, idemKey, true)), "application/json");
                return;
            }
            if ("/candidate/consent/withdraw".equals(subPath) && "POST".equals(method)) {
                sendJson(exchange, 200, JsonUtil.toJson(service.withdrawConsent(ctx)), "application/json");
                return;
            }
            if (subPath.startsWith("/candidate/applications/") && subPath.endsWith("/withdraw") && "POST".equals(method)) {
                UUID appId = UUID.fromString(subPath.substring("/candidate/applications/".length(), subPath.length() - "/withdraw".length()));
                Map<String, Object> wBody = new LinkedHashMap<String, Object>(body);
                wBody.put("toStage", "WITHDRAWN");
                sendJson(exchange, 200, JsonUtil.toJson(service.transitionStage(ctx, appId, wBody)), "application/json");
                return;
            }
            if ("/candidates/merge".equals(subPath) && "POST".equals(method)) {
                sendJson(exchange, 200, JsonUtil.toJson(service.mergeCandidates(ctx, body)), "application/json");
                return;
            }
            if ("/candidates/unmerge".equals(subPath) && "POST".equals(method)) {
                sendJson(exchange, 200, JsonUtil.toJson(service.unmergeCandidate(ctx, body)), "application/json");
                return;
            }
            if ("/applications/bulk-stage".equals(subPath) && "POST".equals(method)) {
                sendJson(exchange, 200, JsonUtil.toJson(service.bulkTransitionStage(ctx, body)), "application/json");
                return;
            }
            if ("/applications/walk-in-import".equals(subPath) && "POST".equals(method)) {
                sendJson(exchange, 201, JsonUtil.toJson(service.walkInImport(ctx, body)), "application/json");
                return;
            }
            if ("/applications".equals(subPath) && "GET".equals(method)) {
                sendJson(exchange, 200, JsonUtil.toJson(service.listApplications(ctx, qp.get("stage"), false)), "application/json");
                return;
            }
            if (subPath.startsWith("/applications/") && "POST".equals(method)) {
                String rest = subPath.substring("/applications/".length());
                String[] parts = rest.split("/", 2);
                UUID appId = UUID.fromString(parts[0]);
                if (parts.length == 2 && "stage".equals(parts[1])) {
                    sendJson(exchange, 200, JsonUtil.toJson(service.transitionStage(ctx, appId, body)), "application/json");
                    return;
                }
                if (parts.length == 2 && "recommend-selection".equals(parts[1])) {
                    sendJson(exchange, 200, JsonUtil.toJson(service.recommendSelection(ctx, appId, body)), "application/json");
                    return;
                }
            }

            // 5. Interviews, COI & Blind Scorecards (US-018..020)
            if ("/interviews".equals(subPath) && "POST".equals(method)) {
                sendJson(exchange, 201, JsonUtil.toJson(service.scheduleInterview(ctx, body)), "application/json");
                return;
            }
            if (subPath.startsWith("/interviews/") && ("PATCH".equals(method) || "PUT".equals(method))) {
                UUID intId = UUID.fromString(subPath.substring("/interviews/".length()));
                sendJson(exchange, 200, JsonUtil.toJson(service.updateInterviewStatus(ctx, intId, body)), "application/json");
                return;
            }
            if (subPath.startsWith("/panelist/interviews/")) {
                String rest = subPath.substring("/panelist/interviews/".length());
                String[] parts = rest.split("/", 2);
                UUID intId = UUID.fromString(parts[0]);
                if (parts.length == 1 && "GET".equals(method)) {
                    sendJson(exchange, 200, JsonUtil.toJson(service.getPanelistDossier(ctx, intId)), "application/json");
                    return;
                }
                if (parts.length == 2 && "coi".equals(parts[1]) && "POST".equals(method)) {
                    sendJson(exchange, 201, JsonUtil.toJson(service.submitCoiDeclaration(ctx, intId, body)), "application/json");
                    return;
                }
                if (parts.length == 2 && "scorecard".equals(parts[1]) && "POST".equals(method)) {
                    sendJson(exchange, 201, JsonUtil.toJson(service.submitScorecard(ctx, intId, body)), "application/json");
                    return;
                }
            }

            // 6. Offers & Candidate Acceptance (US-021..025)
            if ("/offers".equals(subPath) && "POST".equals(method)) {
                sendJson(exchange, 201, JsonUtil.toJson(service.draftOffer(ctx, body)), "application/json");
                return;
            }
            if (subPath.startsWith("/offers/") && "PUT".equals(method)) {
                UUID offerId = UUID.fromString(subPath.substring("/offers/".length()));
                sendJson(exchange, 200, JsonUtil.toJson(service.reviseOffer(ctx, offerId, body)), "application/json");
                return;
            }
            if (subPath.startsWith("/offers/") && "POST".equals(method)) {
                String rest = subPath.substring("/offers/".length());
                String[] parts = rest.split("/", 2);
                UUID offerId = UUID.fromString(parts[0]);
                if (parts.length == 2 && "approve".equals(parts[1])) { sendJson(exchange, 200, JsonUtil.toJson(service.approveOffer(ctx, offerId, body, idemKey)), "application/json"); return; }
                if (parts.length == 2 && "release".equals(parts[1])) { sendJson(exchange, 200, JsonUtil.toJson(service.releaseOffer(ctx, offerId)), "application/json"); return; }
                if (parts.length == 2 && "withdraw".equals(parts[1])) { sendJson(exchange, 200, JsonUtil.toJson(service.withdrawOffer(ctx, offerId, body)), "application/json"); return; }
                if (parts.length == 2 && "extend".equals(parts[1])) { sendJson(exchange, 200, JsonUtil.toJson(service.extendOffer(ctx, offerId, body)), "application/json"); return; }
            }
            if (subPath.startsWith("/candidate/offers/") && subPath.endsWith("/respond") && "POST".equals(method)) {
                UUID offerId = UUID.fromString(subPath.substring("/candidate/offers/".length(), subPath.length() - "/respond".length()));
                sendJson(exchange, 200, JsonUtil.toJson(service.respondToOffer(ctx, offerId, body)), "application/json");
                return;
            }

            // 7. Onboarding, Joining Form, Tasks & Day-1 Handoff (US-026..029)
            if (subPath.startsWith("/candidate/onboarding/") && subPath.endsWith("/joining-form") && "POST".equals(method)) {
                UUID caseId = UUID.fromString(subPath.substring("/candidate/onboarding/".length(), subPath.length() - "/joining-form".length()));
                sendJson(exchange, 201, JsonUtil.toJson(service.submitJoiningForm(ctx, caseId, body)), "application/json");
                return;
            }
            if (subPath.startsWith("/onboarding/") && subPath.contains("/tasks/") && ("PATCH".equals(method) || "PUT".equals(method))) {
                String rest = subPath.substring("/onboarding/".length());
                String[] parts = rest.split("/tasks/");
                UUID caseId = UUID.fromString(parts[0]);
                UUID taskId = UUID.fromString(parts[1]);
                sendJson(exchange, 200, JsonUtil.toJson(service.updateOnboardingTask(ctx, caseId, taskId, body)), "application/json");
                return;
            }
            if (subPath.startsWith("/onboarding/") && subPath.endsWith("/bgv") && "POST".equals(method)) {
                UUID caseId = UUID.fromString(subPath.substring("/onboarding/".length(), subPath.length() - "/bgv".length()));
                sendJson(exchange, 200, JsonUtil.toJson(service.updateBgvOrExit(ctx, caseId, body)), "application/json");
                return;
            }
            if (subPath.startsWith("/onboarding/") && subPath.endsWith("/confirm-join-and-handoff") && "POST".equals(method)) {
                UUID caseId = UUID.fromString(subPath.substring("/onboarding/".length(), subPath.length() - "/confirm-join-and-handoff".length()));
                sendJson(exchange, 200, JsonUtil.toJson(service.confirmJoinAndHandoff(ctx, caseId, idemKey)), "application/json");
                return;
            }

            // 8. Scoped Views: R04 Readiness, R27 Analytics & Outbox Relay, R28 Audit (US-029..032, US-037)
            if ("/campus-readiness".equals(subPath) && "GET".equals(method)) {
                sendJson(exchange, 200, JsonUtil.toJson(service.getCampusReadiness(ctx)), "application/json");
                return;
            }
            if ("/integrations/analytics/recruitment-funnel".equals(subPath) && "GET".equals(method)) {
                sendJson(exchange, 200, JsonUtil.toJson(service.getAnalyticsFunnel(ctx)), "application/json");
                return;
            }
            if ("/integrations/outbox/pending".equals(subPath) && "GET".equals(method)) {
                sendJson(exchange, 200, JsonUtil.toJson(service.pollPendingOutbox(ctx)), "application/json");
                return;
            }
            if (subPath.startsWith("/integrations/outbox/") && subPath.endsWith("/ack") && "POST".equals(method)) {
                UUID eventId = UUID.fromString(subPath.substring("/integrations/outbox/".length(), subPath.length() - "/ack".length()));
                sendJson(exchange, 200, JsonUtil.toJson(service.ackOutboxEvent(ctx, eventId)), "application/json");
                return;
            }
            if ("/audit-trail".equals(subPath) && "GET".equals(method)) {
                sendJson(exchange, 200, JsonUtil.toJson(service.getAuditTrail(ctx)), "application/json");
                return;
            }

            sendProblem(exchange, 404, "HRM06_NOT_FOUND", "Not Found", "Endpoint not found: " + subPath, fullPath, corrId);
        } catch (ProblemJson.ApiException ex) {
            sendProblem(exchange, ex.getStatus(), ex.getCode(), ex.getTitle(), SecurityMasker.mask(ex.getMessage()), fullPath, corrId);
        } catch (IllegalArgumentException ex) {
            sendProblem(exchange, 400, "HRM06_BAD_REQUEST", "Bad Request", SecurityMasker.mask(ex.getMessage()), fullPath, corrId);
        } catch (Exception ex) {
            logger.error("HRM-06 internal error [corr={}, path={}]: {}", corrId, subPath, SecurityMasker.mask(ex.getMessage()));
            sendProblem(exchange, 500, "HRM06_INTERNAL_ERROR", "Internal Server Error", "Unexpected internal error.", fullPath, corrId);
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
        Map<String, String> m = new LinkedHashMap<String, String>();
        if (raw == null || raw.isEmpty()) return m;
        for (String pair : raw.split("&")) {
            int eq = pair.indexOf('=');
            if (eq > 0) m.put(pair.substring(0, eq), pair.substring(eq + 1));
        }
        return m;
    }
}
