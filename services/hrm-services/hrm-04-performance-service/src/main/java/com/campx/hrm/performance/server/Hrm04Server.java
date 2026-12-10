package com.campx.hrm.performance.server;

import com.campx.hrm.performance.controller.Hrm04Controller;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.util.concurrent.Executors;

/**
 * JDK built-in HttpServer for HRM-04 Performance Management Service on port 8118.
 */
public class Hrm04Server {

    public static final int DEFAULT_PORT = 8118;

    private final HttpServer server;

    public Hrm04Server(Hrm04Controller controller, int port) throws IOException {
        this.server = HttpServer.create(new InetSocketAddress(port), 0);
        this.server.createContext("/health", controller::handleHealth);
        this.server.createContext("/metrics", controller::handleMetrics);
        this.server.createContext("/api/v1/hrm/04", controller::handleApi);
        this.server.setExecutor(Executors.newFixedThreadPool(16));
    }

    public void start() {
        server.start();
    }

    public void stop() {
        server.stop(2);
    }
}
