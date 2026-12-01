package com.campx.cadm.users;

import com.campx.cadm.users.config.DatabaseConfig;
import com.campx.cadm.users.config.DatabaseConnectionManager;
import com.campx.cadm.users.controller.Cadm02Controller;
import com.campx.cadm.users.server.Cadm02Server;
import com.campx.cadm.users.service.Cadm02DomainService;
import com.campx.logger.CampXLogger;
import com.campx.logger.CampXLoggerFactory;

public class Cadm02Application {
    private static final CampXLogger logger = CampXLoggerFactory.getLogger(Cadm02Application.class);

    public static void main(String[] args) {
        try {
            int port = Cadm02Server.DEFAULT_PORT;
            if (args != null && args.length > 0) {
                port = Integer.parseInt(args[0]);
            }
            DatabaseConfig cfg = DatabaseConfig.load();
            if (cfg.getJdbcUrl() == null || cfg.getJdbcUrl().trim().isEmpty()) {
                throw new IllegalStateException("SUPABASE_JDBC_URL / CAMPX_DB_URL required for CADM-02");
            }
            DatabaseConnectionManager.getInstance().initialize();
            Cadm02DomainService service = new Cadm02DomainService();
            Cadm02Controller controller = new Cadm02Controller(service);
            final Cadm02Server server = new Cadm02Server(controller, port);
            server.start();
            Runtime.getRuntime().addShutdownHook(new Thread(new Runnable() {
                @Override
                public void run() {
                    server.stop();
                    DatabaseConnectionManager.getInstance().close();
                }
            }));
            logger.info("CADM-02 User Management Service started on port {}", Integer.valueOf(server.getPort()));
        } catch (Exception e) {
            logger.error("Failed to start CADM-02: {}", e.getMessage(), e);
            System.exit(1);
        }
    }
}
