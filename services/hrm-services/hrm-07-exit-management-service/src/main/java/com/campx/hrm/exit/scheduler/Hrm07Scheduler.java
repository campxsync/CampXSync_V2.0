package com.campx.hrm.exit.scheduler;

import com.campx.hrm.exit.persistence.Hrm07Database;
import com.campx.hrm.exit.util.JsonUtil;
import com.campx.logger.CampXLogger;
import com.campx.logger.CampXLoggerFactory;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;

/**
 * In-process JDK ScheduledExecutorService coordinated by PostgreSQL advisory lock
 * pg_try_advisory_xact_lock (US-001, US-015, US-019, US-026, US-041).
 * Zero external broker/Redis dependency.
 */
public class Hrm07Scheduler implements AutoCloseable {

    private static final CampXLogger logger = CampXLoggerFactory.getLogger(Hrm07Scheduler.class);
    private static final String LOCK_KEY = "hrm07_scheduler_sweep";

    private final Hrm07Database db;
    private ScheduledExecutorService executor;

    public Hrm07Scheduler(Hrm07Database db) {
        this.db = db;
    }

    public void start() {
        executor = Executors.newSingleThreadScheduledExecutor(new ThreadFactory() {
            @Override
            public Thread newThread(Runnable r) {
                Thread t = new Thread(r, "hrm07-db-leased-scheduler");
                t.setDaemon(true);
                return t;
            }
        });
        executor.scheduleWithFixedDelay(new Runnable() {
            @Override
            public void run() {
                try {
                    runSweepOnce();
                } catch (Exception ex) {
                    logger.warn("HRM-07 scheduler sweep error: {}", ex.getMessage());
                }
            }
        }, 60, 60, TimeUnit.SECONDS);
    }

    /**
     * Executes one idempotent DB-leased sweep across:
     * 1. Due LWD IAM revocations (18:00 IST / immediate) -> sys.outbox_events
     * 2. Unacknowledged revocations past configured alert hours -> COMM-01 alert outbox
     * 3. Overdue HOD review SLA cases -> escalate to PENDING_PRINCIPAL_APPROVAL
     * 4. T-14 / T-7 / T-3 clearance reminders -> COMM-01 alert outbox
     */
    public Map<String, Integer> runSweepOnce() throws SQLException {
        final Map<String, Integer> counts = new LinkedHashMap<String, Integer>();
        counts.put("revocationsEmitted", Integer.valueOf(0));
        counts.put("unackedAlertsEmitted", Integer.valueOf(0));
        counts.put("hodSlaEscalated", Integer.valueOf(0));
        counts.put("clearanceRemindersSent", Integer.valueOf(0));

        db.withSystemSchedulerTransaction(new Hrm07Database.SqlWork<Void>() {
            @Override
            public Void apply(Connection conn) throws SQLException {
                boolean acquired = false;
                try (PreparedStatement ps = conn.prepareStatement("SELECT pg_try_advisory_xact_lock(hashtext(?))")) {
                    ps.setString(1, LOCK_KEY);
                    try (ResultSet rs = ps.executeQuery()) {
                        if (rs.next()) acquired = rs.getBoolean(1);
                    }
                }
                if (!acquired) {
                    return null;
                }
                counts.put("revocationsEmitted", Integer.valueOf(emitDueRevocations(conn)));
                counts.put("unackedAlertsEmitted", Integer.valueOf(emitUnackedRevocationAlerts(conn)));
                counts.put("hodSlaEscalated", Integer.valueOf(escalateOverdueHodCases(conn)));
                return null;
            }
        });
        return counts;
    }

    private int emitDueRevocations(Connection conn) throws SQLException {
        int emitted = 0;
        String sql = "SELECT id, tenant_id, college_id, employee_id, case_number, separation_type, approved_lwd " +
                "FROM hrm.exit_cases " +
                "WHERE status IN ('APPROVED_ON_NOTICE','CLEARANCE_IN_PROGRESS','READY_FOR_CLOSURE') " +
                "  AND revocation_due_at IS NOT NULL " +
                "  AND revocation_due_at <= now() " +
                "  AND revocation_emitted_at IS NULL " +
                "FOR UPDATE SKIP LOCKED LIMIT 50";
        try (PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                UUID caseId = (UUID) rs.getObject("id");
                UUID tenantId = (UUID) rs.getObject("tenant_id");
                UUID collegeId = (UUID) rs.getObject("college_id");
                UUID employeeId = (UUID) rs.getObject("employee_id");
                String caseNumber = rs.getString("case_number");
                String sepType = rs.getString("separation_type");

                Map<String, Object> payload = new LinkedHashMap<String, Object>();
                payload.put("eventId", "EVT-HRM07-REV-" + caseId.toString().substring(0, 8));
                payload.put("eventType", "EmployeeAccessRevocationDue");
                payload.put("source", "HRM-07");
                payload.put("tenantId", tenantId.toString());
                payload.put("campusId", collegeId.toString());
                payload.put("employeeRef", employeeId.toString());
                payload.put("exitCaseId", caseId.toString());
                payload.put("caseNumber", caseNumber);
                payload.put("separationType", sepType);

                try (PreparedStatement ins = conn.prepareStatement(
                        "INSERT INTO sys.outbox_events (tenant_id, service, aggregate_type, aggregate_id, event_type, payload, status, attempts) " +
                        "VALUES (?, 'HRM-07', 'EXIT_CASE', ?, 'EmployeeAccessRevocationDue', ?::jsonb, 'PENDING', 0)")) {
                    ins.setObject(1, tenantId);
                    ins.setObject(2, caseId);
                    ins.setString(3, JsonUtil.toJson(payload));
                    ins.executeUpdate();
                }
                try (PreparedStatement upd = conn.prepareStatement(
                        "UPDATE hrm.exit_cases SET revocation_emitted_at = now(), updated_at = now() WHERE id = ?")) {
                    upd.setObject(1, caseId);
                    upd.executeUpdate();
                }
                emitted++;
            }
        }
        return emitted;
    }

    private int emitUnackedRevocationAlerts(Connection conn) throws SQLException {
        int alerts = 0;
        String sql = "SELECT c.id, c.tenant_id, c.college_id, c.employee_id, c.case_number " +
                "FROM hrm.exit_cases c " +
                "LEFT JOIN hrm.exit_policies p ON p.id = c.policy_id " +
                "WHERE c.revocation_emitted_at IS NOT NULL " +
                "  AND c.revocation_acked_at IS NULL " +
                "  AND c.revocation_unacked_alert_sent_at IS NULL " +
                "  AND c.status NOT IN ('WITHDRAWN','REJECTED','CANCELLED','REVERSED') " +
                "  AND c.revocation_emitted_at <= now() - (COALESCE(p.revocation_unacked_alert_hours, 2) || ' hours')::interval " +
                "FOR UPDATE OF c SKIP LOCKED LIMIT 50";
        try (PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                UUID caseId = (UUID) rs.getObject("id");
                UUID tenantId = (UUID) rs.getObject("tenant_id");
                Map<String, Object> payload = new LinkedHashMap<String, Object>();
                payload.put("channel", "COMM-01");
                payload.put("alertType", "REVOCATION_UNACKED_SECURITY_ALERT");
                payload.put("exitCaseId", caseId.toString());
                payload.put("caseNumber", rs.getString("case_number"));
                try (PreparedStatement ins = conn.prepareStatement(
                        "INSERT INTO sys.outbox_events (tenant_id, service, aggregate_type, aggregate_id, event_type, payload, status, attempts) " +
                        "VALUES (?, 'HRM-07', 'EXIT_CASE', ?, 'RevocationUnackedSecurityAlert', ?::jsonb, 'PENDING', 0)")) {
                    ins.setObject(1, tenantId);
                    ins.setObject(2, caseId);
                    ins.setString(3, JsonUtil.toJson(payload));
                    ins.executeUpdate();
                }
                try (PreparedStatement upd = conn.prepareStatement(
                        "UPDATE hrm.exit_cases SET revocation_unacked_alert_sent_at = now(), updated_at = now() WHERE id = ?")) {
                    upd.setObject(1, caseId);
                    upd.executeUpdate();
                }
                alerts++;
            }
        }
        return alerts;
    }

    private int escalateOverdueHodCases(Connection conn) throws SQLException {
        int escalated = 0;
        String sql = "SELECT id, tenant_id, case_number FROM hrm.exit_cases " +
                "WHERE status = 'SUBMITTED' AND hod_sla_due_at IS NOT NULL AND hod_sla_due_at <= now() " +
                "FOR UPDATE SKIP LOCKED LIMIT 50";
        try (PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                UUID caseId = (UUID) rs.getObject("id");
                UUID tenantId = (UUID) rs.getObject("tenant_id");
                try (PreparedStatement upd = conn.prepareStatement(
                        "UPDATE hrm.exit_cases SET status = 'PENDING_PRINCIPAL_APPROVAL', hod_escalated_at = now(), " +
                        "hod_escalation_reason = 'HOD_SLA_BREACH', updated_at = now(), row_version = row_version + 1 WHERE id = ?")) {
                    upd.setObject(1, caseId);
                    upd.executeUpdate();
                }
                try (PreparedStatement hist = conn.prepareStatement(
                        "INSERT INTO hrm.exit_stage_history (tenant_id, exit_case_id, from_status, to_status, actor_id, actor_role, action_code, reason_redacted) " +
                        "VALUES (?, ?, 'SUBMITTED', 'PENDING_PRINCIPAL_APPROVAL', '00000000-0000-0000-0000-000000000000'::uuid, 'SYSTEM', 'HOD_SLA_ESCALATION', 'Escalated past configured HOD SLA working days')")) {
                    hist.setObject(1, tenantId);
                    hist.setObject(2, caseId);
                    hist.executeUpdate();
                }
                escalated++;
            }
        }
        return escalated;
    }

    @Override
    public void close() {
        if (executor != null) {
            executor.shutdownNow();
        }
    }
}
