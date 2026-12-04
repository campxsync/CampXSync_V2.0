package com.campx.cadm.resources;

import com.campx.cadm.resources.config.DatabaseConnectionManager;
import com.campx.cadm.resources.controller.Cadm05Controller;
import com.campx.cadm.resources.server.Cadm05Server;
import com.campx.cadm.resources.service.Cadm05DomainService;
import com.campx.logger.CampXLogger;
import com.campx.logger.CampXLoggerFactory;

public class Cadm05Application {
    private static final CampXLogger logger = CampXLoggerFactory.getLogger(Cadm05Application.class);

    public static void main(String[] args) throws Exception {
        int port = Cadm05Server.DEFAULT_PORT;
        if (args != null && args.length > 0) {
            port = Integer.parseInt(args[0]);
        } else if (System.getenv("CADM05_PORT") != null) {
            port = Integer.parseInt(System.getenv("CADM05_PORT"));
        }

        DatabaseConnectionManager.getInstance().initialize();
        Cadm05DomainService service = new Cadm05DomainService();
        Cadm05Controller controller = new Cadm05Controller(service);
        Cadm05Server server = new Cadm05Server(controller, port);
        server.start();
        logger.info("CADM-05 Campus Resources & Operations started on port {}", Integer.valueOf(port));
        Runtime.getRuntime().addShutdownHook(new Thread(new Runnable() {
            @Override
            public void run() {
                server.stop();
                DatabaseConnectionManager.getInstance().close();
            }
        }));
    }
}
