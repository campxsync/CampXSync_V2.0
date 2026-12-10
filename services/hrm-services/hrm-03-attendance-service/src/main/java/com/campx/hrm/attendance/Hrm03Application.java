package com.campx.hrm.attendance;

import com.campx.hrm.attendance.controller.Hrm03Controller;
import com.campx.hrm.attendance.integration.Hrm01Client;
import com.campx.hrm.attendance.integration.Hrm02Client;
import com.campx.hrm.attendance.integration.Hrm03OutboxDispatcher;
import com.campx.hrm.attendance.integration.NotificationAdapter;
import com.campx.hrm.attendance.persistence.Hrm03Database;
import com.campx.hrm.attendance.server.Hrm03Server;
import com.campx.hrm.attendance.service.Hrm03DomainService;
import com.campx.logger.CampXLogger;
import com.campx.logger.CampXLoggerFactory;

public class Hrm03Application {

    private static final CampXLogger logger = CampXLoggerFactory.getLogger(Hrm03Application.class);

    public static void main(String[] args) {
        int port = Hrm03Server.DEFAULT_PORT;
        if (args.length > 0) {
            try { port = Integer.parseInt(args[0]); } catch (NumberFormatException ignored) {}
        }
        try {
            final Hrm03Database db = new Hrm03Database();
            Hrm01Client hrm01Client = new Hrm01Client();
            Hrm02Client hrm02Client = new Hrm02Client();
            NotificationAdapter notificationAdapter = new NotificationAdapter();
            Hrm03DomainService service = new Hrm03DomainService(db, hrm01Client, hrm02Client, notificationAdapter);
            final Hrm03OutboxDispatcher dispatcher = new Hrm03OutboxDispatcher(db);
            dispatcher.start();
            Hrm03Controller controller = new Hrm03Controller(service, db, dispatcher);
            final Hrm03Server server = new Hrm03Server(controller, port);
            Runtime.getRuntime().addShutdownHook(new Thread(new Runnable() {
                @Override
                public void run() {
                    dispatcher.close();
                    server.stop();
                    db.close();
                }
            }));
            server.start();
            logger.info("HRM-03 Attendance Management Service started on port {}", port);
        } catch (Exception ex) {
            logger.error("Failed to start HRM-03 Attendance Management Service: {}", ex.getMessage());
            System.exit(1);
        }
    }
}
