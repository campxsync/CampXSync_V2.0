package com.campx.hrm.payroll;

import com.campx.hrm.payroll.controller.Hrm05Controller;
import com.campx.hrm.payroll.integration.UpstreamClients;
import com.campx.hrm.payroll.persistence.Hrm05Database;
import com.campx.hrm.payroll.server.Hrm05Server;
import com.campx.hrm.payroll.service.Hrm05DomainService;
import com.campx.logger.CampXLogger;
import com.campx.logger.CampXLoggerFactory;

public class Hrm05Application {

    private static final CampXLogger logger = CampXLoggerFactory.getLogger(Hrm05Application.class);

    public static void main(String[] args) {
        int port = Hrm05Server.DEFAULT_PORT;
        if (args.length > 0) {
            try { port = Integer.parseInt(args[0]); } catch (NumberFormatException ignored) {}
        }
        try {
            com.campx.hrm.payroll.security.SecurityMasker.validateEncryptionKeyConfigured();
            final Hrm05Database db = new Hrm05Database();
            UpstreamClients upstreamClients = new UpstreamClients();
            Hrm05DomainService service = new Hrm05DomainService(db, upstreamClients);
            Hrm05Controller controller = new Hrm05Controller(service, db);
            final Hrm05Server server = new Hrm05Server(controller, port);
            Runtime.getRuntime().addShutdownHook(new Thread(new Runnable() {
                @Override
                public void run() {
                    server.stop();
                    db.close();
                }
            }));
            server.start();
            logger.info("HRM-05 Payroll Fixation Service started on port {}", Integer.valueOf(port));
        } catch (Exception ex) {
            logger.error("Failed to start HRM-05 Payroll Fixation Service: {}", ex.getMessage());
            System.exit(1);
        }
    }
}
