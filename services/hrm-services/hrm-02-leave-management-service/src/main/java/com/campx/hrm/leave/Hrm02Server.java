package com.campx.hrm.leave;

import com.campx.hrm.leave.controller.Hrm02Controller;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.util.concurrent.Executors;

/**
 * JDK built-in HttpServer bootstrap for HRM-02 Leave Management Service (port 8116).
 */
public class Hrm02Server {

    public static final int DEFAULT_PORT = 8116;

    private final HttpServer server;
    private final int port;

    public Hrm02Server(final Hrm02Controller controller, int port) throws IOException {
        this.port = port;
        this.server = HttpServer.create(new InetSocketAddress(port), 0);
        this.server.createContext("/health", new HttpHandler() {
            @Override public void handle(HttpExchange exchange) throws IOException { controller.handleHealth(exchange); }
        });
        this.server.createContext("/actuator/health", new HttpHandler() {
            @Override public void handle(HttpExchange exchange) throws IOException { controller.handleHealth(exchange); }
        });
        this.server.createContext("/metrics", new HttpHandler() {
            @Override public void handle(HttpExchange exchange) throws IOException { controller.handleMetrics(exchange); }
        });
        this.server.createContext("/api/v1/hrm/02", new HttpHandler() {
            @Override public void handle(HttpExchange exchange) throws IOException { controller.handleApi(exchange); }
        });
        this.server.setExecutor(Executors.newFixedThreadPool(16));
    }

    public void start() { server.start(); }
    public void stop() { server.stop(0); }
    public int getPort() { return port; }
}
