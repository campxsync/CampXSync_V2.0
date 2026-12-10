package com.campx.hrm.leave.integration;

import com.campx.logger.CampXLogger;
import com.campx.logger.CampXLoggerFactory;
import com.campx.logger.context.SecurityMasker;

import java.util.UUID;

/**
 * Fault-isolated Shared Notification Service adapter (US-060, CA-09).
 * COMM-01 is currently an empty stub; failures never roll back committed leave state
 * and sensitive medical reasons / document contents are never logged.
 */
public class NotificationAdapter {

    private static final CampXLogger logger = CampXLoggerFactory.getLogger(NotificationAdapter.class);
    private boolean simulateFailure = false;

    public void setSimulateFailure(boolean simulateFailure) {
        this.simulateFailure = simulateFailure;
    }

    public boolean dispatchLeaveNotification(UUID tenantId, UUID recipientEmployeeId, String eventType,
                                             UUID applicationId, String correlationId) {
        try {
            if (simulateFailure) {
                throw new IllegalStateException("Simulated Shared Notification Service timeout");
            }
            String safeEvent = SecurityMasker.mask(eventType);
            logger.info("Notification queued tenant={} recipient={} event={} app={} corr={}",
                    tenantId, recipientEmployeeId, safeEvent, applicationId, correlationId);
            return true;
        } catch (Exception ex) {
            logger.warn("Shared Notification Service dispatch failed safely (non-fatal) event={} app={} corr={}: {}",
                    eventType, applicationId, correlationId, ex.getMessage());
            return false;
        }
    }
}
