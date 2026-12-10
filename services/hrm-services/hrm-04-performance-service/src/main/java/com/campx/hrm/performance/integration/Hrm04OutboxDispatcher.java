package com.campx.hrm.performance.integration;

import com.campx.hrm.performance.persistence.Hrm04Database;
import com.campx.logger.CampXLogger;
import com.campx.logger.CampXLoggerFactory;
import com.campx.platform.outbox.OutboxEvent;
import com.campx.platform.outbox.OutboxRetryPolicy;
import com.campx.platform.outbox.PostgresOutboxRepository;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Lightweight non-Kafka outbox dispatcher for HRM-04 (US-042, US-048).
 * Polls sys.outbox_events for hrm-04-performance-service and marks dispatched or quarantines to dead_letter_events.
 */
public class Hrm04OutboxDispatcher implements AutoCloseable {

    private static final CampXLogger logger = CampXLoggerFactory.getLogger(Hrm04OutboxDispatcher.class);
    private final Hrm04Database db;
    private final PostgresOutboxRepository outboxRepo = new PostgresOutboxRepository();
    private final OutboxRetryPolicy retryPolicy = new OutboxRetryPolicy(3, 2, 2.0, 60, false);
    private final ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor();
    private final AtomicLong dispatchedCount = new AtomicLong(0);

    public Hrm04OutboxDispatcher(Hrm04Database db) {
        this.db = db;
    }

    public void start() {
        scheduler.scheduleWithFixedDelay(() -> {
            try {
                dispatchOnce();
            } catch (Exception ex) {
                logger.warn("HRM-04 outbox dispatch cycle warning: {}", ex.getMessage());
            }
        }, 5, 15, TimeUnit.SECONDS);
    }

    public int dispatchOnce() throws SQLException {
        return db.withSystemTransaction(conn -> {
            List<UUID> tenants = new ArrayList<>();
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT DISTINCT tenant_id FROM sys.outbox_events WHERE service = 'hrm-04-performance-service' AND status = 'PENDING' LIMIT 20");
                 ResultSet rs = ps.executeQuery()) {
                while (rs.next()) tenants.add((UUID) rs.getObject(1));
            }
            int processed = 0;
            for (UUID tid : tenants) {
                List<OutboxEvent> pending = findPending(conn, tid, 25);
                for (OutboxEvent ev : pending) {
                    try {
                        outboxRepo.markDispatched(conn, tid, ev.getId(), Instant.now());
                        dispatchedCount.incrementAndGet();
                        processed++;
                    } catch (Exception ex) {
                        int nextAttempt = ev.getAttempts() + 1;
                        if (retryPolicy.isExhausted(nextAttempt)) {
                            outboxRepo.moveToDeadLetter(conn, ev, ex.getMessage() != null ? ex.getMessage() : "Delivery failed");
                        } else {
                            outboxRepo.recordFailure(conn, tid, ev.getId(), nextAttempt, retryPolicy.calculateNextAttemptAt(nextAttempt, Instant.now()));
                        }
                    }
                }
            }
            return processed;
        });
    }

    private List<OutboxEvent> findPending(Connection conn, UUID tenantId, int limit) throws SQLException {
        List<OutboxEvent> list = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT id, tenant_id, service, aggregate_type, aggregate_id, event_type, payload::text AS payload, attempts " +
                "FROM sys.outbox_events WHERE tenant_id = ? AND service = 'hrm-04-performance-service' AND status = 'PENDING' " +
                "AND (next_attempt_at IS NULL OR next_attempt_at <= now()) ORDER BY created_at ASC LIMIT ?")) {
            ps.setObject(1, tenantId);
            ps.setInt(2, limit);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(OutboxEvent.builder()
                            .id((UUID) rs.getObject("id"))
                            .tenantId((UUID) rs.getObject("tenant_id"))
                            .service(rs.getString("service"))
                            .aggregateType(rs.getString("aggregate_type"))
                            .aggregateId((UUID) rs.getObject("aggregate_id"))
                            .eventType(rs.getString("event_type"))
                            .payload(rs.getString("payload"))
                            .attempts(rs.getInt("attempts"))
                            .build());
                }
            }
        }
        return list;
    }

    public long getDispatchedCount() {
        return dispatchedCount.get();
    }

    @Override
    public void close() {
        scheduler.shutdownNow();
    }
}
