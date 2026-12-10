package com.campx.hrm.leave;

import com.campx.hrm.leave.controller.Hrm02Controller;
import com.campx.hrm.leave.integration.Hrm01Client;
import com.campx.hrm.leave.integration.NotificationAdapter;
import com.campx.hrm.leave.persistence.Hrm02Database;
import com.campx.hrm.leave.service.Hrm02DomainService;
import com.campx.logger.CampXLogger;
import com.campx.logger.CampXLoggerFactory;

public class Hrm02Application {
    private static final CampXLogger logger = CampXLoggerFactory.getLogger(Hrm02Application.class);

    public static void main(String[] args) {
        int port = Hrm02Server.DEFAULT_PORT;
        if (args.length > 0) {
            try { port = Integer.parseInt(args[0]); } catch (NumberFormatException ignored) {}
        }
        try {
            final Hrm02Database db = new Hrm02Database();
            Hrm01Client hrm01Client = new Hrm01Client();
            NotificationAdapter notificationAdapter = new NotificationAdapter();
            Hrm02DomainService service = new Hrm02DomainService(db, hrm01Client, notificationAdapter);
            Hrm02Controller controller = new Hrm02Controller(service, db);
            final Hrm02Server server = new Hrm02Server(controller, port);
            Runtime.getRuntime().addShutdownHook(new Thread(new Runnable() {
                @Override
                public void run() {
                    server.stop();
                    db.close();
                }
            }));
            server.start();
            logger.info("HRM-02 Leave Management Service started on port {}", port);
        } catch (Exception ex) {
            logger.error("Failed to start HRM-02 Leave Management Service: {}", ex.getMessage());
            System.exit(1);
        }
    }
}
