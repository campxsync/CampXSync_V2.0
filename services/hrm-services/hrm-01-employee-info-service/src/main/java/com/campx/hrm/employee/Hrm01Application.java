package com.campx.hrm.employee;

import com.campx.hrm.employee.controller.Hrm01Controller;
import com.campx.hrm.employee.persistence.Hrm01Database;
import com.campx.hrm.employee.server.Hrm01Server;
import com.campx.hrm.employee.service.Hrm01DomainService;
import com.campx.logger.CampXLogger;
import com.campx.logger.CampXLoggerFactory;

public class Hrm01Application {
    private static final CampXLogger logger = CampXLoggerFactory.getLogger(Hrm01Application.class);

    public static void main(String[] args) {
        int port = Hrm01Server.DEFAULT_PORT;
        if (args.length > 0) {
            try {
                port = Integer.parseInt(args[0]);
            } catch (NumberFormatException ignored) {
            }
        }
        try {
            Hrm01Database db = new Hrm01Database();
            Hrm01DomainService service = new Hrm01DomainService(db);
            Hrm01Controller controller = new Hrm01Controller(service, db);
            final Hrm01Server server = new Hrm01Server(controller, port);
            Runtime.getRuntime().addShutdownHook(new Thread(new Runnable() {
                @Override
                public void run() {
                    server.stop();
                    db.close();
                }
            }));
            server.start();
            logger.info("HRM-01 Employee Information Service started on port {}", port);
        } catch (Exception ex) {
            logger.error("Failed to start HRM-01 Employee Information Service: {}", ex.getMessage());
            System.exit(1);
        }
    }
}
