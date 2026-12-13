package com.campx.hrm.exit;

import com.campx.hrm.exit.persistence.Hrm07Database;
import com.campx.hrm.exit.server.Hrm07Server;
import com.campx.logger.CampXLogger;
import com.campx.logger.CampXLoggerFactory;

/**
 * Entry point for HRM-07 Exit Management Service (:8121).
 */
public final class Hrm07Application {

    private static final CampXLogger logger = CampXLoggerFactory.getLogger(Hrm07Application.class);

    public static void main(String[] args) throws Exception {
        int port = 8121;
        if (args != null && args.length > 0 && args[0] != null && !args[0].trim().isEmpty()) {
            port = Integer.parseInt(args[0].trim());
        } else {
            String envPort = System.getenv("HRM07_PORT");
            if (envPort != null && !envPort.trim().isEmpty()) {
                port = Integer.parseInt(envPort.trim());
            }
        }
        Hrm07Database db = new Hrm07Database();
        final Hrm07Server server = new Hrm07Server(port, db);
        Runtime.getRuntime().addShutdownHook(new Thread(new Runnable() {
            @Override
            public void run() {
                server.stop();
            }
        }));
        server.start();
        logger.info("HRM-07 listening on port {}", Integer.valueOf(port));
    }
}
