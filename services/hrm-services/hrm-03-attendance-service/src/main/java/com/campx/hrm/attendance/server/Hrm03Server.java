package com.campx.hrm.attendance.server;

import com.campx.hrm.attendance.controller.Hrm03Controller;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.util.concurrent.Executors;

/**
 * JDK built-in HttpServer for HRM-03 Attendance Management Service on port 8117.
 */
public class Hrm03Server {

    public static final int DEFAULT_PORT = 8117;

    private final HttpServer server;

    public Hrm03Server(Hrm03Controller controller, int port) throws IOException {
        this.server = HttpServer.create(new InetSocketAddress(port), 0);
        this.server.createContext("/health", controller::handleHealth);
        this.server.createContext("/metrics", controller::handleMetrics);
        this.server.createContext("/api/v1/hrm/03", controller::handleApi);
        this.server.setExecutor(Executors.newFixedThreadPool(16));
    }

    public void start() {
        server.start();
    }

    public void stop() {
        server.stop(2);
    }
}
