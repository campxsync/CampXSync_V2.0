package com.campx.hrm.performance.integration;

import com.campx.logger.CampXLogger;
import com.campx.logger.CampXLoggerFactory;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Fault-isolated Shared Notification Service (COMM-01) adapter (US-041).
 * Never rolls back committed appraisal transactions if notification delivery fails or COMM-01 is a stub.
 */
public class NotificationAdapter {

    private static final CampXLogger logger = CampXLoggerFactory.getLogger(NotificationAdapter.class);

    public Map<String, Object> dispatchBestEffort(String eventType, String recipientRef, String correlationId) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("eventType", eventType);
        result.put("recipientRef", recipientRef);
        result.put("correlationId", correlationId);
        try {
            // COMM-01 is currently an empty stub in DEV; log safely without PII and return queued status
            logger.info("HRM-04 notification queued [eventType={}, corr={}]", eventType, correlationId);
            result.put("deliveryStatus", "QUEUED_STUB");
        } catch (Exception ex) {
            logger.warn("HRM-04 notification fault-isolated [eventType={}, corr={}]: {}", eventType, correlationId, ex.getMessage());
            result.put("deliveryStatus", "DEFERRED_ON_ERROR");
        }
        return result;
    }
}
