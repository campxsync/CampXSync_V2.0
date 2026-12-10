package com.campx.hrm.attendance.integration;

import com.campx.hrm.attendance.persistence.Hrm03Database;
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
 * Lightweight non-Kafka transactional outbox dispatcher using PostgresOutboxRepository + OutboxRetryPolicy
 * with bounded exponential backoff and sys.dead_letter_events quarantine (US-079, HRM03-OPEN-09).
 */
public class Hrm03OutboxDispatcher implements AutoCloseable {

    private static final CampXLogger logger = CampXLoggerFactory.getLogger(Hrm03OutboxDispatcher.class);

    @FunctionalInterface
    public interface EventTransport {
        void deliver(OutboxEvent event) throws Exception;
    }

    private final Hrm03Database db;
    private final PostgresOutboxRepository outboxRepo;
    private final OutboxRetryPolicy retryPolicy;
    private final EventTransport transport;
    private final ScheduledExecutorService scheduler;
    private final AtomicLong dispatchedCount = new AtomicLong(0);
    private final AtomicLong retryCount = new AtomicLong(0);
    private final AtomicLong deadLetterCount = new AtomicLong(0);

    public Hrm03OutboxDispatcher(Hrm03Database db) {
        this(db, new PostgresOutboxRepository(), new OutboxRetryPolicy(3, 2, 2.0, 60, false),
                event -> logger.info("Outbox dispatched [id={}, type={}, tenant={}]",
                        event.getId(), event.getEventType(), event.getTenantId()));
    }

    public Hrm03OutboxDispatcher(Hrm03Database db, PostgresOutboxRepository outboxRepo,
                                 OutboxRetryPolicy retryPolicy, EventTransport transport) {
        this.db = db;
        this.outboxRepo = outboxRepo;
        this.retryPolicy = retryPolicy;
        this.transport = transport;
        this.scheduler = Executors.newSingleThreadScheduledExecutor();
    }

    public void start() {
        scheduler.scheduleWithFixedDelay(this::dispatchOnceSafely, 15, 30, TimeUnit.SECONDS);
    }

    public void dispatchOnceSafely() {
        try {
            dispatchTenantPending(null, 50);
        } catch (Exception ex) {
            logger.warn("HRM-03 outbox poll error: {}", ex.getMessage());
        }
    }

    public int dispatchTenantPending(UUID tenantIdFilter, int limit) throws SQLException {
        return db.withSystemTransaction(conn -> {
            List<UUID> tenants = new ArrayList<>();
            if (tenantIdFilter != null) {
                tenants.add(tenantIdFilter);
            } else {
                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT DISTINCT tenant_id FROM sys.outbox_events WHERE service = 'hrm-03-attendance-service' AND status = 'PENDING' LIMIT 20");
                     ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) tenants.add((UUID) rs.getObject(1));
                }
            }

            int processed = 0;
            for (UUID tid : tenants) {
                List<OutboxEvent> pending = findHrm03Pending(conn, tid, limit);
                for (OutboxEvent ev : pending) {
                    processed++;
                    try {
                        transport.deliver(ev);
                        outboxRepo.markDispatched(conn, tid, ev.getId(), Instant.now());
                        dispatchedCount.incrementAndGet();
                    } catch (Exception ex) {
                        int nextAttempt = ev.getAttempts() + 1;
                        if (retryPolicy.isExhausted(nextAttempt)) {
                            outboxRepo.moveToDeadLetter(conn, ev,
                                    ex.getMessage() != null ? ex.getMessage() : "Delivery failed");
                            deadLetterCount.incrementAndGet();
                        } else {
                            Instant nextAt = retryPolicy.calculateNextAttemptAt(nextAttempt, Instant.now());
                            outboxRepo.recordFailure(conn, tid, ev.getId(), nextAttempt, nextAt);
                            retryCount.incrementAndGet();
                        }
                    }
                }
            }
            return processed;
        });
    }

    private List<OutboxEvent> findHrm03Pending(Connection conn, UUID tenantId, int limit) throws SQLException {
        List<OutboxEvent> list = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT id, tenant_id, service, aggregate_type, aggregate_id, event_type, payload::text AS payload, attempts " +
                "FROM sys.outbox_events WHERE tenant_id = ? AND service = 'hrm-03-attendance-service' AND status = 'PENDING' " +
                "AND (next_attempt_at IS NULL OR next_attempt_at <= now()) ORDER BY created_at ASC LIMIT ?")) {
            ps.setObject(1, tenantId);
            ps.setInt(2, limit > 0 ? limit : 50);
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

    public long getDispatchedCount() { return dispatchedCount.get(); }
    public long getRetryCount() { return retryCount.get(); }
    public long getDeadLetterCount() { return deadLetterCount.get(); }

    @Override
    public void close() {
        scheduler.shutdownNow();
    }
}
