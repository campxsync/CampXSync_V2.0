package com.campx.hrm.recruitment;

import com.campx.hrm.recruitment.persistence.Hrm06Database;
import com.campx.hrm.recruitment.server.Hrm06Server;
import com.campx.logger.CampXLogger;
import com.campx.logger.CampXLoggerFactory;

/**
 * Entry point for HRM-06 Recruitment & Onboarding Service (:8120).
 */
public final class Hrm06Application {

    private static final CampXLogger logger = CampXLoggerFactory.getLogger(Hrm06Application.class);

    public static void main(String[] args) throws Exception {
        int port = 8120;
        if (args != null && args.length > 0 && args[0] != null && !args[0].trim().isEmpty()) {
            port = Integer.parseInt(args[0].trim());
        } else {
            String envPort = System.getenv("HRM06_PORT");
            if (envPort != null && !envPort.trim().isEmpty()) {
                port = Integer.parseInt(envPort.trim());
            }
        }
        Hrm06Database db = new Hrm06Database();
        final Hrm06Server server = new Hrm06Server(port, db);
        Runtime.getRuntime().addShutdownHook(new Thread(new Runnable() {
            @Override
            public void run() {
                server.stop();
            }
        }));
        server.start();
        logger.info("HRM-06 listening on port {}", Integer.valueOf(port));
    }
}
