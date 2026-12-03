package com.campx.cadm.directory;

import com.campx.cadm.directory.controller.Cadm04Controller;
import com.campx.cadm.directory.server.Cadm04Server;
import com.campx.cadm.directory.service.Cadm04DomainService;
import com.campx.logger.CampXLogger;
import com.campx.logger.CampXLoggerFactory;

public class Cadm04Application {
    private static final CampXLogger logger = CampXLoggerFactory.getLogger(Cadm04Application.class);

    public static void main(String[] args) {
        int port = Cadm04Server.DEFAULT_PORT;
        if (args.length > 0) {
            try {
                port = Integer.parseInt(args[0]);
            } catch (NumberFormatException ignored) {
            }
        }
        try {
            Cadm04DomainService service = new Cadm04DomainService();
            Cadm04Controller controller = new Cadm04Controller(service);
            final Cadm04Server server = new Cadm04Server(controller, port);
            Runtime.getRuntime().addShutdownHook(new Thread(new Runnable() {
                @Override
                public void run() {
                    server.stop();
                }
            }));
            server.start();
            logger.info("CADM-04 Directory Service started on port {}", port);
        } catch (Exception ex) {
            logger.error("Failed to start CADM-04 Directory Service: {}", ex.getMessage());
            System.exit(1);
        }
    }
}
