package com.campx.cadm.directory.assignment;

import com.campx.cadm.directory.config.DatabaseConnectionManager;
import com.campx.logger.CampXLogger;
import com.campx.logger.CampXLoggerFactory;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * CADM-04 authoritative HOD→department mapping reader.
 * <p>
 * Derives assignments from existing columns only (no duplicate CADM table):
 * {@code core.departments.head_employee_id} → {@code hrm.employees} → {@code iam.user_profiles}.
 * Isolation is by explicit tenant/college/user predicates (same pattern as ACD-01 D-02).
 */
public class HodDepartmentAssignmentRepository {

    private static final CampXLogger logger = CampXLoggerFactory.getLogger(HodDepartmentAssignmentRepository.class);

    private final DatabaseConnectionManager db;

    public HodDepartmentAssignmentRepository() {
        this(DatabaseConnectionManager.getInstance());
    }

    public HodDepartmentAssignmentRepository(DatabaseConnectionManager db) {
        this.db = db;
    }

    public HodDepartmentAssignment resolve(UUID tenantId, UUID collegeId, UUID userId) {
        if (tenantId == null || collegeId == null || userId == null) {
            return new HodDepartmentAssignment(tenantId, collegeId, userId,
                    null, null, HodDepartmentAssignment.Resolution.MISSING);
        }

        String sql =
                "SELECT d.id, d.status AS dept_status, e.status AS emp_status "
                        + "FROM core.departments d "
                        + "INNER JOIN hrm.employees e ON e.id = d.head_employee_id "
                        + "  AND e.tenant_id = d.tenant_id AND e.deleted_at IS NULL "
                        + "INNER JOIN iam.user_profiles up ON up.person_id = e.person_id "
                        + "  AND up.tenant_id = e.tenant_id AND up.deleted_at IS NULL "
                        + "WHERE d.tenant_id = ? "
                        + "  AND d.college_id = ? "
                        + "  AND up.id = ? "
                        + "  AND d.deleted_at IS NULL "
                        + "  AND d.head_employee_id IS NOT NULL "
                        + "ORDER BY d.code NULLS LAST, d.id";

        List<UUID> active = new ArrayList<UUID>();
        List<UUID> inactive = new ArrayList<UUID>();
        try (Connection conn = db.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setObject(1, tenantId);
            ps.setObject(2, collegeId);
            ps.setObject(3, userId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    UUID deptId = (UUID) rs.getObject("id");
                    if (deptId == null) {
                        continue;
                    }
                    String deptStatus = rs.getString("dept_status");
                    String empStatus = rs.getString("emp_status");
                    boolean deptActive = deptStatus == null || "ACTIVE".equalsIgnoreCase(deptStatus.trim());
                    boolean empActive = empStatus != null && "ACTIVE".equalsIgnoreCase(empStatus.trim());
                    if (deptActive && empActive) {
                        active.add(deptId);
                    } else {
                        inactive.add(deptId);
                    }
                }
            }
        } catch (SQLException e) {
            logger.error("CADM-04 HOD assignment query failed: {}", e.getMessage(), e);
            throw new HodAssignmentException(HodDepartmentAssignment.Resolution.MISSING);
        }

        HodDepartmentAssignment.Resolution resolution;
        if (active.size() == 1) {
            resolution = HodDepartmentAssignment.Resolution.RESOLVED;
        } else if (active.size() > 1) {
            resolution = HodDepartmentAssignment.Resolution.AMBIGUOUS;
        } else if (!inactive.isEmpty()) {
            resolution = HodDepartmentAssignment.Resolution.INACTIVE;
        } else {
            resolution = HodDepartmentAssignment.Resolution.MISSING;
        }
        return new HodDepartmentAssignment(tenantId, collegeId, userId, active, inactive, resolution);
    }
}
