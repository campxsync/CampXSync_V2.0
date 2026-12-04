package com.campx.cadm.reporting.server;

import com.campx.cadm.reporting.controller.Cadm06Controller;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.util.concurrent.Executors;

public class Cadm06Server {
    public static final int DEFAULT_PORT = 8112;
    public static final String CONTEXT_PREFIX = "/api/v1/cadm/06";

    private final HttpServer server;
    private final int port;

    public Cadm06Server(Cadm06Controller controller) throws IOException {
        this(controller, DEFAULT_PORT);
    }

    public Cadm06Server(Cadm06Controller controller, int port) throws IOException {
        this.server = HttpServer.create(new InetSocketAddress("0.0.0.0", port), 0);
        this.port = this.server.getAddress().getPort();
        server.createContext(CONTEXT_PREFIX, controller);
        server.createContext("/health", controller);
        server.setExecutor(Executors.newFixedThreadPool(8));
    }

    public void start() {
        server.start();
    }

    public void stop() {
        server.stop(0);
    }

    public int getPort() {
        return port;
    }
}
