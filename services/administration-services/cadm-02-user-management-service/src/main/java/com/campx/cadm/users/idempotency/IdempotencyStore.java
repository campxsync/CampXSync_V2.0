package com.campx.cadm.users.idempotency;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * CADM-02-US-013 in-process idempotency ledger.
 * Durable audit still records the first successful attempt; retries resume from this store
 * without duplicating Auth calls or inventing a second audit table.
 */
public final class IdempotencyStore {

    private final ConcurrentHashMap<String, Map<String, Object>> completed =
            new ConcurrentHashMap<String, Map<String, Object>>();

    public static String key(String operation, String idempotencyRef) {
        if (operation == null || idempotencyRef == null) {
            throw new IllegalArgumentException("operation and idempotencyRef required");
        }
        String op = operation.trim();
        String idem = idempotencyRef.trim();
        if (op.isEmpty() || idem.isEmpty()) {
            throw new IllegalArgumentException("operation and idempotencyRef required");
        }
        return op + "::" + idem;
    }

    public Map<String, Object> findCompleted(String operation, String idempotencyRef) {
        Map<String, Object> hit = completed.get(key(operation, idempotencyRef));
        if (hit == null) return null;
        return Collections.unmodifiableMap(new LinkedHashMap<String, Object>(hit));
    }

    public void rememberCompleted(String operation, String idempotencyRef, Map<String, Object> result) {
        if (result == null) return;
        Map<String, Object> copy = new LinkedHashMap<String, Object>(result);
        copy.put("resumed", Boolean.FALSE);
        completed.put(key(operation, idempotencyRef), copy);
    }

    public int size() {
        return completed.size();
    }

    public void clear() {
        completed.clear();
    }
}
