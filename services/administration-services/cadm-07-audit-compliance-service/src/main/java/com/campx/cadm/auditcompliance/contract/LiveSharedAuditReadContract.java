package com.campx.cadm.auditcompliance.contract;

import com.campx.cadm.auditcompliance.config.DatabaseConnectionManager;
import com.campx.cadm.auditcompliance.security.CollegeScopeGuard;
import com.campx.cadm.auditcompliance.security.UserSecurityContext;
import com.campx.cadm.auditcompliance.service.Cadm07DomainService;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Live Shared Audit college READ via {@code audit.search_events_for_college} /
 * {@code audit.get_event_for_college}. Synthetic paths still use fixtures.
 */
public final class LiveSharedAuditReadContract implements SharedAuditReadContract {

    private final DatabaseConnectionManager db;
    private final SharedAuditReadContract syntheticDelegate;

    public LiveSharedAuditReadContract(DatabaseConnectionManager db) {
        this(db, StubSharedAuditReadContract.create());
    }

    public LiveSharedAuditReadContract(DatabaseConnectionManager db, SharedAuditReadContract syntheticDelegate) {
        this.db = db;
        this.syntheticDelegate = syntheticDelegate;
    }

    public static SharedAuditReadContract create(DatabaseConnectionManager db) {
        return new LiveSharedAuditReadContract(db);
    }

    @Override
    public ContractReadResult search(CollegeScopeGuard.Scope scope, Map<String, String> filters, boolean syntheticPath) {
        if (syntheticPath) {
            return syntheticDelegate.search(scope, filters, true);
        }
        if (db == null || scope == null || scope.tenantId == null || scope.collegeId == null) {
            return ContractReadResult.unavailable(Cadm07DomainService.MSG_AUDIT_UNAVAILABLE);
        }
        int page = parseInt(filters.get("page"), 1);
        int pageSize = parseInt(filters.get("pageSize"), Cadm07DomainService.DEFAULT_PAGE_SIZE);
        pageSize = Math.max(1, Math.min(pageSize, Cadm07DomainService.MAX_PAGE_SIZE));
        int offset = Math.max(0, (page - 1) * pageSize);
        Instant to = parseInstant(filters.get("to"), Instant.now());
        Instant from = parseInstant(filters.get("from"), to.minus(30, ChronoUnit.DAYS));
        UUID principal = parseUuid(filters.get("principalId"));
        if (principal == null) principal = parseUuid(filters.get("userId"));
        String action = blankToNull(filters.get("action"));
        String resourceType = blankToNull(filters.get("resourceType"));
        if (resourceType == null) resourceType = blankToNull(filters.get("module"));
        UUID resourceId = parseUuid(filters.get("resourceId"));
        if (resourceId == null) resourceId = parseUuid(filters.get("recordRef"));
        String status = blankToNull(filters.get("status"));
        if (status == null) status = blankToNull(filters.get("outcome"));

        final UUID principalF = principal;
        final String actionF = action;
        final String resourceTypeF = resourceType;
        final UUID resourceIdF = resourceId;
        final String statusF = status;
        final int pageSizeF = pageSize;
        final int offsetF = offset;
        final Instant fromF = from;
        final Instant toF = to;

        try {
            UserSecurityContext ctx = new UserSecurityContext(scope.userId, scope.tenantId, scope.collegeId);
            return ctx.executeInTransaction(db, new UserSecurityContext.TransactionCallback<ContractReadResult>() {
                @Override
                public ContractReadResult execute(Connection conn) throws SQLException {
                    List<Map<String, Object>> items = new ArrayList<Map<String, Object>>();
                    String sql = "SELECT id, event_time, principal_id, action, resource_type, resource_id, "
                            + "status, correlation_id, tenant_id, college_id "
                            + "FROM audit.search_events_for_college(?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";
                    try (PreparedStatement ps = conn.prepareStatement(sql)) {
                        ps.setObject(1, scope.tenantId);
                        ps.setObject(2, scope.collegeId);
                        ps.setTimestamp(3, Timestamp.from(fromF));
                        ps.setTimestamp(4, Timestamp.from(toF));
                        ps.setObject(5, principalF);
                        ps.setString(6, actionF);
                        ps.setString(7, resourceTypeF);
                        ps.setObject(8, resourceIdF);
                        ps.setString(9, statusF);
                        ps.setInt(10, pageSizeF);
                        ps.setInt(11, offsetF);
                        try (ResultSet rs = ps.executeQuery()) {
                            while (rs.next()) {
                                items.add(mapEvent(rs));
                            }
                        }
                    }
                    if (items.isEmpty()) {
                        return ContractReadResult.empty(Cadm07DomainService.MSG_AUDIT_EMPTY);
                    }
                    return ContractReadResult.ok(items, items.size(), null);
                }
            });
        } catch (RuntimeException ex) {
            return ContractReadResult.unavailable(Cadm07DomainService.MSG_AUDIT_UNAVAILABLE);
        }
    }

    @Override
    public Map<String, Object> getEvent(CollegeScopeGuard.Scope scope, String eventId, boolean syntheticPath) {
        if (syntheticPath) {
            return syntheticDelegate.getEvent(scope, eventId, true);
        }
        UUID id = parseUuid(eventId);
        if (id == null || db == null || scope == null) {
            return Collections.emptyMap();
        }
        try {
            UserSecurityContext ctx = new UserSecurityContext(scope.userId, scope.tenantId, scope.collegeId);
            final UUID eventUuid = id;
            return ctx.executeInTransaction(db, new UserSecurityContext.TransactionCallback<Map<String, Object>>() {
                @Override
                public Map<String, Object> execute(Connection conn) throws SQLException {
                    String sql = "SELECT id, event_time, principal_id, action, resource_type, resource_id, "
                            + "status, correlation_id, tenant_id, college_id "
                            + "FROM audit.get_event_for_college(?, ?, ?)";
                    try (PreparedStatement ps = conn.prepareStatement(sql)) {
                        ps.setObject(1, scope.tenantId);
                        ps.setObject(2, scope.collegeId);
                        ps.setObject(3, eventUuid);
                        try (ResultSet rs = ps.executeQuery()) {
                            if (!rs.next()) {
                                return Collections.emptyMap();
                            }
                            return mapEvent(rs);
                        }
                    }
                }
            });
        } catch (RuntimeException ex) {
            throw new IllegalStateException("CADM07_AUDIT_SOURCE_UNAVAILABLE", ex);
        }
    }

    private static Map<String, Object> mapEvent(ResultSet rs) throws SQLException {
        Map<String, Object> row = new LinkedHashMap<String, Object>();
        UUID id = (UUID) rs.getObject("id");
        row.put("eventId", id == null ? null : id.toString());
        Timestamp ts = rs.getTimestamp("event_time");
        row.put("eventTime", ts == null ? null : ts.toInstant().toString());
        UUID principal = (UUID) rs.getObject("principal_id");
        row.put("actor", principal == null ? null : principal.toString());
        row.put("action", rs.getString("action"));
        row.put("resourceType", rs.getString("resource_type"));
        UUID resourceId = (UUID) rs.getObject("resource_id");
        row.put("resourceId", resourceId == null ? null : resourceId.toString());
        row.put("outcome", rs.getString("status"));
        row.put("correlationId", rs.getString("correlation_id"));
        UUID tenant = (UUID) rs.getObject("tenant_id");
        row.put("tenantId", tenant == null ? null : tenant.toString());
        UUID college = (UUID) rs.getObject("college_id");
        row.put("collegeId", college == null ? null : college.toString());
        row.put("source", "SHARED_AUDIT");
        row.put("synthetic", Boolean.FALSE);
        return row;
    }

    private static int parseInt(String raw, int defaultVal) {
        if (raw == null || raw.trim().isEmpty()) return defaultVal;
        try {
            return Integer.parseInt(raw.trim());
        } catch (NumberFormatException e) {
            return defaultVal;
        }
    }

    private static Instant parseInstant(String raw, Instant defaultVal) {
        if (raw == null || raw.trim().isEmpty()) return defaultVal;
        try {
            return Instant.parse(raw.trim());
        } catch (Exception e) {
            return defaultVal;
        }
    }

    private static UUID parseUuid(String raw) {
        if (raw == null || raw.trim().isEmpty()) return null;
        try {
            return UUID.fromString(raw.trim());
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static String blankToNull(String raw) {
        if (raw == null || raw.trim().isEmpty()) return null;
        return raw.trim();
    }
}
