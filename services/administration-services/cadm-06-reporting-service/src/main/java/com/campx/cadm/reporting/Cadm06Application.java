package com.campx.cadm.reporting;

import com.campx.cadm.reporting.config.DatabaseConnectionManager;
import com.campx.cadm.reporting.controller.Cadm06Controller;
import com.campx.cadm.reporting.server.Cadm06Server;
import com.campx.cadm.reporting.service.Cadm06DomainService;
import com.campx.logger.CampXLogger;
import com.campx.logger.CampXLoggerFactory;

public class Cadm06Application {
    private static final CampXLogger logger = CampXLoggerFactory.getLogger(Cadm06Application.class);

    public static void main(String[] args) throws Exception {
        int port = Cadm06Server.DEFAULT_PORT;
        if (args != null && args.length > 0) {
            port = Integer.parseInt(args[0]);
        } else if (System.getenv("CADM06_PORT") != null) {
            port = Integer.parseInt(System.getenv("CADM06_PORT"));
        }

        DatabaseConnectionManager.getInstance().initialize();
        Cadm06DomainService service = new Cadm06DomainService();
        Cadm06Controller controller = new Cadm06Controller(service);
        Cadm06Server server = new Cadm06Server(controller, port);
        server.start();
        logger.info("CADM-06 Reporting & Analytics started on port {}", Integer.valueOf(port));
        Runtime.getRuntime().addShutdownHook(new Thread(new Runnable() {
            @Override
            public void run() {
                server.stop();
                DatabaseConnectionManager.getInstance().close();
            }
        }));
    }
}
