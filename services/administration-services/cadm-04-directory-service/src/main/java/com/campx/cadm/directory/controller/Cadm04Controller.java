package com.campx.cadm.directory.controller;

import com.campx.cadm.directory.adapter.SourceAdapterException;
import com.campx.cadm.directory.assignment.HodAssignmentException;
import com.campx.cadm.directory.audit.DurableAuditWriter;
import com.campx.cadm.directory.security.Cadm04PermissionDeniedException;
import com.campx.cadm.directory.security.Cadm04PermissionMatrix;
import com.campx.cadm.directory.security.Cadm04RateLimiter;
import com.campx.cadm.directory.security.Cadm04SafeErrors;
import com.campx.cadm.directory.security.CollegeScopeGuard;
import com.campx.cadm.directory.security.GatewayHmacVerifier;
import com.campx.cadm.directory.service.Cadm04DomainService;
import com.campx.cadm.directory.util.Cadm04JsonBody;
import com.campx.cadm.directory.util.SimpleJsonWriter;
import com.campx.logger.CampXLogger;
import com.campx.logger.CampXLoggerFactory;
import com.campx.logger.context.LogContext;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

public class Cadm04Controller implements HttpHandler {

    private static final CampXLogger logger = CampXLoggerFactory.getLogger(Cadm04Controller.class);

    private final Cadm04DomainService service;
    private final GatewayHmacVerifier hmacVerifier;
    private final Cadm04RateLimiter rateLimiter = new Cadm04RateLimiter();

    public Cadm04Controller(Cadm04DomainService service) {
        this(service, new GatewayHmacVerifier());
    }

    public Cadm04Controller(Cadm04DomainService service, GatewayHmacVerifier hmacVerifier) {
        this.service = service;
        this.hmacVerifier = hmacVerifier;
    }

    @Override
    public void handle(HttpExchange exchange) throws IOException {
        String method = exchange.getRequestMethod();
        String path = exchange.getRequestURI().getPath();
        if ("/health".equals(path) && "GET".equalsIgnoreCase(method)) {
            Map<String, Object> health = new LinkedHashMap<String, Object>();
            health.put("status", "UP");
            health.put("service", "cadm-04-directory-service");
            sendJson(exchange, 200, SimpleJsonWriter.toJson(health));
            return;
        }

        byte[] bodyBytes = readBody(exchange);
        String traceId = header(exchange, "X-Trace-Id");
        if (traceId == null || traceId.trim().isEmpty()) {
            traceId = UUID.randomUUID().toString();
        }
        GatewayHmacVerifier.VerificationResult auth = hmacVerifier.verify(exchange, method, path, bodyBytes);
        if (!auth.isSuccess()) {
            sendSafeError(exchange, auth.getStatus(), auth.getErrorCode(),
                    "You are not authorized for this action.", method, path, traceId);
            return;
        }

        LogContext.put(LogContext.KEY_SERVICE, "CADM-04");
        LogContext.put(LogContext.KEY_TRACE_ID, traceId);
        try {
            String clientCollege = queryParam(exchange, "collegeId");
            if (clientCollege == null || clientCollege.trim().isEmpty()) {
                clientCollege = queryParam(exchange, "selectedCollegeId");
            }
            CollegeScopeGuard.Scope scope = service.requireScope(auth, clientCollege);

            // US-026 & US-050: No export, bulk download, or bulk maintenance in V1
            if (path.endsWith("/export") || path.endsWith("/download") || path.endsWith("/print-all")) {
                sendSafeError(exchange, 403, "CADM04_EXPORT_DISABLED",
                        "Directory export and bulk download are disabled in V1.", method, path, traceId);
                return;
            }
            if (path.contains("/bulk") || path.endsWith("/import")) {
                sendSafeError(exchange, 403, "CADM04_BULK_DISABLED",
                        "Bulk directory maintenance is deferred and disabled in V1.", method, path, traceId);
                return;
            }

            // F2: Authoritative HOD→department consumption contract (no CADM04.* catalogue key required;
            // identity + role allowlist + assignment validity gate the response).
            if ("GET".equalsIgnoreCase(method) && path.endsWith("/hod-department-scope")) {
                sendJson(exchange, 200, SimpleJsonWriter.toJson(service.resolveHodDepartmentScope(scope)));
                return;
            }

            if ("GET".equalsIgnoreCase(method) && path.endsWith("/overview")) {
                service.requireDbPermission(scope, Cadm04PermissionMatrix.DIRECTORY_VIEW);
                sendJson(exchange, 200, SimpleJsonWriter.toJson(service.overview(scope)));
                return;
            }

            if ("GET".equalsIgnoreCase(method) && path.endsWith("/students")) {
                service.requireDbPermission(scope, Cadm04PermissionMatrix.DIRECTORY_VIEW);
                if (!rateLimiter.tryAcquire(scope.collegeId, scope.userId)) {
                    service.auditAction(scope, DurableAuditWriter.ACTION_DENIED, scope.collegeId.toString(),
                            "DENIED", "rate_limit_exceeded");
                    sendSafeError(exchange, 429, "CADM04_RATE_LIMITED",
                            "Too many directory searches. Please wait before trying again.", method, path, traceId);
                    return;
                }
                String search = queryParam(exchange, "search");
                String cursor = queryParam(exchange, "cursor");
                Integer limit = parseIntOrNull(queryParam(exchange, "limit"));
                sendJson(exchange, 200, SimpleJsonWriter.toJson(service.searchStudents(scope, search, cursor, limit)));
                return;
            }

            if ("GET".equalsIgnoreCase(method) && path.contains("/students/")) {
                service.requireDbPermission(scope, Cadm04PermissionMatrix.DETAIL_VIEW);
                UUID studentId = extractTrailingUuid(path);
                if (studentId == null) {
                    sendSafeError(exchange, 400, "CADM04_BAD_REQUEST", "Invalid student identifier.", method, path, traceId);
                    return;
                }
                sendJson(exchange, 200, SimpleJsonWriter.toJson(service.getStudentDetail(scope, studentId)));
                return;
            }

            if ("GET".equalsIgnoreCase(method) && path.endsWith("/faculty")) {
                service.requireDbPermission(scope, Cadm04PermissionMatrix.DIRECTORY_VIEW);
                String search = queryParam(exchange, "search");
                Integer limit = parseIntOrNull(queryParam(exchange, "limit"));
                sendJson(exchange, 200, SimpleJsonWriter.toJson(
                        service.searchFaculty(scope, search, limit == null ? 25 : limit.intValue())));
                return;
            }

            if ("GET".equalsIgnoreCase(method) && path.contains("/faculty/")) {
                service.requireDbPermission(scope, Cadm04PermissionMatrix.DETAIL_VIEW);
                UUID empId = extractTrailingUuid(path);
                if (empId == null) {
                    sendSafeError(exchange, 400, "CADM04_BAD_REQUEST", "Invalid faculty identifier.", method, path, traceId);
                    return;
                }
                sendJson(exchange, 200, SimpleJsonWriter.toJson(service.getFacultyDetail(scope, empId)));
                return;
            }

            // --- Slice S3: Findings, Correction Referrals, Account Links, Person History ---
            if ("GET".equalsIgnoreCase(method) && path.endsWith("/findings")) {
                service.requireDbPermission(scope, Cadm04PermissionMatrix.QUALITY_MANAGE);
                sendJson(exchange, 200, SimpleJsonWriter.toJson(service.listFindings(scope, queryParam(exchange, "status"))));
                return;
            }
            if ("POST".equalsIgnoreCase(method) && path.endsWith("/findings")) {
                service.requireDbPermission(scope, Cadm04PermissionMatrix.QUALITY_MANAGE);
                Map<String, String> fields = Cadm04JsonBody.parseStrings(bodyBytes);
                sendJson(exchange, 201, SimpleJsonWriter.toJson(service.createFinding(
                        scope,
                        Cadm04JsonBody.parseUuid(fields, "departmentId"),
                        fields.get("subjectType"),
                        fields.get("subjectRefId"),
                        fields.get("subjectDisplayLabel"),
                        fields.get("findingType"),
                        fields.get("confidence"),
                        fields.get("summary"))));
                return;
            }
            if ("PATCH".equalsIgnoreCase(method) && path.contains("/findings/") && path.endsWith("/status")) {
                service.requireDbPermission(scope, Cadm04PermissionMatrix.QUALITY_MANAGE);
                String[] parts = path.split("/");
                UUID findingId = parts.length >= 2 ? parseUuidOrNull(parts[parts.length - 2]) : null;
                if (findingId == null) {
                    sendSafeError(exchange, 400, "CADM04_BAD_REQUEST", "Invalid finding id.", method, path, traceId);
                    return;
                }
                Map<String, String> fields = Cadm04JsonBody.parseStrings(bodyBytes);
                sendJson(exchange, 200, SimpleJsonWriter.toJson(service.transitionFinding(
                        scope, findingId, fields.get("status"), fields.get("routedTo"), fields.get("dismissReason"))));
                return;
            }
            if ("GET".equalsIgnoreCase(method) && path.endsWith("/corrections")) {
                service.requireDbPermission(scope, Cadm04PermissionMatrix.QUALITY_MANAGE);
                sendJson(exchange, 200, SimpleJsonWriter.toJson(service.listCorrections(scope)));
                return;
            }
            if ("POST".equalsIgnoreCase(method) && path.endsWith("/corrections")) {
                service.requireDbPermission(scope, Cadm04PermissionMatrix.QUALITY_MANAGE);
                Map<String, String> fields = Cadm04JsonBody.parseStrings(bodyBytes);
                sendJson(exchange, 201, SimpleJsonWriter.toJson(service.createCorrectionReferral(
                        scope,
                        Cadm04JsonBody.parseUuid(fields, "departmentId"),
                        fields.get("subjectType"),
                        fields.get("sourceRecordRef"),
                        fields.get("sourceOwner"),
                        fields.get("fieldCategory"),
                        fields.get("reason"),
                        fields.get("evidenceRef"))));
                return;
            }
            if ("GET".equalsIgnoreCase(method) && path.endsWith("/account-links")) {
                service.requireDbPermission(scope, Cadm04PermissionMatrix.LINK_REQUEST);
                sendJson(exchange, 200, SimpleJsonWriter.toJson(service.listAccountLinks(scope)));
                return;
            }
            if ("POST".equalsIgnoreCase(method) && path.endsWith("/account-links")) {
                service.requireDbPermission(scope, Cadm04PermissionMatrix.LINK_REQUEST);
                Map<String, String> fields = Cadm04JsonBody.parseStrings(bodyBytes);
                sendJson(exchange, 201, SimpleJsonWriter.toJson(service.createLinkRequest(
                        scope,
                        Cadm04JsonBody.parseUuid(fields, "departmentId"),
                        fields.get("subjectType"),
                        fields.get("personRecordRef"),
                        fields.get("targetAccountRef"),
                        fields.get("reason"))));
                return;
            }
            if ("PATCH".equalsIgnoreCase(method) && path.contains("/account-links/") && path.endsWith("/review")) {
                service.requireDbPermission(scope, Cadm04PermissionMatrix.LINK_REVIEW);
                String[] parts = path.split("/");
                UUID reqId = parts.length >= 2 ? parseUuidOrNull(parts[parts.length - 2]) : null;
                if (reqId == null) {
                    sendSafeError(exchange, 400, "CADM04_BAD_REQUEST", "Invalid account link request id.", method, path, traceId);
                    return;
                }
                Map<String, String> fields = Cadm04JsonBody.parseStrings(bodyBytes);
                sendJson(exchange, 200, SimpleJsonWriter.toJson(service.reviewLinkRequest(
                        scope, reqId, fields.get("decisionStatus"), fields.get("reviewNote"))));
                return;
            }
            if ("GET".equalsIgnoreCase(method) && path.endsWith("/history")) {
                service.requireDbPermission(scope, Cadm04PermissionMatrix.DIRECTORY_VIEW);
                sendJson(exchange, 200, SimpleJsonWriter.toJson(
                        service.listPersonHistory(scope, queryParam(exchange, "subjectRefId"))));
                return;
            }

            // US-031 / US-032: Master record edits on students or faculty are always refused
            if (("PUT".equalsIgnoreCase(method) || "PATCH".equalsIgnoreCase(method) || "POST".equalsIgnoreCase(method))
                    && (path.contains("/students") || path.contains("/faculty"))) {
                service.auditAction(scope, DurableAuditWriter.ACTION_DENIED, scope.collegeId.toString(),
                        "DENIED", "master_record_edit_refused");
                sendSafeError(exchange, 403, "CADM04_READ_ONLY_MASTER_RECORD",
                        "CADM-04 cannot edit Student Module or HRM-01 master fields. Raise a correction referral instead.",
                        method, path, traceId);
                return;
            }

            sendSafeError(exchange, 404, "CADM04_NOT_FOUND",
                    "The requested directory endpoint was not found.", method, path, traceId);
        } catch (CollegeScopeGuard.ScopeException scopeEx) {
            sendSafeError(exchange, 403, scopeEx.getErrorCode(), scopeEx.getMessage(), method, path, traceId);
        } catch (Cadm04PermissionDeniedException permEx) {
            logger.warn("CADM-04 permission denied path={} key={} traceId={}", path, permEx.getPermissionCode(), traceId);
            sendSafeError(exchange, 403, "CADM04_FORBIDDEN",
                    "You do not have permission for this directory action.", method, path, traceId);
        } catch (DurableAuditWriter.AuditUnavailableException auditEx) {
            sendSafeError(exchange, 503, "CADM04_AUDIT_UNAVAILABLE",
                    "Shared audit is unavailable; audited directory detail reads and mutations are blocked.",
                    method, path, traceId);
        } catch (HodAssignmentException hodEx) {
            sendSafeError(exchange, hodEx.getHttpStatus(), hodEx.getErrorCode(), hodEx.getMessage(), method, path, traceId);
        } catch (SourceAdapterException srcEx) {
            sendSafeError(exchange, srcEx.getHttpStatus(), srcEx.getErrorCode(), srcEx.getMessage(), method, path, traceId);
        } catch (SecurityException secEx) {
            sendSafeError(exchange, 403, "CADM04_SOD_VIOLATION", secEx.getMessage(), method, path, traceId);
        } catch (IllegalArgumentException argEx) {
            sendSafeError(exchange, 400, "CADM04_BAD_REQUEST", argEx.getMessage(), method, path, traceId);
        } catch (IllegalStateException stateEx) {
            sendSafeError(exchange, 409, "CADM04_CONFLICT", stateEx.getMessage(), method, path, traceId);
        } catch (Exception ex) {
            logger.error("CADM-04 unhandled error path={} traceId={} msg={}",
                    path, traceId, Cadm04SafeErrors.scrubForLog(ex.getMessage()));
            sendSafeError(exchange, 500, "CADM04_INTERNAL_ERROR",
                    "Directory request could not be completed.", method, path, traceId);
        } finally {
            LogContext.clear();
        }
    }

    private static UUID parseUuidOrNull(String raw) {
        if (raw == null || raw.trim().isEmpty()) return null;
        try {
            return UUID.fromString(raw.trim());
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static UUID extractTrailingUuid(String path) {
        String[] parts = path.split("/");
        if (parts.length == 0) return null;
        try {
            return UUID.fromString(parts[parts.length - 1]);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static Integer parseIntOrNull(String raw) {
        if (raw == null || raw.trim().isEmpty()) return null;
        try {
            return Integer.valueOf(Integer.parseInt(raw.trim()));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private void sendSafeError(
            HttpExchange exchange,
            int status,
            String errorCode,
            String detail,
            String method,
            String path,
            String traceId) throws IOException {
        Map<String, Object> env = Cadm04SafeErrors.envelope(errorCode, detail, method, path, traceId);
        sendJson(exchange, status, SimpleJsonWriter.toJson(env));
    }

    private static void sendJson(HttpExchange exchange, int status, String json) throws IOException {
        byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
        exchange.sendResponseHeaders(status, bytes.length);
        exchange.getResponseBody().write(bytes);
        exchange.close();
    }

    private static byte[] readBody(HttpExchange exchange) throws IOException {
        InputStream in = exchange.getRequestBody();
        if (in == null) return new byte[0];
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        int n;
        while ((n = in.read(buf)) != -1) {
            out.write(buf, 0, n);
        }
        return out.toByteArray();
    }

    private static String header(HttpExchange exchange, String name) {
        return exchange.getRequestHeaders().getFirst(name);
    }

    private static String queryParam(HttpExchange exchange, String name) {
        String raw = exchange.getRequestURI().getRawQuery();
        if (raw == null || raw.isEmpty()) return null;
        for (String pair : raw.split("&")) {
            int eq = pair.indexOf('=');
            String k = eq > 0 ? pair.substring(0, eq) : pair;
            if (name.equals(k) && eq > 0) {
                try {
                    return URLDecoder.decode(pair.substring(eq + 1), "UTF-8");
                } catch (Exception e) {
                    return pair.substring(eq + 1);
                }
            }
        }
        return null;
    }
}
