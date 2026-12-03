package com.campx.cadm.directory.controller;

import com.campx.cadm.directory.adapter.SourceAdapterException;
import com.campx.cadm.directory.security.Cadm04PermissionDeniedException;
import com.campx.cadm.directory.security.Cadm04PermissionMatrix;
import com.campx.cadm.directory.security.Cadm04SafeErrors;
import com.campx.cadm.directory.security.CollegeScopeGuard;
import com.campx.cadm.directory.security.GatewayHmacVerifier;
import com.campx.cadm.directory.service.Cadm04DomainService;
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

            if ("GET".equalsIgnoreCase(method) && path.endsWith("/overview")) {
                service.requireDbPermission(scope, Cadm04PermissionMatrix.DIRECTORY_VIEW);
                sendJson(exchange, 200, SimpleJsonWriter.toJson(service.overview(scope)));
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
        } catch (SourceAdapterException srcEx) {
            sendSafeError(exchange, srcEx.getHttpStatus(), srcEx.getErrorCode(), srcEx.getMessage(), method, path, traceId);
        } catch (Exception ex) {
            logger.error("CADM-04 unhandled error path={} traceId={} msg={}",
                    path, traceId, Cadm04SafeErrors.scrubForLog(ex.getMessage()));
            sendSafeError(exchange, 500, "CADM04_INTERNAL_ERROR",
                    "Directory request could not be completed.", method, path, traceId);
        } finally {
            LogContext.clear();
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
