package com.campx.cadm.resources.service;

import com.campx.cadm.resources.adapter.IadmCampusSourceAdapter;
import com.campx.cadm.resources.adapter.RoomSourceAdapter;
import com.campx.cadm.resources.adapter.SourceAdapterException;
import com.campx.cadm.resources.allowlist.FirstReleaseAllowlist;
import com.campx.cadm.resources.audit.DurableAuditWriter;
import com.campx.cadm.resources.config.DatabaseConnectionManager;
import com.campx.cadm.resources.security.Cadm05PermissionDeniedException;
import com.campx.cadm.resources.security.Cadm05PermissionMatrix;
import com.campx.cadm.resources.security.CollegeScopeGuard;
import com.campx.cadm.resources.security.GatewayHmacVerifier;
import com.campx.cadm.resources.security.UserSecurityContext;
import com.campx.cadm.resources.util.SimpleJsonParser;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * CADM-05 Domain Service — read-only Campus Resources & Operations window (zero writes in V1).
 */
public class Cadm05DomainService {

    public static final int DEFAULT_PAGE_SIZE = 25;
    public static final int MAX_PAGE_SIZE = 100;

    private final DatabaseConnectionManager db;
    private final IadmCampusSourceAdapter campusAdapter;
    private final RoomSourceAdapter roomAdapter;

    public Cadm05DomainService() {
        this(DatabaseConnectionManager.getInstance(),
                new IadmCampusSourceAdapter(),
                new RoomSourceAdapter());
    }

    public Cadm05DomainService(
            DatabaseConnectionManager db,
            IadmCampusSourceAdapter campusAdapter,
            RoomSourceAdapter roomAdapter) {
        this.db = db;
        this.campusAdapter = campusAdapter;
        this.roomAdapter = roomAdapter;
    }

    public CollegeScopeGuard.Scope requireScope(
            GatewayHmacVerifier.VerificationResult auth,
            String clientClaimedCollegeId) {
        return CollegeScopeGuard.resolve(
                auth.getUserId(),
                auth.getTenantId(),
                auth.getCollegeId(),
                auth.getUserRole(),
                clientClaimedCollegeId);
    }

    public void requireDbPermission(CollegeScopeGuard.Scope scope, String permissionCode) {
        UserSecurityContext ctx = new UserSecurityContext(scope.userId, scope.tenantId, scope.collegeId);
        ctx.executeInTransaction(db, new UserSecurityContext.TransactionCallback<Void>() {
            @Override
            public Void execute(Connection conn) throws SQLException {
                ctx.requirePermission(conn, permissionCode);
                return null;
            }
        });
        if (!Cadm05PermissionMatrix.allows(scope.roleCode, permissionCode)) {
            throw new Cadm05PermissionDeniedException(permissionCode);
        }
    }

    /**
     * Audits denied access or refused write attempts via shared audit.log_event (fail-closed, US-007).
     * Ordinary successful reads are NOT audited (US-032).
     */
    public void auditDenialOrWriteAttempt(
            UUID userId,
            UUID tenantId,
            UUID collegeId,
            String action,
            String entityRef,
            String summaryNote) {
        UserSecurityContext ctx = new UserSecurityContext(userId, tenantId, collegeId);
        ctx.executeInTransaction(db, new UserSecurityContext.TransactionCallback<Void>() {
            @Override
            public Void execute(Connection conn) throws SQLException {
                DurableAuditWriter.append(conn, ctx, tenantId, action, entityRef, "DENIED", summaryNote);
                return null;
            }
        });
    }

    public Map<String, Object> overview(CollegeScopeGuard.Scope scope) {
        Map<String, Object> out = new LinkedHashMap<String, Object>();
        out.put("service", "CADM-05");
        out.put("mode", "READ_ONLY");
        out.put("collegeId", scope.collegeId.toString());
        out.put("role", scope.roleCode);
        out.put("allowlist", new ArrayList<String>(FirstReleaseAllowlist.effectiveAllowlist()));
        out.put("decommissionedViewHeld", Boolean.TRUE);
        out.put("roomDependencyStatus", "UNAVAILABLE");
        out.put("roomDependencyMessage",
                "Dependency not available: no verified room-owning service contract exists (Step 0 D-3).");

        try {
            String raw = campusAdapter.listCampusesRaw(scope, "ACTIVE", null, DEFAULT_PAGE_SIZE, 0);
            Map<String, Object> parsed = SimpleJsonParser.parseObject(raw);
            List<Map<String, Object>> campuses = mapCampusItems(parsed.get("campuses"));
            out.put("campusDependencyStatus", "AVAILABLE");
            out.put("activeCampusCount", Integer.valueOf(campuses.size()));
            out.put("campuses", campuses);
        } catch (SourceAdapterException ex) {
            out.put("campusDependencyStatus", "UNAVAILABLE");
            out.put("campusDependencyMessage", ex.getMessage());
            out.put("activeCampusCount", Integer.valueOf(0));
            out.put("campuses", new ArrayList<Object>());
        }
        return out;
    }

    public Map<String, Object> listCampuses(
            CollegeScopeGuard.Scope scope,
            String search,
            Integer limitParam,
            Integer offsetParam) {
        int limit = normalizeLimit(limitParam);
        int offset = offsetParam == null || offsetParam.intValue() < 0 ? 0 : offsetParam.intValue();
        String raw = campusAdapter.listCampusesRaw(scope, "ACTIVE", search, limit, offset);
        Map<String, Object> parsed = SimpleJsonParser.parseObject(raw);
        List<Map<String, Object>> campuses = mapCampusItems(parsed.get("campuses"));

        Map<String, Object> out = new LinkedHashMap<String, Object>();
        out.put("collegeId", scope.collegeId.toString());
        out.put("items", campuses);
        out.put("count", Integer.valueOf(campuses.size()));
        out.put("limit", Integer.valueOf(limit));
        out.put("offset", Integer.valueOf(offset));
        out.put("readOnly", Boolean.TRUE);
        return out;
    }

    public Map<String, Object> getCampusDetail(CollegeScopeGuard.Scope scope, UUID campusId) {
        String raw = campusAdapter.getCampusDetailRaw(scope, campusId);
        Map<String, Object> parsed = SimpleJsonParser.parseObject(raw);
        return mapSingleCampus(parsed);
    }

    public Map<String, Object> searchRooms(CollegeScopeGuard.Scope scope, String search, Integer limitParam, Integer offsetParam) {
        int limit = normalizeLimit(limitParam);
        int offset = offsetParam == null || offsetParam.intValue() < 0 ? 0 : offsetParam.intValue();
        roomAdapter.searchRoomsRaw(scope, search, limit, offset);
        return new LinkedHashMap<String, Object>();
    }

    public Map<String, Object> getRoomDetail(CollegeScopeGuard.Scope scope, UUID roomId) {
        roomAdapter.getRoomDetailRaw(scope, roomId);
        return new LinkedHashMap<String, Object>();
    }

    public static int normalizeLimit(Integer limitParam) {
        if (limitParam == null || limitParam.intValue() <= 0) return DEFAULT_PAGE_SIZE;
        return Math.min(limitParam.intValue(), MAX_PAGE_SIZE);
    }

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> mapCampusItems(Object rawList) {
        List<Map<String, Object>> out = new ArrayList<Map<String, Object>>();
        if (!(rawList instanceof List<?>)) return out;
        for (Object item : (List<?>) rawList) {
            if (item instanceof Map<?, ?>) {
                Map<String, Object> mapped = mapSingleCampus((Map<String, Object>) item);
                String status = String.valueOf(mapped.get("status"));
                if ("ACTIVE".equalsIgnoreCase(status)) {
                    out.add(mapped);
                }
            }
        }
        return out;
    }

    private static Map<String, Object> mapSingleCampus(Map<String, Object> src) {
        Map<String, Object> m = new LinkedHashMap<String, Object>();
        m.put("id", src.get("id"));
        m.put("collegeId", src.get("collegeId"));
        m.put("code", src.get("code"));
        m.put("name", src.get("name"));
        m.put("isPrimary", src.get("isPrimary"));
        Object rawStatus = src.get("status");
        m.put("status", rawStatus == null || String.valueOf(rawStatus).trim().isEmpty() ? "not supplied" : rawStatus);
        m.put("operationalAvailability", "unknown");
        m.put("freshness", src.get("updatedAt") != null ? src.get("updatedAt") : "not supplied");
        m.put("readOnly", Boolean.TRUE);
        return m;
    }
}
