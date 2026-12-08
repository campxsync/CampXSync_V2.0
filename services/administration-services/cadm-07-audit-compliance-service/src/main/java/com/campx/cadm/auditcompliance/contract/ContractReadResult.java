package com.campx.cadm.auditcompliance.contract;

import java.util.Collections;
import java.util.List;
import java.util.Map;

public final class ContractReadResult {

    public static final String STATUS_EMPTY = "EMPTY";
    public static final String STATUS_UNAVAILABLE = "UNAVAILABLE";
    public static final String STATUS_OK = "OK";

    public final String sourceStatus;
    public final String message;
    public final List<Map<String, Object>> items;
    public final int totalItems;
    public final boolean httpSuccess;

    public ContractReadResult(String sourceStatus, String message, List<Map<String, Object>> items, int totalItems, boolean httpSuccess) {
        this.sourceStatus = sourceStatus;
        this.message = message;
        this.items = items == null ? Collections.<Map<String, Object>>emptyList() : items;
        this.totalItems = totalItems;
        this.httpSuccess = httpSuccess;
    }

    public static ContractReadResult empty(String message) {
        return new ContractReadResult(STATUS_EMPTY, message, Collections.<Map<String, Object>>emptyList(), 0, true);
    }

    public static ContractReadResult unavailable(String message) {
        return new ContractReadResult(STATUS_UNAVAILABLE, message, Collections.<Map<String, Object>>emptyList(), 0, false);
    }

    public static ContractReadResult ok(List<Map<String, Object>> items, int totalItems, String message) {
        return new ContractReadResult(STATUS_OK, message, items, totalItems, true);
    }
}