package com.campx.academic.timetable.scope;

import com.campx.academic.timetable.exception.TimetableForbiddenException;
import com.campx.academic.timetable.security.UserSecurityContext;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Locale;
import java.util.UUID;

/**
 * Two-layer HOD timetable authorization (F2):
 * <ol>
 *   <li>RBAC permission ({@code acd09.*}) — whether the role may perform the operation</li>
 *   <li>Resource-level — whether the timetable resource belongs to the CADM-04 assigned department</li>
 * </ol>
 * Never trusts client-supplied department IDs as proof of authorization.
 */
public final class HodDepartmentAuthorization {

    private final HodDepartmentScopeClient scopeClient;

    public HodDepartmentAuthorization(HodDepartmentScopeClient scopeClient) {
        this.scopeClient = scopeClient != null ? scopeClient : new HttpCadm04HodDepartmentScopeClient();
    }

    public static boolean isHodRole(String role) {
        if (role == null || role.trim().isEmpty()) {
            return false;
        }
        String r = role.trim().toUpperCase(Locale.ROOT);
        return "HOD".equals(r) || "R08".equals(r) || "DEPARTMENT_HEAD".equals(r);
    }

    /**
     * For HOD actors, resolve the single authorized department via CADM-04.
     * Non-HOD roles return null (no department resource gate from this helper).
     */
    public UUID resolveAuthorizedDepartmentOrNull(UserSecurityContext context) {
        if (context == null || !isHodRole(context.getRole())) {
            return null;
        }
        if (context.getCollegeId() == null) {
            throw new TimetableForbiddenException(
                    "ACD_TIMETABLE_HOD_SCOPE_MISSING",
                    "College context is required to resolve Head of Department assignment.");
        }
        try {
            return scopeClient.requireAuthorizedDepartment(
                    context.getTenantId(), context.getCollegeId(), context.getUserId(), context.getRole());
        } catch (HodDepartmentScopeException ex) {
            throw new TimetableForbiddenException(ex.getErrorCode(), ex.getMessage());
        }
    }

    public void assertClientDepartmentNotTrusted(UUID authorizedDepartmentId, UUID clientDepartmentId) {
        if (authorizedDepartmentId == null) {
            return;
        }
        if (clientDepartmentId != null && !authorizedDepartmentId.equals(clientDepartmentId)) {
            throw new TimetableForbiddenException(
                    "ACD_TIMETABLE_HOD_DEPARTMENT_DENIED",
                    "Client-supplied departmentId is outside the Head of Department assignment. Access denied.");
        }
    }

    public void assertSubjectInDepartment(Connection conn, UUID tenantId, UUID subjectId, UUID authorizedDepartmentId)
            throws SQLException {
        if (authorizedDepartmentId == null) {
            return;
        }
        if (subjectId == null) {
            throw new TimetableForbiddenException(
                    "ACD_TIMETABLE_HOD_DEPARTMENT_DENIED",
                    "Subject is required to verify Head of Department department scope.");
        }
        String sql = "SELECT department_id FROM acd.subjects "
                + "WHERE id = ? AND tenant_id = ? AND deleted_at IS NULL";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setObject(1, subjectId);
            ps.setObject(2, tenantId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    throw new TimetableForbiddenException(
                            "ACD_TIMETABLE_HOD_DEPARTMENT_DENIED",
                            "Subject is not visible within Head of Department department scope.");
                }
                UUID dept = (UUID) rs.getObject("department_id");
                if (dept == null || !authorizedDepartmentId.equals(dept)) {
                    throw new TimetableForbiddenException(
                            "ACD_TIMETABLE_HOD_DEPARTMENT_DENIED",
                            "Subject belongs to another department. Head of Department access denied.");
                }
            }
        }
    }

    public void assertSectionInDepartment(Connection conn, UUID tenantId, UUID sectionId, UUID authorizedDepartmentId)
            throws SQLException {
        if (authorizedDepartmentId == null || sectionId == null) {
            return;
        }
        String sql = "SELECT p.department_id "
                + "FROM acd.course_sections sec "
                + "INNER JOIN acd.batches b ON b.id = sec.batch_id AND b.tenant_id = sec.tenant_id "
                + "INNER JOIN acd.programs p ON p.id = b.program_id AND p.tenant_id = b.tenant_id "
                + "WHERE sec.id = ? AND sec.tenant_id = ? AND sec.deleted_at IS NULL "
                + "  AND b.deleted_at IS NULL AND p.deleted_at IS NULL";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setObject(1, sectionId);
            ps.setObject(2, tenantId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    throw new TimetableForbiddenException(
                            "ACD_TIMETABLE_HOD_DEPARTMENT_DENIED",
                            "Section is not visible within Head of Department department scope.");
                }
                UUID dept = (UUID) rs.getObject("department_id");
                if (dept == null || !authorizedDepartmentId.equals(dept)) {
                    throw new TimetableForbiddenException(
                            "ACD_TIMETABLE_HOD_DEPARTMENT_DENIED",
                            "Section belongs to another department. Head of Department access denied.");
                }
            }
        }
    }

    public void assertEntryInDepartment(Connection conn, UUID tenantId, UUID entryId, UUID authorizedDepartmentId)
            throws SQLException {
        if (authorizedDepartmentId == null) {
            return;
        }
        if (entryId == null) {
            throw new TimetableForbiddenException(
                    "ACD_TIMETABLE_HOD_DEPARTMENT_DENIED",
                    "Entry id required for Head of Department department scope check.");
        }
        String sql = "SELECT sub.department_id AS subject_dept, p.department_id AS section_dept "
                + "FROM acd.timetable_entries tte "
                + "LEFT JOIN acd.subjects sub ON sub.id = tte.subject_id AND sub.tenant_id = tte.tenant_id "
                + "LEFT JOIN acd.course_sections sec ON sec.id = tte.section_id AND sec.tenant_id = tte.tenant_id "
                + "LEFT JOIN acd.batches b ON b.id = sec.batch_id AND b.tenant_id = sec.tenant_id "
                + "LEFT JOIN acd.programs p ON p.id = b.program_id AND p.tenant_id = b.tenant_id "
                + "WHERE tte.id = ? AND tte.tenant_id = ? AND tte.deleted_at IS NULL";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setObject(1, entryId);
            ps.setObject(2, tenantId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    throw new TimetableForbiddenException(
                            "ACD_TIMETABLE_HOD_DEPARTMENT_DENIED",
                            "Timetable entry is not visible within Head of Department department scope.");
                }
                UUID subjectDept = (UUID) rs.getObject("subject_dept");
                UUID sectionDept = (UUID) rs.getObject("section_dept");
                boolean ok = (subjectDept != null && authorizedDepartmentId.equals(subjectDept))
                        || (sectionDept != null && authorizedDepartmentId.equals(sectionDept));
                if (!ok) {
                    throw new TimetableForbiddenException(
                            "ACD_TIMETABLE_HOD_DEPARTMENT_DENIED",
                            "Timetable entry belongs to another department. Head of Department access denied.");
                }
            }
        }
    }
}
