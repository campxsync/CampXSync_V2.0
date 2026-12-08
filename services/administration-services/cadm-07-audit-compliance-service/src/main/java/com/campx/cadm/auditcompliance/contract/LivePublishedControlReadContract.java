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
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Live IADM-07 published-control READ via {@code sec.list_published_controls_for_college} /
 * {@code sec.get_published_control_for_college}.
 */
public final class LivePublishedControlReadContract implements PublishedControlReadContract {

    private final DatabaseConnectionManager db;
    private final PublishedControlReadContract syntheticDelegate;

    public LivePublishedControlReadContract(DatabaseConnectionManager db) {
        this(db, StubPublishedControlReadContract.create());
    }

    public LivePublishedControlReadContract(DatabaseConnectionManager db, PublishedControlReadContract syntheticDelegate) {
        this.db = db;
        this.syntheticDelegate = syntheticDelegate;
    }

    public static PublishedControlReadContract create(DatabaseConnectionManager db) {
        return new LivePublishedControlReadContract(db);
    }

    @Override
    public ContractReadResult listControls(CollegeScopeGuard.Scope scope, Map<String, String> filters, boolean syntheticPath) {
        if (syntheticPath) {
            return syntheticDelegate.listControls(scope, filters, true);
        }
        if (db == null || scope == null || scope.tenantId == null || scope.collegeId == null) {
            return ContractReadResult.unavailable(Cadm07DomainService.MSG_CHECKLIST_UNAVAILABLE);
        }
        int page = parseInt(filters.get("page"), 1);
        int pageSize = parseInt(filters.get("pageSize"), Cadm07DomainService.DEFAULT_PAGE_SIZE);
        pageSize = Math.max(1, Math.min(pageSize, Cadm07DomainService.MAX_PAGE_SIZE));
        final int offset = Math.max(0, (page - 1) * pageSize);
        final int limit = pageSize;
        try {
            UserSecurityContext ctx = new UserSecurityContext(scope.userId, scope.tenantId, scope.collegeId);
            return ctx.executeInTransaction(db, new UserSecurityContext.TransactionCallback<ContractReadResult>() {
                @Override
                public ContractReadResult execute(Connection conn) throws SQLException {
                    List<Map<String, Object>> items = new ArrayList<Map<String, Object>>();
                    String sql = "SELECT applicability_id, control_id, control_code, control_title, framework_text, "
                            + "control_version, publication_status, applicable_area, mandatory_optional, "
                            + "effective_at, due_at, published_at, withdrawn_at "
                            + "FROM sec.list_published_controls_for_college(?, ?, ?, ?)";
                    try (PreparedStatement ps = conn.prepareStatement(sql)) {
                        ps.setObject(1, scope.tenantId);
                        ps.setObject(2, scope.collegeId);
                        ps.setInt(3, limit);
                        ps.setInt(4, offset);
                        try (ResultSet rs = ps.executeQuery()) {
                            while (rs.next()) {
                                items.add(mapControl(rs));
                            }
                        }
                    }
                    if (items.isEmpty()) {
                        return ContractReadResult.empty(Cadm07DomainService.MSG_CHECKLIST_EMPTY);
                    }
                    return ContractReadResult.ok(items, items.size(), null);
                }
            });
        } catch (RuntimeException ex) {
            return ContractReadResult.unavailable(Cadm07DomainService.MSG_CHECKLIST_UNAVAILABLE);
        }
    }

    @Override
    public Map<String, Object> getControl(CollegeScopeGuard.Scope scope, String controlId, boolean syntheticPath) {
        if (syntheticPath) {
            return syntheticDelegate.getControl(scope, controlId, true);
        }
        UUID id = parseUuid(controlId);
        if (id == null || db == null || scope == null) {
            return Collections.emptyMap();
        }
        final UUID controlUuid = id;
        try {
            UserSecurityContext ctx = new UserSecurityContext(scope.userId, scope.tenantId, scope.collegeId);
            return ctx.executeInTransaction(db, new UserSecurityContext.TransactionCallback<Map<String, Object>>() {
                @Override
                public Map<String, Object> execute(Connection conn) throws SQLException {
                    String sql = "SELECT applicability_id, control_id, control_code, control_title, framework_text, "
                            + "control_version, publication_status, applicable_area, mandatory_optional, "
                            + "effective_at, due_at, published_at, withdrawn_at "
                            + "FROM sec.get_published_control_for_college(?, ?, ?)";
                    try (PreparedStatement ps = conn.prepareStatement(sql)) {
                        ps.setObject(1, scope.tenantId);
                        ps.setObject(2, scope.collegeId);
                        ps.setObject(3, controlUuid);
                        try (ResultSet rs = ps.executeQuery()) {
                            if (!rs.next()) {
                                return Collections.emptyMap();
                            }
                            return mapControl(rs);
                        }
                    }
                }
            });
        } catch (RuntimeException ex) {
            throw new IllegalStateException("CADM07_CONTROL_SOURCE_UNAVAILABLE", ex);
        }
    }

    private static Map<String, Object> mapControl(ResultSet rs) throws SQLException {
        Map<String, Object> row = new LinkedHashMap<String, Object>();
        UUID applicabilityId = (UUID) rs.getObject("applicability_id");
        row.put("applicabilityId", applicabilityId == null ? null : applicabilityId.toString());
        UUID controlId = (UUID) rs.getObject("control_id");
        row.put("controlId", controlId == null ? null : controlId.toString());
        row.put("code", rs.getString("control_code"));
        row.put("title", rs.getString("control_title"));
        row.put("description", rs.getString("framework_text"));
        row.put("version", rs.getString("control_version"));
        row.put("publicationStatus", rs.getString("publication_status"));
        row.put("area", rs.getString("applicable_area"));
        row.put("mandatoryOptional", rs.getString("mandatory_optional"));
        Timestamp effective = rs.getTimestamp("effective_at");
        row.put("effectiveAt", effective == null ? null : effective.toInstant().toString());
        Timestamp due = rs.getTimestamp("due_at");
        row.put("dueAt", due == null ? null : due.toInstant().toString());
        Timestamp published = rs.getTimestamp("published_at");
        row.put("publishedAt", published == null ? null : published.toInstant().toString());
        Timestamp withdrawn = rs.getTimestamp("withdrawn_at");
        row.put("withdrawnAt", withdrawn == null ? null : withdrawn.toInstant().toString());
        row.put("source", "IADM07");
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

    private static UUID parseUuid(String raw) {
        if (raw == null || raw.trim().isEmpty()) return null;
        try {
            return UUID.fromString(raw.trim());
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
