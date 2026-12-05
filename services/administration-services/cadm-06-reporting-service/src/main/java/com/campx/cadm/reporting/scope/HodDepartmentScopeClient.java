package com.campx.cadm.reporting.scope;

import java.util.List;
import java.util.UUID;

/**
 * Resolves Head of Department (HOD / R08) department ids from ACD-01.
 * Plain language: ask Course Management which departments this person heads.
 */
public interface HodDepartmentScopeClient {

    /**
     * @return department UUIDs the caller heads; empty on miss/error (callers fail closed).
     */
    List<UUID> listDepartmentIds(UUID tenantId, UUID collegeId, UUID userId, String role);
}
