package com.campx.hrm.exit.server;

import com.campx.hrm.exit.controller.Hrm07Controller;
import com.campx.hrm.exit.persistence.Hrm07Database;
import com.campx.hrm.exit.scheduler.Hrm07Scheduler;
import com.campx.hrm.exit.service.Hrm07DomainService;
import com.campx.logger.CampXLogger;
import com.campx.logger.CampXLoggerFactory;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Plain JDK HttpServer host for HRM-07 Exit Management Service on port 8121 (US-001).
 */
public class Hrm07Server {

    private static final CampXLogger logger = CampXLoggerFactory.getLogger(Hrm07Server.class);

    private final int port;
    private final Hrm07Database db;
    private final Hrm07DomainService service;
    private final Hrm07Controller controller;
    private final Hrm07Scheduler scheduler;
    private HttpServer server;
    private ExecutorService executor;

    public Hrm07Server(int port, Hrm07Database db) {
        this.port = port;
        this.db = db;
        this.service = new Hrm07DomainService(db);
        this.controller = new Hrm07Controller(service, db);
        this.scheduler = new Hrm07Scheduler(db);
    }

    public void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress(port), 0);
        executor = Executors.newFixedThreadPool(16);
        server.setExecutor(executor);
        server.createContext("/health", controller::handleHealth);
        server.createContext("/ready", controller::handleReady);
        server.createContext("/metrics", controller::handleMetrics);
        server.createContext("/api/v1/hrm/07", controller::handleApi);
        server.start();
        scheduler.start();
        logger.info("HRM-07 Exit Management Service started on port {}", Integer.valueOf(port));
    }

    public void stop() {
        if (scheduler != null) scheduler.close();
        if (server != null) server.stop(1);
        if (executor != null) executor.shutdownNow();
        if (db != null) db.close();
        logger.info("HRM-07 Exit Management Service stopped");
    }

    public int getPort() {
        return server != null ? server.getAddress().getPort() : port;
    }

    public Hrm07DomainService getService() {
        return service;
    }
}
