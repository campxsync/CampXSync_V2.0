package com.campx.cadm.integration;

import com.campx.cadm.integration.config.DatabaseConnectionManager;
import com.campx.cadm.integration.controller.Cadm08Controller;
import com.campx.cadm.integration.server.Cadm08Server;
import com.campx.cadm.integration.service.Cadm08DomainService;
import com.campx.logger.CampXLogger;
import com.campx.logger.CampXLoggerFactory;

public class Cadm08Application {
    private static final CampXLogger logger = CampXLoggerFactory.getLogger(Cadm08Application.class);

    public static void main(String[] args) throws Exception {
        int port = Cadm08Server.DEFAULT_PORT;
        if (args != null && args.length > 0) {
            port = Integer.parseInt(args[0]);
        } else if (System.getenv("CADM08_PORT") != null) {
            port = Integer.parseInt(System.getenv("CADM08_PORT"));
        }

        DatabaseConnectionManager.getInstance().initialize();
        Cadm08DomainService service = new Cadm08DomainService();
        Cadm08Controller controller = new Cadm08Controller(service);
        Cadm08Server server = new Cadm08Server(controller, port);
        server.start();
        logger.info("CADM-08 Integration & Data Sync started on port {}", Integer.valueOf(port));
        Runtime.getRuntime().addShutdownHook(new Thread(new Runnable() {
            @Override
            public void run() {
                server.stop();
                DatabaseConnectionManager.getInstance().close();
            }
        }));
    }
}
