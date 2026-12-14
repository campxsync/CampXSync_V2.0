package com.campx.hrm.analytics;

import com.campx.hrm.analytics.persistence.Hrm08Database;
import com.campx.hrm.analytics.server.Hrm08Server;
import com.campx.logger.CampXLogger;
import com.campx.logger.CampXLoggerFactory;

/**
 * Entry point for HRM-08 HR Analytics & Reports Service (:8122).
 */
public final class Hrm08Application {

    private static final CampXLogger logger = CampXLoggerFactory.getLogger(Hrm08Application.class);

    public static void main(String[] args) throws Exception {
        int port = 8122;
        String envPort = System.getenv("HRM08_PORT");
        if (envPort != null && !envPort.trim().isEmpty()) {
            port = Integer.parseInt(envPort.trim());
        }
        final Hrm08Database db = new Hrm08Database();
        final Hrm08Server server = new Hrm08Server(port, db);
        Runtime.getRuntime().addShutdownHook(new Thread(new Runnable() {
            @Override
            public void run() {
                server.stop();
            }
        }));
        server.start();
        logger.info("HRM-08 ready on http://localhost:{}", Integer.valueOf(port));
    }
}
