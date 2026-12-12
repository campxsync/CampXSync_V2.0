package com.campx.hrm.recruitment.server;

import com.campx.hrm.recruitment.controller.Hrm06Controller;
import com.campx.hrm.recruitment.persistence.Hrm06Database;
import com.campx.hrm.recruitment.scheduler.Hrm06Scheduler;
import com.campx.hrm.recruitment.security.SecurityMasker;
import com.campx.hrm.recruitment.service.Hrm06DomainService;
import com.campx.logger.CampXLogger;
import com.campx.logger.CampXLoggerFactory;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Plain JDK HttpServer host for HRM-06 Recruitment & Onboarding Service on port 8120 (US-001).
 */
public class Hrm06Server {

    private static final CampXLogger logger = CampXLoggerFactory.getLogger(Hrm06Server.class);

    private final int port;
    private final Hrm06Database db;
    private final Hrm06DomainService service;
    private final Hrm06Controller controller;
    private final Hrm06Scheduler scheduler;
    private HttpServer server;
    private ExecutorService executor;

    public Hrm06Server(int port, Hrm06Database db) {
        this.port = port;
        this.db = db;
        this.service = new Hrm06DomainService(db);
        this.controller = new Hrm06Controller(service, db);
        this.scheduler = new Hrm06Scheduler(db);
    }

    public void start() throws IOException {
        SecurityMasker.validateEncryptionKeyConfigured();
        server = HttpServer.create(new InetSocketAddress(port), 0);
        executor = Executors.newFixedThreadPool(16);
        server.setExecutor(executor);
        server.createContext("/health", controller::handleHealth);
        server.createContext("/ready", controller::handleReady);
        server.createContext("/metrics", controller::handleMetrics);
        server.createContext("/api/v1/hrm/06", controller::handleApi);
        server.start();
        scheduler.start();
        logger.info("HRM-06 Recruitment & Onboarding Service started on port {}", Integer.valueOf(port));
    }

    public void stop() {
        if (scheduler != null) scheduler.close();
        if (server != null) server.stop(1);
        if (executor != null) executor.shutdownNow();
        if (db != null) db.close();
        logger.info("HRM-06 Recruitment & Onboarding Service stopped");
    }

    public int getPort() {
        return server != null ? server.getAddress().getPort() : port;
    }

    public Hrm06DomainService getService() {
        return service;
    }
}
