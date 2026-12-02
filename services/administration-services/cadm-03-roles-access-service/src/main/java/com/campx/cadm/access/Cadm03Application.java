package com.campx.cadm.access;

import com.campx.cadm.access.config.DatabaseConfig;
import com.campx.cadm.access.config.DatabaseConnectionManager;
import com.campx.cadm.access.controller.Cadm03Controller;
import com.campx.cadm.access.server.Cadm03Server;
import com.campx.cadm.access.service.Cadm03DomainService;
import com.campx.logger.CampXLogger;
import com.campx.logger.CampXLoggerFactory;

public class Cadm03Application {
    private static final CampXLogger logger = CampXLoggerFactory.getLogger(Cadm03Application.class);

    public static void main(String[] args) {
        try {
            int port = Cadm03Server.DEFAULT_PORT;
            if (args != null && args.length > 0) {
                port = Integer.parseInt(args[0]);
            }
            DatabaseConfig cfg = DatabaseConfig.load();
            if (cfg.getJdbcUrl() == null || cfg.getJdbcUrl().trim().isEmpty()) {
                throw new IllegalStateException("SUPABASE_JDBC_URL / CAMPX_DB_URL required for CADM-03");
            }
            DatabaseConnectionManager.getInstance().initialize();
            Cadm03DomainService service = new Cadm03DomainService();
            Cadm03Controller controller = new Cadm03Controller(service);
            final Cadm03Server server = new Cadm03Server(controller, port);
            server.start();
            Runtime.getRuntime().addShutdownHook(new Thread(new Runnable() {
                @Override
                public void run() {
                    server.stop();
                    DatabaseConnectionManager.getInstance().close();
                }
            }));
            logger.info("CADM-03 Roles & Access Service started on port {}", Integer.valueOf(server.getPort()));
        } catch (Exception e) {
            logger.error("Failed to start CADM-03: {}", e.getMessage(), e);
            System.exit(1);
        }
    }
}