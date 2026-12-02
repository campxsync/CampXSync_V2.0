package com.campx.cadm.users.scope;

import java.util.List;
import java.util.UUID;

/**
 * CADM-02 → ACD-01 HOD department-scope contract (D-02 Option 1).
 * Fail-closed: callers must treat empty / error as no authorised departments.
 */
public interface HodDepartmentScopeClient {

    /**
     * @return department UUIDs the actor heads; empty on miss, timeout, or HTTP error
     */
    List<UUID> listDepartmentIds(UUID tenantId, UUID collegeId, UUID userId, String role);
}
