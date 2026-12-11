package com.campx.hrm.payroll.server;

import com.campx.hrm.payroll.controller.Hrm05Controller;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.util.concurrent.Executors;

/**
 * Plain JDK HttpServer for HRM-05 Payroll Fixation Service on port 8119 (zero Spring Boot).
 */
public class Hrm05Server {

    public static final int DEFAULT_PORT = 8119;

    private final HttpServer server;

    public Hrm05Server(Hrm05Controller controller, int port) throws IOException {
        this.server = HttpServer.create(new InetSocketAddress(port), 0);
        this.server.createContext("/health", controller::handleHealth);
        this.server.createContext("/ready", controller::handleReady);
        this.server.createContext("/metrics", controller::handleMetrics);
        this.server.createContext("/api/v1/hrm/05", controller::handleApi);
        this.server.setExecutor(Executors.newFixedThreadPool(16));
    }

    public void start() {
        server.start();
    }

    public void stop() {
        server.stop(2);
    }
}
