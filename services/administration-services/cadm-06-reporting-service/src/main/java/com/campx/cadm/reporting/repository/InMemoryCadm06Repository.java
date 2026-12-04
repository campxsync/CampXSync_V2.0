package com.campx.cadm.reporting.repository;

import java.sql.Connection;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * In-memory metadata repository used ONLY by unit tests when no HikariCP datasource is attached.
 */
public class InMemoryCadm06Repository implements Cadm06Repository {

    private final List<Map<String, Object>> history = Collections.synchronizedList(new ArrayList<Map<String, Object>>());
    private final Map<String, Map<String, Object>> settings = Collections.synchronizedMap(new LinkedHashMap<String, Map<String, Object>>());

    @Override
    public UUID insertRunStarted(
            Connection conn, UUID tenantId, UUID collegeId, UUID departmentId,
            String reportCode, String definitionVersion, UUID actorUserId,
            String actorRole, String scopeType, String correlationId) {
        UUID id = UUID.randomUUID();
        Map<String, Object> m = new LinkedHashMap<String, Object>();
        m.put("id", id.toString());
        m.put("tenantId", tenantId.toString());
        m.put("collegeId", collegeId.toString());
        m.put("departmentId", departmentId == null ? null : departmentId.toString());
        m.put("reportCode", reportCode);
        m.put("definitionVersion", definitionVersion);
        m.put("actorUserId", actorUserId.toString());
        m.put("actorRole", actorRole);
        m.put("scopeType", scopeType);
        m.put("runState", "STARTED");
        m.put("sourceStatus", null);
        m.put("rowCount", null);
        m.put("durationMs", null);
        m.put("correlationId", correlationId);
        m.put("errorCode", null);
        m.put("startedAt", Instant.now().toString());
        m.put("completedAt", null);
        history.add(0, m);
        return id;
    }

    @Override
    public void updateRunOutcome(
            Connection conn, UUID runId, String runState, String sourceStatus,
            Integer rowCount, long durationMs, String errorCode) {
        String idStr = runId.toString();
        synchronized (history) {
            for (Map<String, Object> m : history) {
                if (idStr.equals(m.get("id"))) {
                    m.put("runState", runState);
                    m.put("sourceStatus", sourceStatus);
                    m.put("rowCount", rowCount);
                    m.put("durationMs", Long.valueOf(durationMs));
                    m.put("errorCode", errorCode);
                    m.put("completedAt", Instant.now().toString());
                    break;
                }
            }
        }
    }

    @Override
    public List<Map<String, Object>> listRunHistory(
            Connection conn, UUID tenantId, UUID collegeId, UUID ownActorUserIdOrNull,
            boolean departmentScopedOnly, String reportCodeFilter, String runStateFilter,
            int limit, int offset) {
        List<Map<String, Object>> out = new ArrayList<Map<String, Object>>();
        synchronized (history) {
            for (Map<String, Object> m : history) {
                if (!tenantId.toString().equals(m.get("tenantId"))) continue;
                if (!collegeId.toString().equals(m.get("collegeId"))) continue;
                if (ownActorUserIdOrNull != null && !ownActorUserIdOrNull.toString().equals(m.get("actorUserId"))) continue;
                if (departmentScopedOnly && !"DEPARTMENT".equals(m.get("scopeType"))) continue;
                if (reportCodeFilter != null && !reportCodeFilter.trim().isEmpty()
                        && !reportCodeFilter.trim().equals(m.get("reportCode"))) continue;
                if (runStateFilter != null && !runStateFilter.trim().isEmpty()
                        && !runStateFilter.trim().equalsIgnoreCase(String.valueOf(m.get("runState")))) continue;
                out.add(new LinkedHashMap<String, Object>(m));
            }
        }
        int from = Math.min(offset, out.size());
        int to = Math.min(from + limit, out.size());
        return out.subList(from, to);
    }

    @Override
    public List<Map<String, Object>> listCollegeSettings(Connection conn, UUID tenantId, UUID collegeId) {
        List<Map<String, Object>> out = new ArrayList<Map<String, Object>>();
        String prefix = tenantId + ":" + collegeId + ":";
        synchronized (settings) {
            for (Map.Entry<String, Map<String, Object>> e : settings.entrySet()) {
                if (e.getKey().startsWith(prefix)) {
                    out.add(new LinkedHashMap<String, Object>(e.getValue()));
                }
            }
        }
        Collections.sort(out, new Comparator<Map<String, Object>>() {
            @Override
            public int compare(Map<String, Object> a, Map<String, Object> b) {
                int posA = ((Integer) a.get("cardPosition")).intValue();
                int posB = ((Integer) b.get("cardPosition")).intValue();
                if (posA != posB) return Integer.compare(posA, posB);
                return String.valueOf(a.get("reportCode")).compareTo(String.valueOf(b.get("reportCode")));
            }
        });
        return out;
    }

    @Override
    public void upsertCollegeSetting(
            Connection conn, UUID tenantId, UUID collegeId, String reportCode,
            boolean enabled, int cardPosition, UUID updatedByUserId) {
        String key = tenantId + ":" + collegeId + ":" + reportCode;
        Map<String, Object> m = new LinkedHashMap<String, Object>();
        m.put("reportCode", reportCode);
        m.put("enabled", Boolean.valueOf(enabled));
        m.put("cardPosition", Integer.valueOf(cardPosition));
        m.put("updatedByUserId", updatedByUserId == null ? null : updatedByUserId.toString());
        m.put("updatedAt", Instant.now().toString());
        settings.put(key, m);
    }

    @Override
    public void resetArrangement(Connection conn, UUID tenantId, UUID collegeId, UUID updatedByUserId) {
        String prefix = tenantId + ":" + collegeId + ":";
        synchronized (settings) {
            for (Map.Entry<String, Map<String, Object>> e : settings.entrySet()) {
                if (e.getKey().startsWith(prefix)) {
                    e.getValue().put("cardPosition", Integer.valueOf(0));
                    e.getValue().put("updatedByUserId", updatedByUserId == null ? null : updatedByUserId.toString());
                    e.getValue().put("updatedAt", Instant.now().toString());
                }
            }
        }
    }
}
