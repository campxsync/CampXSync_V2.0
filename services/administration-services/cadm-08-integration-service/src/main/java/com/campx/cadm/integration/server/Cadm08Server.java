package com.campx.cadm.integration.server;

import com.campx.cadm.integration.controller.Cadm08Controller;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.util.concurrent.Executors;

/** Embedded HTTP server for CADM-08 Integration & Data Sync (default port 8114). */
public class Cadm08Server {
    public static final int DEFAULT_PORT = 8114;
    public static final String CONTEXT_PREFIX = "/api/v1/cadm/08";

    private final HttpServer server;
    private final int port;

    public Cadm08Server(Cadm08Controller controller) throws IOException {
        this(controller, DEFAULT_PORT);
    }

    public Cadm08Server(Cadm08Controller controller, int port) throws IOException {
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
