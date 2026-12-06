package com.campx.cadm.directory.assignment;

import java.util.Collections;
import java.util.List;
import java.util.UUID;

/**
 * Authoritative HOD→department assignment snapshot owned by CADM-04.
 * Backed by {@code core.departments.head_employee_id} → {@code hrm.employees} → {@code iam.user_profiles}.
 */
public final class HodDepartmentAssignment {

    public enum Resolution {
        RESOLVED,
        MISSING,
        INACTIVE,
        AMBIGUOUS
    }

    private final UUID tenantId;
    private final UUID collegeId;
    private final UUID userId;
    private final List<UUID> activeDepartmentIds;
    private final List<UUID> inactiveDepartmentIds;
    private final Resolution resolution;

    public HodDepartmentAssignment(
            UUID tenantId,
            UUID collegeId,
            UUID userId,
            List<UUID> activeDepartmentIds,
            List<UUID> inactiveDepartmentIds,
            Resolution resolution) {
        this.tenantId = tenantId;
        this.collegeId = collegeId;
        this.userId = userId;
        this.activeDepartmentIds = activeDepartmentIds == null
                ? Collections.<UUID>emptyList()
                : Collections.unmodifiableList(activeDepartmentIds);
        this.inactiveDepartmentIds = inactiveDepartmentIds == null
                ? Collections.<UUID>emptyList()
                : Collections.unmodifiableList(inactiveDepartmentIds);
        this.resolution = resolution == null ? Resolution.MISSING : resolution;
    }

    public UUID getTenantId() {
        return tenantId;
    }

    public UUID getCollegeId() {
        return collegeId;
    }

    public UUID getUserId() {
        return userId;
    }

    public List<UUID> getActiveDepartmentIds() {
        return activeDepartmentIds;
    }

    public List<UUID> getInactiveDepartmentIds() {
        return inactiveDepartmentIds;
    }

    public Resolution getResolution() {
        return resolution;
    }

    public boolean isResolvedExactlyOne() {
        return resolution == Resolution.RESOLVED && activeDepartmentIds.size() == 1;
    }

    public UUID requireSingleDepartmentId() {
        if (!isResolvedExactlyOne()) {
            throw new HodAssignmentException(resolution);
        }
        return activeDepartmentIds.get(0);
    }
}
