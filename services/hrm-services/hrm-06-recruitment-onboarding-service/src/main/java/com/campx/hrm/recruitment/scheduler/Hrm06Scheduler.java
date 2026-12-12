package com.campx.hrm.recruitment.scheduler;

import com.campx.hrm.recruitment.persistence.Hrm06Database;
import com.campx.logger.CampXLogger;
import com.campx.logger.CampXLoggerFactory;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * Plain JDK ScheduledExecutorService backed by PostgreSQL pg_try_advisory_xact_lock (US-001, US-025).
 * Auto-expires unaccepted EXTENDED offers past expires_at and releases reserved_vacancies atomically.
 * Zero Spring Boot, zero Kafka, zero Redis.
 */
public class Hrm06Scheduler implements AutoCloseable {

    private static final CampXLogger logger = CampXLoggerFactory.getLogger(Hrm06Scheduler.class);
    private final Hrm06Database db;
    private final ScheduledExecutorService executor;

    public Hrm06Scheduler(Hrm06Database db) {
        this.db = db;
        this.executor = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "hrm06-db-leased-scheduler");
            t.setDaemon(true);
            return t;
        });
    }

    public void start() {
        executor.scheduleAtFixedRate(() -> {
            try {
                int expired = runOfferExpirySweep();
                if (expired > 0) {
                    logger.info("HRM-06 scheduler auto-expired {} offers and released vacancy slots", Integer.valueOf(expired));
                }
            } catch (Exception ex) {
                logger.warn("HRM-06 scheduler sweep skipped: {}", ex.getMessage());
            }
        }, 60L, 300L, TimeUnit.SECONDS);
    }

    public int runOfferExpirySweep() throws SQLException {
        return db.withSystemSchedulerTransaction(new Hrm06Database.SqlWork<Integer>() {
            @Override
            public Integer apply(Connection conn) throws SQLException {
                boolean acquired = false;
                try (PreparedStatement lock = conn.prepareStatement("SELECT pg_try_advisory_xact_lock(hashtext('hrm06_offer_expiry_sweep'))");
                     ResultSet rs = lock.executeQuery()) {
                    if (rs.next()) acquired = rs.getBoolean(1);
                }
                if (!acquired) return Integer.valueOf(0);

                int count = 0;
                try (PreparedStatement sel = conn.prepareStatement(
                        "SELECT id, tenant_id, application_id, requisition_id FROM hrm.rec_offers " +
                        "WHERE status = 'EXTENDED' AND expires_at IS NOT NULL AND expires_at < now() FOR UPDATE SKIP LOCKED");
                     ResultSet rs = sel.executeQuery()) {
                    while (rs.next()) {
                        Object offerId = rs.getObject("id");
                        Object tenantId = rs.getObject("tenant_id");
                        Object appId = rs.getObject("application_id");
                        Object reqId = rs.getObject("requisition_id");

                        try (PreparedStatement upOffer = conn.prepareStatement(
                                "UPDATE hrm.rec_offers SET status = 'EXPIRED', updated_at = now(), row_version = row_version + 1 WHERE id = ?")) {
                            upOffer.setObject(1, offerId);
                            upOffer.executeUpdate();
                        }
                        try (PreparedStatement upApp = conn.prepareStatement(
                                "UPDATE hrm.rec_applications SET stage = 'OFFER_EXPIRED', updated_at = now(), row_version = row_version + 1 WHERE id = ?")) {
                            upApp.setObject(1, appId);
                            upApp.executeUpdate();
                        }
                        try (PreparedStatement upReq = conn.prepareStatement(
                                "UPDATE hrm.rec_requisitions SET reserved_vacancies = GREATEST(0, reserved_vacancies - 1), updated_at = now(), row_version = row_version + 1 WHERE id = ?")) {
                            upReq.setObject(1, reqId);
                            upReq.executeUpdate();
                        }
                        try (PreparedStatement aud = conn.prepareStatement(
                                "INSERT INTO audit.events (tenant_id, action, entity_type, entity_id, actor_role, metadata) " +
                                "VALUES (?, 'HRM06_OFFER_AUTO_EXPIRED', 'rec_offers', ?, 'SYSTEM_SCHEDULER', '{\"reason\":\"OFFER_VALIDITY_EXPIRED\"}'::jsonb)")) {
                            aud.setObject(1, tenantId);
                            aud.setString(2, offerId.toString());
                            aud.executeUpdate();
                        } catch (SQLException ignored) {
                            // Audit schema variant fallback
                        }
                        count++;
                    }
                }
                return Integer.valueOf(count);
            }
        }).intValue();
    }

    @Override
    public void close() {
        executor.shutdownNow();
    }
}
