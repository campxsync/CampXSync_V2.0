package com.campx.hrm.analytics.server;

import com.campx.hrm.analytics.controller.Hrm08Controller;
import com.campx.hrm.analytics.integration.Hrm08UpstreamClient;
import com.campx.hrm.analytics.persistence.Hrm08Database;
import com.campx.hrm.analytics.scheduler.Hrm08Scheduler;
import com.campx.hrm.analytics.service.Hrm08DomainService;
import com.campx.hrm.analytics.service.Hrm08IntegrationService;
import com.campx.hrm.analytics.service.Hrm08WorkflowService;
import com.campx.logger.CampXLogger;
import com.campx.logger.CampXLoggerFactory;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Plain JDK HttpServer host for HRM-08 HR Analytics & Reports Service on port 8122 (US-001).
 */
public class Hrm08Server {

    private static final CampXLogger logger = CampXLoggerFactory.getLogger(Hrm08Server.class);

    private final int port;
    private final Hrm08Database db;
    private final Hrm08UpstreamClient upstreamClient;
    private final Hrm08DomainService service;
    private final Hrm08WorkflowService workflowService;
    private final Hrm08IntegrationService integrationService;
    private final Hrm08Controller controller;
    private final Hrm08Scheduler scheduler;
    private HttpServer server;
    private ExecutorService executor;

    public Hrm08Server(int port, Hrm08Database db) {
        this(port, db, new Hrm08UpstreamClient());
    }

    public Hrm08Server(int port, Hrm08Database db, Hrm08UpstreamClient upstreamClient) {
        this.port = port;
        this.db = db;
        this.upstreamClient = upstreamClient;
        this.service = new Hrm08DomainService(db);
        this.workflowService = new Hrm08WorkflowService(db, service.getPrivacyEngine(), upstreamClient);
        this.integrationService = new Hrm08IntegrationService(db, upstreamClient, service.getPrivacyEngine());
        this.controller = new Hrm08Controller(service, workflowService, integrationService, db);
        this.scheduler = new Hrm08Scheduler(db);
    }

    public void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress(port), 0);
        executor = Executors.newFixedThreadPool(16);
        server.setExecutor(executor);
        server.createContext("/health", controller::handleHealth);
        server.createContext("/ready", controller::handleReady);
        server.createContext("/metrics", controller::handleMetrics);
        server.createContext("/api/v1/hrm/08", controller::handleApi);
        server.start();
        scheduler.start();
        logger.info("HRM-08 HR Analytics & Reports Service started on port {}", Integer.valueOf(port));
    }

    public void stop() {
        if (scheduler != null) scheduler.close();
        if (server != null) server.stop(1);
        if (executor != null) executor.shutdownNow();
        if (db != null) db.close();
        logger.info("HRM-08 HR Analytics & Reports Service stopped");
    }

    public int getPort() {
        return server != null ? server.getAddress().getPort() : port;
    }

    public Hrm08DomainService getService() {
        return service;
    }

    public Hrm08WorkflowService getWorkflowService() {
        return workflowService;
    }

    public Hrm08IntegrationService getIntegrationService() {
        return integrationService;
    }

    public Hrm08Scheduler getScheduler() {
        return scheduler;
    }
}
