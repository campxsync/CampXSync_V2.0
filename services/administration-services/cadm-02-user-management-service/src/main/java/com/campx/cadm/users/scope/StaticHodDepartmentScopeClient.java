package com.campx.cadm.users.scope;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

/**
 * Test / injectable HOD scope client. Fail-closed when {@code fail} is true.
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
                : Collections.unmodifiableList(new ArrayList<UUID>(departmentIds));
        this.fail = fail;
    }

    public static StaticHodDepartmentScopeClient empty() {
        return new StaticHodDepartmentScopeClient(Collections.<UUID>emptyList(), false);
    }

    public static StaticHodDepartmentScopeClient failing() {
        return new StaticHodDepartmentScopeClient(Collections.<UUID>emptyList(), true);
    }

    @Override
    public List<UUID> listDepartmentIds(UUID tenantId, UUID collegeId, UUID userId, String role) {
        if (fail) {
            return Collections.emptyList();
        }
        return departmentIds;
    }
}
