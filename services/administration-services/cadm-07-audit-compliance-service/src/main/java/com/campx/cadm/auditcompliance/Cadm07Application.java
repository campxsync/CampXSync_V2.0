package com.campx.cadm.auditcompliance;

import com.campx.cadm.auditcompliance.config.DatabaseConnectionManager;
import com.campx.cadm.auditcompliance.controller.Cadm07Controller;
import com.campx.cadm.auditcompliance.server.Cadm07Server;
import com.campx.cadm.auditcompliance.service.Cadm07DomainService;
import com.campx.logger.CampXLogger;
import com.campx.logger.CampXLoggerFactory;

public class Cadm07Application {
    private static final CampXLogger logger = CampXLoggerFactory.getLogger(Cadm07Application.class);

    public static void main(String[] args) throws Exception {
        int port = Cadm07Server.DEFAULT_PORT;
        if (args != null && args.length > 0) {
            port = Integer.parseInt(args[0]);
        } else if (System.getenv("CADM07_PORT") != null) {
            port = Integer.parseInt(System.getenv("CADM07_PORT"));
        }

        DatabaseConnectionManager.getInstance().initialize();
        Cadm07DomainService service = new Cadm07DomainService();
        Cadm07Controller controller = new Cadm07Controller(service);
        Cadm07Server server = new Cadm07Server(controller, port);
        server.start();
        logger.info("CADM-07 Audit & Compliance started on port {}", Integer.valueOf(port));
        Runtime.getRuntime().addShutdownHook(new Thread(new Runnable() {
            @Override
            public void run() {
                server.stop();
                DatabaseConnectionManager.getInstance().close();
            }
        }));
    }
}