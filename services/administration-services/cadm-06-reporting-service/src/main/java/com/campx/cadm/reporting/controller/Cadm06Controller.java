package com.campx.cadm.reporting.controller;

import com.campx.cadm.reporting.audit.DurableAuditWriter;
import com.campx.cadm.reporting.security.Cadm06PermissionDeniedException;
import com.campx.cadm.reporting.security.Cadm06SafeErrors;
import com.campx.cadm.reporting.security.CollegeScopeGuard;
import com.campx.cadm.reporting.security.GatewayHmacVerifier;
import com.campx.cadm.reporting.service.Cadm06DomainService;
import com.campx.cadm.reporting.util.SimpleJsonWriter;
import com.campx.logger.CampXLogger;
import com.campx.logger.CampXLoggerFactory;
import com.campx.logger.context.LogContext;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

public class Cadm06Controller implements HttpHandler {

    private static final CampXLogger logger = CampXLoggerFactory.getLogger(Cadm06Controller.class);

    private final Cadm06DomainService service;
    private final GatewayHmacVerifier hmacVerifier;

    public Cadm06Controller(Cadm06DomainService service) {
        this(service, new GatewayHmacVerifier());
    }

    public Cadm06Controller(Cadm06DomainService service, GatewayHmacVerifier hmacVerifier) {
        this.service = service;
        this.hmacVerifier = hmacVerifier;
    }

    @Override
    public void handle(HttpExchange exchange) throws IOException {
        String method = exchange.getRequestMethod();
        String path = exchange.getRequestURI().getPath();
        String traceId = header(exchange, "X-Correlation-Id");
        if (traceId == null || traceId.trim().isEmpty()) {
            traceId = UUID.randomUUID().toString();
        }
        LogContext.put(LogContext.KEY_SERVICE, "CADM-06");
        LogContext.put(LogContext.KEY_TRACE_ID, traceId);

        try {
            if ("OPTIONS".equalsIgnoreCase(method)) {
                sendJson(exchange, 204, "");
                return;
            }
            if ("/health".equals(path) && "GET".equalsIgnoreCase(method)) {
                sendJson(exchange, 200, SimpleJsonWriter.toJson(service.health()));
                return;
            }
            if (path.endsWith("/health") && "GET".equalsIgnoreCase(method)) {
                sendJson(exchange, 200, SimpleJsonWriter.toJson(service.health()));
                return;
            }

            byte[] bodyBytes = readAll(exchange.getRequestBody());
            GatewayHmacVerifier.VerificationResult auth = hmacVerifier.verify(exchange, method, path, bodyBytes);
            if (!auth.isSuccess()) {
                sendSafeError(exchange, auth.getStatus(), auth.getErrorCode(), auth.getMessage(), method, path, traceId);
                return;
            }

            String clientCollege = queryParam(exchange, "collegeId");
            String clientTenant = queryParam(exchange, "tenantId");
            CollegeScopeGuard.Scope scope = CollegeScopeGuard.resolve(
                    auth.getUserId(), auth.getTenantId(), auth.getCollegeId(), auth.getUserRole(),
                    clientCollege, clientTenant);

            if ("GET".equalsIgnoreCase(method) && path.endsWith("/overview")) {
                sendJson(exchange, 200, SimpleJsonWriter.toJson(service.overview(scope)));
                return;
            }
            if ("GET".equalsIgnoreCase(method) && path.endsWith("/available")) {
                sendJson(exchange, 200, SimpleJsonWriter.toJson(service.listAvailableReports(scope)));
                return;
            }
            if ("GET".equalsIgnoreCase(method) && path.endsWith("/synthetic/definition")) {
                sendJson(exchange, 200, SimpleJsonWriter.toJson(service.syntheticDefinition(scope)));
                return;
            }

            sendSafeError(exchange, 404, "CADM06_NOT_FOUND", "Reporting endpoint not found.", method, path, traceId);
        } catch (CollegeScopeGuard.ScopeException ex) {
            sendSafeError(exchange, 403, ex.getErrorCode(), ex.getMessage(), method, path, traceId);
        } catch (Cadm06PermissionDeniedException ex) {
            sendSafeError(exchange, 403, "CADM06_FORBIDDEN", "Permission denied for reporting action.", method, path, traceId);
        } catch (DurableAuditWriter.AuditUnavailableException ex) {
            sendSafeError(exchange, 503, "CADM06_AUDIT_UNAVAILABLE", "Shared audit service is unavailable; action aborted.", method, path, traceId);
        } catch (Exception ex) {
            logger.error("CADM-06 unhandled error method={} path={} traceId={}", method, path, traceId);
            sendSafeError(exchange, 500, "CADM06_INTERNAL", Cadm06SafeErrors.sanitize(ex.getMessage()), method, path, traceId);
        } finally {
            LogContext.clear();
        }
    }

    private void sendSafeError(HttpExchange exchange, int status, String code, String message, String method, String path, String traceId) throws IOException {
        Map<String, Object> err = new LinkedHashMap<String, Object>();
        err.put("error", code);
        err.put("message", Cadm06SafeErrors.sanitize(message));
        err.put("path", path);
        err.put("method", method);
        err.put("traceId", traceId);
        sendJson(exchange, status, SimpleJsonWriter.toJson(err));
    }

    private static void sendJson(HttpExchange exchange, int status, String body) throws IOException {
        byte[] bytes = body == null ? new byte[0] : body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json; charset=UTF-8");
        if (status == 204) {
            exchange.sendResponseHeaders(204, -1);
            return;
        }
        exchange.sendResponseHeaders(status, bytes.length);
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(bytes);
        }
    }

    private static byte[] readAll(InputStream in) throws IOException {
        if (in == null) return new byte[0];
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        int n;
        while ((n = in.read(buf)) >= 0) {
            out.write(buf, 0, n);
        }
        return out.toByteArray();
    }

    private static String header(HttpExchange exchange, String name) {
        return exchange.getRequestHeaders().getFirst(name);
    }

    private static String queryParam(HttpExchange exchange, String key) {
        String rawQuery = exchange.getRequestURI().getRawQuery();
        if (rawQuery == null || rawQuery.isEmpty()) return null;
        for (String pair : rawQuery.split("&")) {
            int idx = pair.indexOf('=');
            String k = idx > 0 ? pair.substring(0, idx) : pair;
            if (key.equals(k)) {
                String v = idx > 0 ? pair.substring(idx + 1) : "";
                try {
                    return URLDecoder.decode(v, "UTF-8");
                } catch (Exception e) {
                    return v;
                }
            }
        }
        return null;
    }
}
