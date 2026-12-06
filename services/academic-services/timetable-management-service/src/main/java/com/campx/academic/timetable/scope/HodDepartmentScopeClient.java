package com.campx.academic.timetable.scope;

import java.util.UUID;

/**
 * ACD timetable (matrix ACD-09) consumption of CADM-04 HOD department assignment.
 */
public interface HodDepartmentScopeClient {

    /**
     * Resolve the single authorized department for an HOD actor.
     *
     * @throws HodDepartmentScopeException when missing, inactive, ambiguous, or unavailable
     */
    UUID requireAuthorizedDepartment(UUID tenantId, UUID collegeId, UUID userId, String role);
}
