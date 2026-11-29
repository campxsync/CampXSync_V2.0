package com.campx.cadm.profile;

import com.campx.cadm.profile.config.DatabaseConfig;
import com.campx.cadm.profile.config.DatabaseConnectionManager;
import com.campx.cadm.profile.controller.Cadm01Controller;
import com.campx.cadm.profile.server.Cadm01Server;
import com.campx.cadm.profile.service.Cadm01DomainService;
import com.campx.logger.CampXLogger;
import com.campx.logger.CampXLoggerFactory;

public class Cadm01Application {
    private static final CampXLogger logger = CampXLoggerFactory.getLogger(Cadm01Application.class);

    public static void main(String[] args) {
        try {
            int port = Cadm01Server.DEFAULT_PORT;
            if (args != null && args.length > 0) {
                port = Integer.parseInt(args[0]);
            }
            DatabaseConfig cfg = DatabaseConfig.load();
            if (cfg.getJdbcUrl() == null || cfg.getJdbcUrl().trim().isEmpty()) {
                throw new IllegalStateException("SUPABASE_JDBC_URL / CAMPX_DB_URL required for CADM-01");
            }
            DatabaseConnectionManager.getInstance().initialize();
            Cadm01DomainService service = new Cadm01DomainService();
            Cadm01Controller controller = new Cadm01Controller(service);
            final Cadm01Server server = new Cadm01Server(controller, port);
            server.start();
            Runtime.getRuntime().addShutdownHook(new Thread(new Runnable() {
                @Override
                public void run() {
                    server.stop();
                    DatabaseConnectionManager.getInstance().close();
                }
            }));
            logger.info("CADM-01 College Profile & Configuration Service started on port {}",
                    Integer.valueOf(server.getPort()));
        } catch (Exception e) {
            logger.error("Failed to start CADM-01: {}", e.getMessage(), e);
            System.exit(1);
        }
    }
}
