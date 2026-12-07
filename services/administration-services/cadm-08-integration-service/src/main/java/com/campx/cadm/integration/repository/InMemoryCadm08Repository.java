package com.campx.cadm.integration.repository;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;

public class InMemoryCadm08Repository implements Cadm08Repository {

    private final List<Map<String, Object>> history = new CopyOnWriteArrayList<Map<String, Object>>();

    @Override
    public boolean hasPermission(Connection conn, String permissionCode) {
        return true;
    }

    @Override
    public void insertOperationHistory(
            Connection conn,
            UUID operationId,
            UUID tenantId,
            UUID collegeId,
            UUID actorUserId,
            String actorRole,
            String operationKind,
            String contractCode,
            String outcome,
            String correlationId,
            String errorCode) {
        Map<String, Object> row = new LinkedHashMap<String, Object>();
        row.put("operationId", operationId.toString());
        row.put("tenantId", tenantId.toString());
        row.put("collegeId", collegeId.toString());
        row.put("actorUserId", actorUserId.toString());
        row.put("actorRole", actorRole);
        row.put("operationKind", operationKind);
        row.put("contractCode", contractCode);
        row.put("outcome", outcome);
        row.put("correlationId", correlationId);
        row.put("errorCode", errorCode);
        history.add(row);
    }

    @Override
    public List<Map<String, Object>> listOperationHistory(
            Connection conn,
            UUID tenantId,
            UUID collegeId,
            UUID ownActorUserIdOrNull,
            int limit,
            int offset) {
        List<Map<String, Object>> out = new ArrayList<Map<String, Object>>();
        for (Map<String, Object> row : history) {
            if (!tenantId.toString().equals(row.get("tenantId"))) continue;
            if (!collegeId.toString().equals(row.get("collegeId"))) continue;
            if (ownActorUserIdOrNull != null
                    && !ownActorUserIdOrNull.toString().equals(row.get("actorUserId"))) {
                continue;
            }
            out.add(row);
            if (out.size() >= limit) break;
        }
        return Collections.unmodifiableList(out);
    }
}
