package com.campx.hrm.performance;

import com.campx.hrm.performance.controller.Hrm04Controller;
import com.campx.hrm.performance.integration.Hrm01Client;
import com.campx.hrm.performance.integration.Hrm02Client;
import com.campx.hrm.performance.integration.Hrm03Client;
import com.campx.hrm.performance.integration.Hrm04OutboxDispatcher;
import com.campx.hrm.performance.integration.NotificationAdapter;
import com.campx.hrm.performance.persistence.Hrm04Database;
import com.campx.hrm.performance.server.Hrm04Server;
import com.campx.hrm.performance.service.Hrm04DomainService;
import com.campx.logger.CampXLogger;
import com.campx.logger.CampXLoggerFactory;

public class Hrm04Application {

    private static final CampXLogger logger = CampXLoggerFactory.getLogger(Hrm04Application.class);

    public static void main(String[] args) {
        int port = Hrm04Server.DEFAULT_PORT;
        if (args.length > 0) {
            try { port = Integer.parseInt(args[0]); } catch (NumberFormatException ignored) {}
        }
        try {
            final Hrm04Database db = new Hrm04Database();
            Hrm01Client hrm01Client = new Hrm01Client();
            Hrm02Client hrm02Client = new Hrm02Client();
            Hrm03Client hrm03Client = new Hrm03Client();
            NotificationAdapter notificationAdapter = new NotificationAdapter();
            Hrm04DomainService service = new Hrm04DomainService(db, hrm01Client, hrm02Client, hrm03Client, notificationAdapter);
            final Hrm04OutboxDispatcher dispatcher = new Hrm04OutboxDispatcher(db);
            dispatcher.start();
            Hrm04Controller controller = new Hrm04Controller(service, db, dispatcher);
            final Hrm04Server server = new Hrm04Server(controller, port);
            Runtime.getRuntime().addShutdownHook(new Thread(new Runnable() {
                @Override
                public void run() {
                    dispatcher.close();
                    server.stop();
                    db.close();
                }
            }));
            server.start();
            logger.info("HRM-04 Performance Management Service started on port {}", port);
        } catch (Exception ex) {
            logger.error("Failed to start HRM-04 Performance Management Service: {}", ex.getMessage());
            System.exit(1);
        }
    }
}
