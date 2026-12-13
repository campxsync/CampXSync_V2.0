package com.campx.hrm.payroll.controller;

import com.campx.hrm.payroll.persistence.Hrm05Database;
import com.campx.hrm.payroll.security.Hrm05SecurityContext;
import com.campx.hrm.payroll.security.SecurityMasker;
import com.campx.hrm.payroll.service.Hrm05DomainService;
import com.campx.hrm.payroll.util.JsonUtil;
import com.campx.hrm.payroll.util.ProblemJson;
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
import java.util.concurrent.atomic.AtomicLong;

/**
 * HTTP controller for HRM-05 Payroll Fixation Service (:8119, /api/v1/hrm/05/*).
 */
public class Hrm05Controller {

    private static final CampXLogger logger = CampXLoggerFactory.getLogger(Hrm05Controller.class);
    private static final String PREFIX = "/api/v1/hrm/05";

    private final Hrm05DomainService service;
    private final Hrm05Database db;
    private final AtomicLong requestCount = new AtomicLong(0);

    public Hrm05Controller(Hrm05DomainService service, Hrm05Database db) {
        this.service = service;
        this.db = db;
    }

    public void handleHealth(HttpExchange exchange) throws IOException {
        boolean healthy = db.isHealthy();
        Map<String, Object> body = new LinkedHashMap<String, Object>();
        body.put("service", "hrm-05-payroll-fixation-service");
        body.put("status", healthy ? "UP" : "DOWN");
        body.put("port", Integer.valueOf(8119));
        sendJson(exchange, healthy ? 200 : 503, JsonUtil.toJson(body), "application/json");
    }

    public void handleReady(HttpExchange exchange) throws IOException {
        handleHealth(exchange);
    }

    public void handleMetrics(HttpExchange exchange) throws IOException {
        Map<String, Object> body = new LinkedHashMap<String, Object>();
        body.put("service", "hrm-05-payroll-fixation-service");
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

            Hrm05SecurityContext ctx = Hrm05SecurityContext.authenticate(exchange, bodyBytes);
            corrId = ctx.getCorrelationId();
            Map<String, Object> body = bodyBytes.length > 0
                    ? JsonUtil.parseObject(new String(bodyBytes, StandardCharsets.UTF_8))
                    : new LinkedHashMap<String, Object>();
            String idemKey = exchange.getRequestHeaders().getFirst("Idempotency-Key");

            // 1. Pay Components (US-007, US-008, US-011)
            if ("/pay-components".equals(subPath)) {
                if ("GET".equals(method)) { sendJson(exchange, 200, JsonUtil.toJson(service.listPayComponents(ctx)), "application/json"); return; }
                if ("POST".equals(method) || "PUT".equals(method)) { sendJson(exchange, 201, JsonUtil.toJson(service.createPayComponent(ctx, body)), "application/json"); return; }
                if ("DELETE".equals(method)) { sendProblem(exchange, 405, "HRM05_HARD_DELETE_FORBIDDEN", "Method Not Allowed", "Hard DELETE of pay components is prohibited; use PATCH deactivation.", fullPath, corrId); return; }
            }
            if (subPath.startsWith("/pay-components/") && "PATCH".equals(method)) {
                UUID id = UUID.fromString(subPath.substring("/pay-components/".length()));
                sendJson(exchange, 200, JsonUtil.toJson(service.deactivatePayComponent(ctx, id)), "application/json");
                return;
            }

            // 2. Pay Grades & Templates (US-009, US-010, US-011)
            if ("/pay-grades".equals(subPath)) {
                if ("GET".equals(method)) { sendJson(exchange, 200, JsonUtil.toJson(service.listPayGrades(ctx)), "application/json"); return; }
                if ("POST".equals(method) || "PUT".equals(method)) { sendJson(exchange, 201, JsonUtil.toJson(service.createPayGrade(ctx, body)), "application/json"); return; }
            }
            if (subPath.startsWith("/pay-grades/") && subPath.endsWith("/template") && ("POST".equals(method) || "PUT".equals(method))) {
                UUID gradeId = UUID.fromString(subPath.substring("/pay-grades/".length(), subPath.length() - "/template".length()));
                sendJson(exchange, 200, JsonUtil.toJson(service.attachGradeTemplate(ctx, gradeId, body)), "application/json");
                return;
            }

            // 3. Statutory Slabs & Increment Policies & Tax Windows (US-013, US-014, US-032)
            if ("/statutory-slabs".equals(subPath)) {
                if ("GET".equals(method)) { sendJson(exchange, 200, JsonUtil.toJson(service.listStatutorySlabs(ctx)), "application/json"); return; }
                if ("POST".equals(method)) { sendJson(exchange, 201, JsonUtil.toJson(service.createStatutorySlab(ctx, body)), "application/json"); return; }
            }
            if ("/increment-policies".equals(subPath) && "POST".equals(method)) {
                sendJson(exchange, 201, JsonUtil.toJson(service.createIncrementPolicy(ctx, body)), "application/json");
                return;
            }
            if ("/tax-declaration-windows".equals(subPath) && "POST".equals(method)) {
                sendJson(exchange, 201, JsonUtil.toJson(service.createTaxWindow(ctx, body)), "application/json");
                return;
            }

            // 4. Fixations Lifecycle (US-015..029, Bulk, Exception Approval, Stage-1 Reject)
            if ("/fixations/preview".equals(subPath) && "POST".equals(method)) {
                sendJson(exchange, 200, JsonUtil.toJson(service.previewFixation(ctx, body)), "application/json");
                return;
            }
            if ("/fixations/bulk-draft".equals(subPath) && "POST".equals(method)) {
                sendJson(exchange, 201, JsonUtil.toJson(service.bulkDraftFixations(ctx, body)), "application/json");
                return;
            }
            if ("/fixations/opening-balance-import".equals(subPath) && "POST".equals(method)) {
                sendJson(exchange, 201, JsonUtil.toJson(service.importOpeningBalances(ctx, body)), "application/json");
                return;
            }
            if ("/fixations/bulk-review".equals(subPath) && "POST".equals(method)) {
                sendJson(exchange, 200, JsonUtil.toJson(service.bulkReviewFixations(ctx, body)), "application/json");
                return;
            }
            if ("/fixations/bulk-approve".equals(subPath) && "POST".equals(method)) {
                sendJson(exchange, 200, JsonUtil.toJson(service.bulkApproveFixations(ctx, body)), "application/json");
                return;
            }
            if ("/fixations".equals(subPath)) {
                if ("GET".equals(method)) { sendJson(exchange, 200, JsonUtil.toJson(service.listFixations(ctx, qp.get("status"))), "application/json"); return; }
                if ("POST".equals(method)) { sendJson(exchange, 201, JsonUtil.toJson(service.draftFixation(ctx, body)), "application/json"); return; }
            }
            if (subPath.startsWith("/fixations/")) {
                String rest = subPath.substring("/fixations/".length());
                String[] parts = rest.split("/", 2);
                UUID fixId = UUID.fromString(parts[0]);
                if (parts.length == 1 && "PUT".equals(method)) {
                    String ifMatch = exchange.getRequestHeaders().getFirst("If-Match");
                    Integer ver = ifMatch != null ? Integer.valueOf(Integer.parseInt(ifMatch.replace("\"", "").trim())) : JsonUtil.integer(body, "version");
                    sendJson(exchange, 200, JsonUtil.toJson(service.editFixation(ctx, fixId, ver, body)), "application/json");
                    return;
                }
                if (parts.length == 2 && "POST".equals(method)) {
                    String action = parts[1];
                    if ("submit".equals(action)) { sendJson(exchange, 200, JsonUtil.toJson(service.submitFixation(ctx, fixId, Boolean.TRUE.equals(JsonUtil.bool(body, "subjectIsHrManager")))), "application/json"); return; }
                    if ("exception-approve".equals(action)) { sendJson(exchange, 200, JsonUtil.toJson(service.approveException(ctx, fixId)), "application/json"); return; }
                    if ("exception-reject".equals(action)) { sendJson(exchange, 200, JsonUtil.toJson(service.rejectException(ctx, fixId, body)), "application/json"); return; }
                    if ("hr-review".equals(action)) { sendJson(exchange, 200, JsonUtil.toJson(service.hrReviewFixation(ctx, fixId)), "application/json"); return; }
                    if ("hr-review/reject".equals(action)) { sendJson(exchange, 200, JsonUtil.toJson(service.hrRejectFixation(ctx, fixId, body)), "application/json"); return; }
                    if ("approve".equals(action)) { sendJson(exchange, 200, JsonUtil.toJson(service.approveFixation(ctx, fixId, idemKey)), "application/json"); return; }
                    if ("board-approve".equals(action)) { sendJson(exchange, 200, JsonUtil.toJson(service.recordBoardApproval(ctx, fixId, body)), "application/json"); return; }
                    if ("reject".equals(action)) { sendJson(exchange, 200, JsonUtil.toJson(service.rejectFixation(ctx, fixId, body)), "application/json"); return; }
                    if ("withdraw".equals(action)) { sendJson(exchange, 200, JsonUtil.toJson(service.withdrawFixation(ctx, fixId)), "application/json"); return; }
                    if ("reverse".equals(action)) { sendJson(exchange, 200, JsonUtil.toJson(service.reverseFixation(ctx, fixId, body)), "application/json"); return; }
                }
            }

            // 5. Delegations, Adjustments, Salary Hold
            if ("/delegations".equals(subPath) && "POST".equals(method)) {
                sendJson(exchange, 201, JsonUtil.toJson(service.createDelegation(ctx, body)), "application/json");
                return;
            }
            if ("/adjustments".equals(subPath) && "POST".equals(method)) {
                sendJson(exchange, 201, JsonUtil.toJson(service.createAdjustment(ctx, body)), "application/json");
                return;
            }
            if (subPath.startsWith("/adjustments/") && subPath.endsWith("/approve") && "POST".equals(method)) {
                UUID adjId = UUID.fromString(subPath.substring("/adjustments/".length(), subPath.length() - "/approve".length()));
                sendJson(exchange, 200, JsonUtil.toJson(service.approveAdjustment(ctx, adjId)), "application/json");
                return;
            }
            if ("/salary-holds".equals(subPath) && "POST".equals(method)) {
                sendJson(exchange, 200, JsonUtil.toJson(service.setSalaryHold(ctx, body)), "application/json");
                return;
            }

            // 6. Employee History & Statutory Profiles
            if (subPath.startsWith("/employees/")) {
                String rest = subPath.substring("/employees/".length());
                String[] parts = rest.split("/", 2);
                UUID empId = UUID.fromString(parts[0]);
                if (parts.length == 2) {
                    if ("fixations".equals(parts[1]) && "GET".equals(method)) {
                        LocalDate asOf = qp.containsKey("asOfDate") ? LocalDate.parse(qp.get("asOfDate")) : LocalDate.now();
                        sendJson(exchange, 200, JsonUtil.toJson(service.getEmployeeFixations(ctx, empId, asOf)), "application/json");
                        return;
                    }
                    if ("statutory-profiles".equals(parts[1]) && "POST".equals(method)) {
                        sendJson(exchange, 201, JsonUtil.toJson(service.createStatutoryProfile(ctx, empId, body)), "application/json");
                        return;
                    }
                    if ("statutory-profiles/unmask".equals(parts[1]) && "POST".equals(method)) {
                        sendJson(exchange, 200, JsonUtil.toJson(service.unmaskStatutoryProfile(ctx, empId, body)), "application/json");
                        return;
                    }
                }
            }

            // 7. Tax Verification
            if (subPath.startsWith("/tax-declarations/") && "POST".equals(method)) {
                String rest = subPath.substring("/tax-declarations/".length());
                String[] parts = rest.split("/", 2);
                UUID declId = UUID.fromString(parts[0]);
                if (parts.length == 2 && ("verify".equals(parts[1]) || "reject".equals(parts[1]))) {
                    sendJson(exchange, 200, JsonUtil.toJson(service.verifyTaxDeclaration(ctx, declId, "verify".equals(parts[1]), body)), "application/json");
                    return;
                }
            }

            // 8. Monthly & Supplementary Batches & Exclusions (US-041..042, Part B #9)
            if ("/batches/exclusions".equals(subPath)) {
                if ("GET".equals(method)) { sendJson(exchange, 200, JsonUtil.toJson(service.listSealExclusions(ctx, qp.get("payPeriod"))), "application/json"); return; }
                if ("POST".equals(method)) { sendJson(exchange, 201, JsonUtil.toJson(service.createSealExclusion(ctx, body)), "application/json"); return; }
            }
            if (subPath.startsWith("/batches/exclusions/") && subPath.endsWith("/approve") && "POST".equals(method)) {
                UUID exId = UUID.fromString(subPath.substring("/batches/exclusions/".length(), subPath.length() - "/approve".length()));
                sendJson(exchange, 200, JsonUtil.toJson(service.approveSealExclusion(ctx, exId)), "application/json");
                return;
            }
            if ("/batches".equals(subPath)) {
                if ("GET".equals(method)) { sendJson(exchange, 200, JsonUtil.toJson(service.listBatches(ctx)), "application/json"); return; }
                if ("POST".equals(method)) { sendJson(exchange, 201, JsonUtil.toJson(service.createBatch(ctx, body)), "application/json"); return; }
            }
            if (subPath.startsWith("/batches/") && subPath.endsWith("/readiness") && "GET".equals(method)) {
                UUID batchId = UUID.fromString(subPath.substring("/batches/".length(), subPath.length() - "/readiness".length()));
                sendJson(exchange, 200, JsonUtil.toJson(service.getBatchReadiness(ctx, batchId)), "application/json");
                return;
            }
            if (subPath.startsWith("/batches/") && "POST".equals(method)) {
                String rest = subPath.substring("/batches/".length());
                String[] parts = rest.split("/", 2);
                UUID batchId = UUID.fromString(parts[0]);
                if (parts.length == 2 && "seal".equals(parts[1])) {
                    sendJson(exchange, 200, JsonUtil.toJson(service.sealBatch(ctx, batchId, idemKey)), "application/json");
                    return;
                }
                if (parts.length == 2 && "reopen".equals(parts[1])) {
                    sendJson(exchange, 200, JsonUtil.toJson(service.reopenBatch(ctx, batchId, body)), "application/json");
                    return;
                }
            }

            // 8b. Upstream Read-Only Sync (US-035..037)
            if ("/integrations/upstream/sync".equals(subPath) && "POST".equals(method)) {
                sendJson(exchange, 200, JsonUtil.toJson(service.syncUpstreamInputs(ctx, body)), "application/json");
                return;
            }
            // 8c. HRM-06 Day-1 Onboarding Offer Intake (G1-5: CTC-band & consolidated_pay contract offers)
            if ("/integrations/onboarding-intake".equals(subPath) && "POST".equals(method)) {
                sendJson(exchange, 201, JsonUtil.toJson(service.intakeOnboardingOffer(ctx, body, idemKey)), "application/json");
                return;
            }
            // 8d. HRM-07 Exit Management thin additive intake hooks (provisional exit hold, final FnF intake, late-dues addendum)
            if ("/integrations/hrm07/provisional-exit".equals(subPath) && "POST".equals(method)) {
                sendJson(exchange, 200, JsonUtil.toJson(service.intakeHrm07ProvisionalExit(ctx, body, idemKey)), "application/json");
                return;
            }
            if ("/integrations/hrm07/final-fnf-intake".equals(subPath) && "POST".equals(method)) {
                sendJson(exchange, 200, JsonUtil.toJson(service.intakeHrm07FinalFnf(ctx, body, idemKey)), "application/json");
                return;
            }
            if ("/integrations/hrm07/post-closure-addendum".equals(subPath) && "POST".equals(method)) {
                sendJson(exchange, 200, JsonUtil.toJson(service.intakeHrm07PostClosureAddendum(ctx, body, idemKey)), "application/json");
                return;
            }

            // 9. FIN-06 & HRM-08 Integrations (US-043..045)
            if (subPath.startsWith("/integrations/fin06/batches/") && "GET".equals(method)) {
                String payPeriod = subPath.substring("/integrations/fin06/batches/".length());
                UUID campusId = qp.containsKey("campusId") ? UUID.fromString(qp.get("campusId")) : null;
                int page = qp.containsKey("page") ? Integer.parseInt(qp.get("page")) : 0;
                int size = qp.containsKey("size") ? Integer.parseInt(qp.get("size")) : 100;
                sendJson(exchange, 200, JsonUtil.toJson(service.getFin06PaginatedBatch(ctx, payPeriod, campusId, qp.get("batchType"), page, size)), "application/json");
                return;
            }
            if (subPath.startsWith("/integrations/fin06/batches/") && subPath.endsWith("/ack") && "POST".equals(method)) {
                UUID batchId = UUID.fromString(subPath.substring("/integrations/fin06/batches/".length(), subPath.length() - "/ack".length()));
                sendJson(exchange, 200, JsonUtil.toJson(service.postFin06Ack(ctx, batchId, idemKey, body)), "application/json");
                return;
            }
            if ("/integrations/analytics/compensation-summary".equals(subPath) && "GET".equals(method)) {
                sendJson(exchange, 200, JsonUtil.toJson(service.getAnalyticsSummary(ctx)), "application/json");
                return;
            }

            // 10. Employee Self-Service (/my/* — incl. R04/R08 own record ONLY per HRM05-OD-09)
            if (("/my/fixation".equals(subPath) || "/my/fixations".equals(subPath)) && "GET".equals(method)) {
                sendJson(exchange, 200, JsonUtil.toJson(service.getMyFixations(ctx)), "application/json");
                return;
            }
            if ("/my/tax-declarations".equals(subPath) && "POST".equals(method)) {
                sendJson(exchange, 201, JsonUtil.toJson(service.submitMyTaxDeclaration(ctx, body)), "application/json");
                return;
            }

            // 11. Auditor Read-Only Trail & Scoped Amount Unmask (US-054, HRM05-OD-10, Part B #10)
            if ("/audit-trail".equals(subPath) && "GET".equals(method)) {
                sendJson(exchange, 200, JsonUtil.toJson(service.getAuditTrail(ctx)), "application/json");
                return;
            }
            if ("/audit-trail/unmask-amounts".equals(subPath) && "POST".equals(method)) {
                UUID fixId = UUID.fromString(JsonUtil.str(body, "fixationId"));
                sendJson(exchange, 200, JsonUtil.toJson(service.unmaskAuditAmounts(ctx, fixId, body)), "application/json");
                return;
            }

            sendProblem(exchange, 404, "HRM05_NOT_FOUND", "Not Found", "Endpoint not found: " + subPath, fullPath, corrId);
        } catch (ProblemJson.ApiException ex) {
            sendProblem(exchange, ex.getStatus(), ex.getCode(), ex.getTitle(), SecurityMasker.mask(ex.getMessage()), fullPath, corrId);
        } catch (IllegalArgumentException ex) {
            sendProblem(exchange, 400, "HRM05_BAD_REQUEST", "Bad Request", SecurityMasker.mask(ex.getMessage()), fullPath, corrId);
        } catch (Exception ex) {
            logger.error("HRM-05 internal error [corr={}, path={}]: {}", corrId, subPath, SecurityMasker.mask(ex.getMessage()));
            sendProblem(exchange, 500, "HRM05_INTERNAL_ERROR", "Internal Server Error", "Unexpected internal error.", fullPath, corrId);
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
