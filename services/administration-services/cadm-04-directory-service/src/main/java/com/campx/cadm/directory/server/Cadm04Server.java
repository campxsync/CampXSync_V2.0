package com.campx.cadm.directory.server;

import com.campx.cadm.directory.controller.Cadm04Controller;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.util.concurrent.Executors;

public class Cadm04Server {
    public static final int DEFAULT_PORT = 8110;
    public static final String CONTEXT_PREFIX = "/api/v1/cadm/04";

    private final HttpServer server;
    private final int port;

    public Cadm04Server(Cadm04Controller controller) throws IOException {
        this(controller, DEFAULT_PORT);
    }

    public Cadm04Server(Cadm04Controller controller, int port) throws IOException {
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
