package com.campx.hrm.attendance.integration;

import com.campx.logger.CampXLogger;
import com.campx.logger.CampXLoggerFactory;

import java.util.UUID;

/**
 * Fault-isolated Shared Notification Service adapter (COMM-01 stub).
 * Delivery failures are logged and never roll back committed attendance decisions (US-052).
 */
public class NotificationAdapter {

    private static final CampXLogger logger = CampXLoggerFactory.getLogger(NotificationAdapter.class);
    private volatile boolean simulateFailure = false;

    public void setSimulateFailure(boolean simulateFailure) {
        this.simulateFailure = simulateFailure;
    }

    public boolean sendAttendanceNotification(UUID tenantId, UUID recipientEmployeeId, String templateCode, String correlationId) {
        try {
            if (simulateFailure) {
                throw new RuntimeException("Simulated COMM-01 delivery failure");
            }
            logger.info("HRM-03 notification queued [template={}, tenant={}, correlationId={}]",
                    templateCode, tenantId, correlationId);
            return true;
        } catch (Exception ex) {
            logger.warn("HRM-03 notification fault-isolated [template={}, correlationId={}]: {}",
                    templateCode, correlationId, ex.getMessage());
            return false;
        }
    }
}
