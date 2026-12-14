package com.campx.hrm.analytics.scheduler;

import com.campx.hrm.analytics.persistence.Hrm08Database;
import com.campx.hrm.analytics.security.Hrm08SecurityMasker;
import com.campx.logger.CampXLogger;
import com.campx.logger.CampXLoggerFactory;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * In-process JDK ScheduledExecutorService coordinated by PostgreSQL transaction advisory lock
 * (pg_try_advisory_xact_lock) for export TTL expiry & nightly refresh coordination (US-001).
 * ZERO Spring / Kafka / Redis dependencies.
 */
public class Hrm08Scheduler implements AutoCloseable {

    private static final CampXLogger logger = CampXLoggerFactory.getLogger(Hrm08Scheduler.class);
    private static final long ADVISORY_LOCK_KEY = 81220001L;

    private final Hrm08Database db;
    private final ScheduledExecutorService executor;
    private final AtomicInteger sweepCount = new AtomicInteger(0);

    public Hrm08Scheduler(Hrm08Database db) {
        this.db = db;
        this.executor = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "hrm08-scheduler");
            t.setDaemon(true);
            return t;
        });
    }

    public void start() {
        executor.scheduleWithFixedDelay(new Runnable() {
            @Override
            public void run() {
                try {
                    runSweepOnce();
                } catch (Exception e) {
                    logger.warn("HRM-08 scheduler sweep error: {}", Hrm08SecurityMasker.maskForLog(e.getMessage()));
                }
            }
        }, 60, 300, TimeUnit.SECONDS);
    }

    /**
     * Executes one idempotent DB-leased sweep (marks expired COMPLETED export jobs -> EXPIRED
     * while preserving immutable filing-record columns).
     */
    public int runSweepOnce() throws SQLException {
        Integer expired = db.withAdvisoryLock(ADVISORY_LOCK_KEY, new Hrm08Database.SqlWork<Integer>() {
            @Override
            public Integer apply(Connection conn) throws SQLException {
                try (PreparedStatement ps = conn.prepareStatement(
                        "UPDATE hrm.analytics_export_jobs " +
                        "SET status = 'EXPIRED', updated_at = now() " +
                        "WHERE status = 'COMPLETED' AND expires_at IS NOT NULL AND expires_at < now()")) {
                    return Integer.valueOf(ps.executeUpdate());
                }
            }
        });
        if (expired != null) {
            sweepCount.incrementAndGet();
            return expired.intValue();
        }
        return 0;
    }

    public int getSweepCount() {
        return sweepCount.get();
    }

    @Override
    public void close() {
        executor.shutdownNow();
    }
}
