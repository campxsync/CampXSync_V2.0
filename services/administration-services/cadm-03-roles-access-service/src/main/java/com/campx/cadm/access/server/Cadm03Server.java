package com.campx.cadm.access.server;

import com.campx.cadm.access.controller.Cadm03Controller;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.util.concurrent.Executors;

public class Cadm03Server {
    public static final int DEFAULT_PORT = 8109;
    public static final String CONTEXT_PREFIX = "/api/v1/cadm/03";

    private final HttpServer server;
    private final int port;

    public Cadm03Server(Cadm03Controller controller) throws IOException {
        this(controller, DEFAULT_PORT);
    }

    public Cadm03Server(Cadm03Controller controller, int port) throws IOException {
        this.port = port;
        this.server = HttpServer.create(new InetSocketAddress("0.0.0.0", port), 0);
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