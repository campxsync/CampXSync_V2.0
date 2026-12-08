package com.campx.hrm.employee.server;

import com.campx.hrm.employee.controller.Hrm01Controller;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.util.concurrent.Executors;

public class Hrm01Server {
    public static final int DEFAULT_PORT = 8115;

    private final Hrm01Controller controller;
    private final int port;
    private HttpServer server;

    public Hrm01Server(Hrm01Controller controller, int port) {
        this.controller = controller;
        this.port = port;
    }

    public void start() throws IOException {
        this.server = HttpServer.create(new InetSocketAddress(port), 0);
        this.server.createContext("/health", controller::handleHealth);
        this.server.createContext("/metrics", controller::handleMetrics);
        this.server.createContext("/api/v1/hrm/01", controller::handleApi);
        this.server.setExecutor(Executors.newFixedThreadPool(16));
        this.server.start();
    }

    public void stop() {
        if (this.server != null) {
            this.server.stop(1);
        }
    }

    public int getPort() {
        return port;
    }
}
