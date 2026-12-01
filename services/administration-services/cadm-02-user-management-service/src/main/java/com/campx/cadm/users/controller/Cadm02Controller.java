package com.campx.cadm.users.controller;

import com.campx.cadm.users.security.GatewayHmacVerifier;
import com.campx.cadm.users.service.Cadm02DomainService;
import com.campx.logger.CampXLogger;
import com.campx.logger.CampXLoggerFactory;
import com.campx.logger.context.LogContext;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.UUID;

/**
 * CADM-02 HTTP controller. Gateway HMAC required when internal auth is enabled.
 */
public class Cadm02Controller implements HttpHandler {
    private static final CampXLogger logger = CampXLoggerFactory.getLogger(Cadm02Controller.class);
    private final Cadm02DomainService service;
    private final GatewayHmacVerifier hmacVerifier = new GatewayHmacVerifier();

    public Cadm02Controller(Cadm02DomainService service) {
        this.service = service == null ? new Cadm02DomainService() : service;
    }

    @Override
    public void handle(HttpExchange exchange) throws IOException {
        String method = exchange.getRequestMethod();
        String path = exchange.getRequestURI().getPath();
        if ("GET".equalsIgnoreCase(method) && (path.endsWith("/health") || "/health".equals(path))) {
            sendJson(exchange, 200, toJson(service.health()));
            return;
        }

        byte[] bodyBytes = readAll(exchange.getRequestBody());
        GatewayHmacVerifier.VerificationResult auth = hmacVerifier.verify(exchange, method, path, bodyBytes);
        if (!auth.isSuccess()) {
            sendSafeError(exchange, auth.getStatus(), auth.getErrorCode(),
                    "You are not authorized for this action.", path, auth.getMessage());
            return;
        }
        String traceId = header(exchange, "X-Trace-Id");
        if (traceId == null || traceId.trim().isEmpty()) traceId = UUID.randomUUID().toString();
        LogContext.put(LogContext.KEY_SERVICE, "CADM-02");
        LogContext.put(LogContext.KEY_TRACE_ID, traceId);
        try {
            if ("GET".equalsIgnoreCase(method) && path.endsWith("/overview")) {
                sendJson(exchange, 200, toJson(service.overview()));
                return;
            }
            if ("GET".equalsIgnoreCase(method) && path.endsWith("/users")) {
                sendJson(exchange, 200, toJson(service.listUsers()));
                return;
            }
            if ("GET".equalsIgnoreCase(method) && path.endsWith("/history")) {
                sendJson(exchange, 200, toJson(service.history()));
                return;
            }
            sendSafeError(exchange, 404, "CADM02_NOT_FOUND",
                    "That page or action could not be found.", path, "route not found");
        } catch (Exception ex) {
            logger.error("CADM-02 unexpected error path={} trace={}", path, traceId, ex);
            sendSafeError(exchange, 503, "CADM02_SERVICE_UNAVAILABLE",
                    "User administration is temporarily unavailable. Try again shortly.",
                    path, ex.getMessage());
        } finally {
            LogContext.clear();
        }
    }

    private static String header(HttpExchange exchange, String name) {
        return exchange.getRequestHeaders().getFirst(name);
    }

    private static byte[] readAll(InputStream in) throws IOException {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        int n;
        while ((n = in.read(buf)) >= 0) {
            if (n > 0) bos.write(buf, 0, n);
        }
        return bos.toByteArray();
    }

    private static void sendSafeError(HttpExchange exchange, int status, String code, String detail,
                                      String path, String serverDetail) throws IOException {
        logger.warn("CADM-02 refused path={} code={} detail={}", path, code, serverDetail);
        String json = "{\"errorCode\":\"" + escape(code) + "\",\"detail\":\"" + escape(detail) + "\"}";
        sendJson(exchange, status, json);
    }

    private static void sendJson(HttpExchange exchange, int status, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
        exchange.sendResponseHeaders(status, bytes.length);
        OutputStream os = exchange.getResponseBody();
        os.write(bytes);
        os.close();
    }

    private static String toJson(Map<String, Object> map) {
        StringBuilder sb = new StringBuilder("{");
        boolean first = true;
        for (Map.Entry<String, Object> e : map.entrySet()) {
            if (!first) sb.append(',');
            first = false;
            sb.append('"').append(escape(e.getKey())).append("\":");
            Object v = e.getValue();
            if (v == null) sb.append("null");
            else if (v instanceof Number || v instanceof Boolean) sb.append(v.toString());
            else if (v instanceof java.util.List) sb.append("[]");
            else sb.append('"').append(escape(String.valueOf(v))).append('"');
        }
        sb.append('}');
        return sb.toString();
    }

    private static String escape(String s) {
        if (s == null) return "";
        return s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n").replace("\r", "\\r");
    }
}
