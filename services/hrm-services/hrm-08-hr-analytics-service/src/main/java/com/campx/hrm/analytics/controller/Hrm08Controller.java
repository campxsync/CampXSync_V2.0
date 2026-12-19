package com.campx.hrm.analytics.controller;

import com.campx.hrm.analytics.integration.Hrm08UpstreamClient;
import com.campx.hrm.analytics.persistence.Hrm08Database;
import com.campx.hrm.analytics.security.Hrm08SecurityContext;
import com.campx.hrm.analytics.security.Hrm08SecurityMasker;
import com.campx.hrm.analytics.service.Hrm08DomainService;
import com.campx.hrm.analytics.service.Hrm08IntegrationService;
import com.campx.hrm.analytics.service.Hrm08WorkflowService;
import com.campx.hrm.analytics.util.JsonUtil;
import com.campx.hrm.analytics.util.ProblemJson;
import com.campx.logger.CampXLogger;
import com.campx.logger.CampXLoggerFactory;
import com.sun.net.httpserver.HttpExchange;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Plain JDK HttpServer controller for HRM-08 (:8122, /api/v1/hrm/08/*).
 * Emits RFC 7807 application/problem+json on all errors (US-004).
 */
public class Hrm08Controller {

    private static final CampXLogger logger = CampXLoggerFactory.getLogger(Hrm08Controller.class);
    private static final String PREFIX = "/api/v1/hrm/08";

    private final Hrm08DomainService service;
    private final Hrm08WorkflowService workflowService;
    private final Hrm08IntegrationService integrationService;
    private final Hrm08Database db;
    private final AtomicLong requestCount = new AtomicLong(0);

    public Hrm08Controller(Hrm08DomainService service, Hrm08Database db) {
        this(service, new Hrm08WorkflowService(db, service.getPrivacyEngine()),
                new Hrm08IntegrationService(db, new Hrm08UpstreamClient(), service.getPrivacyEngine()), db);
    }

    public Hrm08Controller(Hrm08DomainService service, Hrm08WorkflowService workflowService, Hrm08Database db) {
        this(service, workflowService,
                new Hrm08IntegrationService(db, new Hrm08UpstreamClient(), service.getPrivacyEngine()), db);
    }

    public Hrm08Controller(Hrm08DomainService service, Hrm08WorkflowService workflowService,
                           Hrm08IntegrationService integrationService, Hrm08Database db) {
        this.service = service;
        this.workflowService = workflowService;
        this.integrationService = integrationService;
        this.db = db;
    }

    public void handleHealth(HttpExchange exchange) throws IOException {
        Map<String, Object> m = new LinkedHashMap<String, Object>();
        m.put("service", "hrm-08-hr-analytics-service");
        m.put("status", "UP");
        m.put("port", Integer.valueOf(8122));
        sendJson(exchange, 200, JsonUtil.toJson(m), "application/json");
    }

    public void handleReady(HttpExchange exchange) throws IOException {
        boolean healthy = db != null && db.isHealthy();
        Map<String, Object> m = new LinkedHashMap<String, Object>();
        m.put("service", "hrm-08-hr-analytics-service");
        m.put("status", healthy ? "READY" : "NOT_READY");
        m.put("database", healthy ? "UP" : "DOWN");
        sendJson(exchange, healthy ? 200 : 503, JsonUtil.toJson(m), "application/json");
    }

    public void handleMetrics(HttpExchange exchange) throws IOException {
        String body = "# HELP hrm08_http_requests_total Total HRM-08 HTTP requests\n"
                + "# TYPE hrm08_http_requests_total counter\n"
                + "hrm08_http_requests_total " + requestCount.get() + "\n";
        sendJson(exchange, 200, body, "text/plain; version=0.0.4");
    }

    public void handleApi(HttpExchange exchange) throws IOException {
        requestCount.incrementAndGet();
        String method = exchange.getRequestMethod();
        String fullPath = exchange.getRequestURI().getPath();
        String subPath = fullPath.startsWith(PREFIX) ? fullPath.substring(PREFIX.length()) : fullPath;
        if (subPath.endsWith("/") && subPath.length() > 1) {
            subPath = subPath.substring(0, subPath.length() - 1);
        }
        String corrId = exchange.getRequestHeaders().getFirst("X-Correlation-Id");

        try {
            byte[] rawBody = readAllBytes(exchange.getRequestBody());
            Hrm08SecurityContext ctx = Hrm08SecurityContext.authenticate(exchange, rawBody);
            corrId = ctx.getCorrelationId();

            // US-036: Auditor (R28) is strictly read-only across all HRM-08 endpoints (zero writes/exports)
            if (ctx.isAuditor() && !"GET".equals(method)) {
                throw ProblemJson.tierViolation("Auditor (R28) is strictly read-only and denied " + method + " " + subPath + ".");
            }

            Map<String, String> query = parseQuery(exchange.getRequestURI().getRawQuery());
            Map<String, Object> body = rawBody.length > 0
                    ? JsonUtil.parseObject(new String(rawBody, StandardCharsets.UTF_8))
                    : new LinkedHashMap<String, Object>();

            // Policies & directional governance approval (US-008, US-048)
            if ("/policies".equals(subPath) && "GET".equals(method)) {
                sendJson(exchange, 200, JsonUtil.toJson(service.getPolicy(ctx)), "application/json");
                return;
            }
            if ("/policies".equals(subPath) && ("PUT".equals(method) || "PATCH".equals(method))) {
                Map<String, Object> res = service.updatePolicy(ctx, body);
                int code = "PENDING_DUAL_APPROVAL".equals(res.get("status")) ? 202 : 200;
                sendJson(exchange, code, JsonUtil.toJson(res), "application/json");
                return;
            }
            if ("/policies/approve-pending".equals(subPath) && "POST".equals(method)) {
                sendJson(exchange, 200, JsonUtil.toJson(service.approvePendingPolicyChange(ctx, body)), "application/json");
                return;
            }

            // KPI definitions (US-007, US-045)
            if ("/kpis".equals(subPath) && "GET".equals(method)) {
                boolean activeOnly = !"false".equalsIgnoreCase(query.get("activeOnly"));
                sendJson(exchange, 200, JsonUtil.toJson(service.listKpis(ctx, query.get("tier"), activeOnly)), "application/json");
                return;
            }
            if ("/kpis".equals(subPath) && "POST".equals(method)) {
                sendJson(exchange, 201, JsonUtil.toJson(service.createKpiVersion(ctx, body)), "application/json");
                return;
            }

            // Managed Purpose Codes (US-048)
            if ("/purpose-codes".equals(subPath) && "GET".equals(method)) {
                sendJson(exchange, 200, JsonUtil.toJson(service.listPurposeCodes(ctx)), "application/json");
                return;
            }
            if ("/purpose-codes".equals(subPath) && "POST".equals(method)) {
                sendJson(exchange, 201, JsonUtil.toJson(service.createPurposeCode(ctx, body)), "application/json");
                return;
            }

            // Report Definitions & allowlist dual-approval (US-009, US-048)
            if ("/report-definitions".equals(subPath) && "GET".equals(method)) {
                sendJson(exchange, 200, JsonUtil.toJson(service.listReportDefinitions(ctx)), "application/json");
                return;
            }
            if ("/report-definitions".equals(subPath) && ("POST".equals(method) || "PUT".equals(method))) {
                Map<String, Object> res = service.upsertReportDefinition(ctx, body);
                int code = "PENDING_DUAL_APPROVAL".equals(res.get("status")) ? 202 : 200;
                sendJson(exchange, code, JsonUtil.toJson(res), "application/json");
                return;
            }
            if (subPath.startsWith("/report-definitions/") && subPath.endsWith("/approve-pending") && "POST".equals(method)) {
                String reportCode = subPath.substring("/report-definitions/".length(),
                        subPath.length() - "/approve-pending".length());
                sendJson(exchange, 200, JsonUtil.toJson(service.approvePendingReportFieldChange(ctx, reportCode, body)), "application/json");
                return;
            }

            // Keyed-token snapshot/rollup/self-summary ingestion (US-010, US-015)
            if ("/snapshots/ingest".equals(subPath) && "POST".equals(method)) {
                sendJson(exchange, 201, JsonUtil.toJson(service.ingestSnapshotBatch(ctx, body)), "application/json");
                return;
            }

            // Bounded query & dimension validator (US-016)
            if ("/queries/validate".equals(subPath) && "POST".equals(method)) {
                sendJson(exchange, 200, JsonUtil.toJson(service.validateBoundedQuery(ctx, body)), "application/json");
                return;
            }

            // =================================================================
            // Gate G4 Core Workflows (US-017..US-025, US-028, US-049)
            // =================================================================

            // US-018 & US-023: Executive dashboard & breakdowns
            if ("/dashboards/executive".equals(subPath) && "GET".equals(method)) {
                sendJson(exchange, 200, JsonUtil.toJson(workflowService.getExecutiveDashboard(ctx, query)), "application/json");
                return;
            }
            if ("/breakdowns".equals(subPath) && "GET".equals(method)) {
                sendJson(exchange, 200, JsonUtil.toJson(workflowService.getBreakdown(ctx, query)), "application/json");
                return;
            }

            // US-019: HOD (R08) departmental dashboard
            if ("/dashboards/department".equals(subPath) && "GET".equals(method)) {
                sendJson(exchange, 200, JsonUtil.toJson(workflowService.getDepartmentDashboard(ctx, query)), "application/json");
                return;
            }

            // US-020: College Admin (R04) college-scoped A1 readiness
            if ("/dashboards/college-readiness".equals(subPath) && "GET".equals(method)) {
                sendJson(exchange, 200, JsonUtil.toJson(workflowService.getCollegeReadinessDashboard(ctx, query)), "application/json");
                return;
            }

            // US-021: Employee self-summary
            if ("/my/summary".equals(subPath) && "GET".equals(method)) {
                sendJson(exchange, 200, JsonUtil.toJson(workflowService.getMySummary(ctx, query)), "application/json");
                return;
            }

            // US-022: Sensitive A3 dashboards
            if (subPath.startsWith("/dashboards/sensitive/") && "GET".equals(method)) {
                String view = subPath.substring("/dashboards/sensitive/".length());
                sendJson(exchange, 200, JsonUtil.toJson(workflowService.getSensitiveDashboard(ctx, view, query)), "application/json");
                return;
            }

            // US-024: Reproducible statutory compliance packs
            if (subPath.startsWith("/reports/statutory/") && subPath.endsWith("/run") && "POST".equals(method)) {
                String templateCode = subPath.substring("/reports/statutory/".length(),
                        subPath.length() - "/run".length());
                String idemKey = exchange.getRequestHeaders().getFirst("Idempotency-Key");
                sendJson(exchange, 202, JsonUtil.toJson(workflowService.runStatutoryPack(ctx, templateCode, body, idemKey)), "application/json");
                return;
            }

            // US-025: Bounded custom report query builder
            if ("/reports/custom/query".equals(subPath) && "POST".equals(method)) {
                sendJson(exchange, 200, JsonUtil.toJson(workflowService.executeCustomQuery(ctx, body)), "application/json");
                return;
            }

            // US-028 & US-049: Export creation, history, download & dual-approver sign-off
            if ("/exports".equals(subPath) && "POST".equals(method)) {
                String idemKey = exchange.getRequestHeaders().getFirst("Idempotency-Key");
                Map<String, Object> res = workflowService.createExportJob(ctx, body, idemKey);
                int code = "PENDING_APPROVAL".equals(res.get("status")) ? 202 : 201;
                sendJson(exchange, code, JsonUtil.toJson(res), "application/json");
                return;
            }
            if ("/exports".equals(subPath) && "GET".equals(method)) {
                sendJson(exchange, 200, JsonUtil.toJson(workflowService.listExportJobs(ctx, query)), "application/json");
                return;
            }
            if (subPath.startsWith("/exports/") && subPath.endsWith("/download") && "GET".equals(method)) {
                String exportId = subPath.substring("/exports/".length(), subPath.length() - "/download".length());
                String reason = query.get("breakGlassReason");
                if (reason == null || reason.trim().isEmpty()) {
                    reason = exchange.getRequestHeaders().getFirst("X-Break-Glass-Reason");
                }
                sendJson(exchange, 200, JsonUtil.toJson(workflowService.downloadExportJob(ctx, exportId, reason)), "application/json");
                return;
            }
            if (subPath.startsWith("/exports/") && subPath.endsWith("/approve") && "POST".equals(method)) {
                String exportId = subPath.substring("/exports/".length(), subPath.length() - "/approve".length());
                sendJson(exchange, 200, JsonUtil.toJson(workflowService.approveExportJob(ctx, exportId, body)), "application/json");
                return;
            }

            // =================================================================
            // Gate G5 Integrations (US-011..014, US-027, US-029..031, US-046..047)
            // =================================================================

            // US-014, US-047: Live R27 sync refresh & run history
            if ("/sync/refresh".equals(subPath) && "POST".equals(method)) {
                String idemKey = exchange.getRequestHeaders().getFirst("Idempotency-Key");
                sendJson(exchange, 200, JsonUtil.toJson(integrationService.triggerSyncRefresh(ctx, body, idemKey)), "application/json");
                return;
            }
            if ("/sync/runs".equals(subPath) && "GET".equals(method)) {
                sendJson(exchange, 200, JsonUtil.toJson(integrationService.listSyncRuns(ctx)), "application/json");
                return;
            }

            // US-046: Historical backfill with as-of department attribution
            if ("/sync/backfill".equals(subPath) && "POST".equals(method)) {
                sendJson(exchange, 200, JsonUtil.toJson(integrationService.triggerHistoricalBackfill(ctx, query, body)), "application/json");
                return;
            }

            // US-027: Link-only recurring scheduled reports
            if ("/schedules".equals(subPath) && "GET".equals(method)) {
                sendJson(exchange, 200, JsonUtil.toJson(integrationService.listSchedules(ctx)), "application/json");
                return;
            }
            if ("/schedules".equals(subPath) && "POST".equals(method)) {
                sendJson(exchange, 201, JsonUtil.toJson(integrationService.createOrUpdateSchedule(ctx, null, body)), "application/json");
                return;
            }
            if (subPath.startsWith("/schedules/") && subPath.endsWith("/run") && "POST".equals(method)) {
                String schedId = subPath.substring("/schedules/".length(), subPath.length() - "/run".length());
                sendJson(exchange, 200, JsonUtil.toJson(integrationService.executeScheduledRun(ctx, schedId, body)), "application/json");
                return;
            }
            if (subPath.startsWith("/schedules/") && "PUT".equals(method)) {
                String schedId = subPath.substring("/schedules/".length());
                sendJson(exchange, 200, JsonUtil.toJson(integrationService.createOrUpdateSchedule(ctx, schedId, body)), "application/json");
                return;
            }
            if (subPath.startsWith("/schedules/") && "DELETE".equals(method)) {
                String schedId = subPath.substring("/schedules/".length());
                sendJson(exchange, 200, JsonUtil.toJson(integrationService.deleteSchedule(ctx, schedId)), "application/json");
                return;
            }

            // US-029: Per-client R27 INTELLIGENCE projections
            if ("/integrations/intelligence/projections".equals(subPath) && "GET".equals(method)) {
                sendJson(exchange, 200, JsonUtil.toJson(integrationService.getIntelligenceProjections(ctx, query)), "application/json");
                return;
            }

            // US-030: Per-client R27 CADM-06 / R04 college-scoped A1 staffing feed
            if ("/integrations/institutional-reporting/staffing-summary".equals(subPath) && "GET".equals(method)) {
                sendJson(exchange, 200, JsonUtil.toJson(integrationService.getInstitutionalReportingStaffingSummary(ctx, query)), "application/json");
                return;
            }

            // US-031: Shared sys.outbox_events per-client R27 relay
            if ("/integrations/outbox/pending".equals(subPath) && "GET".equals(method)) {
                int lim = query.get("limit") != null ? Integer.parseInt(query.get("limit")) : 50;
                sendJson(exchange, 200, JsonUtil.toJson(integrationService.pollOutboxPending(ctx, lim)), "application/json");
                return;
            }
            if (subPath.startsWith("/integrations/outbox/") && subPath.endsWith("/ack") && "POST".equals(method)) {
                String evtId = subPath.substring("/integrations/outbox/".length(), subPath.length() - "/ack".length());
                sendJson(exchange, 200, JsonUtil.toJson(integrationService.ackOutboxEvent(ctx, evtId)), "application/json");
                return;
            }

            // Gate G6: US-036 Auditor (R28) & HR Manager (R17) read-only compliance audit trail
            if ("/audit-trail".equals(subPath) && "GET".equals(method)) {
                sendJson(exchange, 200, JsonUtil.toJson(integrationService.getAuditTrail(ctx, query)), "application/json");
                return;
            }

            sendProblem(exchange, 404, "HRM08_NOT_FOUND", "Not Found",
                    "No HRM-08 endpoint matches " + method + " " + fullPath, fullPath, corrId);
        } catch (ProblemJson.ApiException ex) {
            sendProblem(exchange, ex.getStatus(), ex.getCode(), ex.getTitle(), ex.getMessage(), fullPath, corrId);
        } catch (IllegalArgumentException ex) {
            sendProblem(exchange, 400, "HRM08_BAD_REQUEST", "Bad Request",
                    Hrm08SecurityMasker.maskForLog(ex.getMessage()), fullPath, corrId);
        } catch (SQLException ex) {
            String state = ex.getSQLState();
            if ("42501".equals(state)) {
                sendProblem(exchange, 403, "HRM08_DB_RLS_OR_IMMUTABLE_DENIED", "Forbidden",
                        "Database policy or immutability trigger denied operation.", fullPath, corrId);
            } else {
                logger.error("HRM-08 SQL error [{}]: {}", state, Hrm08SecurityMasker.maskForLog(ex.getMessage()));
                sendProblem(exchange, 500, "HRM08_DB_ERROR", "Internal Server Error",
                        "Database operation failed.", fullPath, corrId);
            }
        } catch (Exception ex) {
            logger.error("HRM-08 unexpected error: {}", Hrm08SecurityMasker.maskForLog(ex.getMessage()));
            sendProblem(exchange, 500, "HRM08_INTERNAL_ERROR", "Internal Server Error",
                    "Unexpected error processing HRM-08 request.", fullPath, corrId);
        }
    }

    private void sendProblem(HttpExchange exchange, int status, String code, String title,
                             String detail, String instance, String corrId) throws IOException {
        String json = ProblemJson.serialize(status, code, title, detail, instance, corrId);
        sendJson(exchange, status, json, "application/problem+json");
    }

    private void sendJson(HttpExchange exchange, int status, String payload, String contentType) throws IOException {
        byte[] bytes = payload.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", contentType + "; charset=utf-8");
        exchange.sendResponseHeaders(status, bytes.length);
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(bytes);
        }
    }

    private static final int MAX_REQUEST_BODY_BYTES = 1024 * 1024; // 1 MB cap

    private static byte[] readAllBytes(InputStream is) throws IOException {
        if (is == null) return new byte[0];
        try (InputStream in = is) {
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int total = 0;
            int n;
            while ((n = in.read(buf)) >= 0) {
                total += n;
                if (total > MAX_REQUEST_BODY_BYTES) {
                    throw new ProblemJson.ApiException(413, "HRM08_PAYLOAD_TOO_LARGE", "Payload Too Large",
                            "Request body exceeds maximum allowed size of 1 MB.");
                }
                baos.write(buf, 0, n);
            }
            return baos.toByteArray();
        }
    }

    private static Map<String, String> parseQuery(String rawQuery) {
        Map<String, String> map = new LinkedHashMap<String, String>();
        if (rawQuery == null || rawQuery.isEmpty()) return map;
        for (String pair : rawQuery.split("&")) {
            int idx = pair.indexOf('=');
            try {
                if (idx > 0) {
                    map.put(URLDecoder.decode(pair.substring(0, idx), "UTF-8"),
                            URLDecoder.decode(pair.substring(idx + 1), "UTF-8"));
                } else {
                    map.put(URLDecoder.decode(pair, "UTF-8"), "");
                }
            } catch (Exception ignored) {}
        }
        return map;
    }
}
