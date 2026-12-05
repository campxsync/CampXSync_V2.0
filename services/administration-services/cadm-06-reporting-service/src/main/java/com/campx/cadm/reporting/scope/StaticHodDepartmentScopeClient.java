package com.campx.cadm.reporting.scope;

import java.util.Collections;
import java.util.List;
import java.util.UUID;

/**
 * Test double for HOD department scope. Plain language: pretend ACD-01 returned these departments.
 */
public final class StaticHodDepartmentScopeClient implements HodDepartmentScopeClient {

    private final List<UUID> departmentIds;
    private final boolean fail;

    public StaticHodDepartmentScopeClient(List<UUID> departmentIds) {
        this(departmentIds, false);
    }

    public StaticHodDepartmentScopeClient(List<UUID> departmentIds, boolean fail) {
        this.departmentIds = departmentIds == null
                ? Collections.<UUID>emptyList()
                : Collections.unmodifiableList(departmentIds);
        this.fail = fail;
    }

    public static StaticHodDepartmentScopeClient empty() {
        return new StaticHodDepartmentScopeClient(Collections.<UUID>emptyList(), false);
    }

    public static StaticHodDepartmentScopeClient failing() {
        return new StaticHodDepartmentScopeClient(Collections.<UUID>emptyList(), true);
    }

    public static StaticHodDepartmentScopeClient of(UUID... ids) {
        if (ids == null || ids.length == 0) {
            return empty();
        }
        java.util.ArrayList<UUID> list = new java.util.ArrayList<UUID>();
        for (int i = 0; i < ids.length; i++) {
            if (ids[i] != null) {
                list.add(ids[i]);
            }
        }
        return new StaticHodDepartmentScopeClient(list, false);
    }

    @Override
    public List<UUID> listDepartmentIds(UUID tenantId, UUID collegeId, UUID userId, String role) {
        if (fail) {
            return Collections.emptyList();
        }
        return departmentIds;
    }
}
