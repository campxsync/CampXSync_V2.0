package com.campx.cadm.users.repository;

import com.campx.cadm.users.exception.ProfileVersionConflictException;
import com.campx.cadm.users.model.UserProfileRecord;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Reuses {@code iam.user_profiles} — no parallel profile table, no credential columns.
 */
public class PostgresUserProfileRepository implements UserProfileRepository {

    /** Safe projection only — never password/token/secret/invite columns (none exist on this table). */
    public static final String SAFE_SELECT_COLUMNS =
            "id, tenant_id, college_id, department_id, person_id, email, full_name, username, status, row_version";

    /**
     * Staff/faculty DEFAULT list (US-016): college-scoped profiles excluding active
     * STUDENT / PARENT / GUARDIAN role assignments. Account-category column remains OWNER-OPEN.
     */
    public static final String LIST_BY_COLLEGE_SQL =
            "SELECT up.id, up.tenant_id, up.college_id, up.department_id, up.person_id, "
                    + "up.email, up.full_name, up.username, up.status, up.row_version "
                    + "FROM iam.user_profiles up "
                    + "WHERE up.tenant_id = ? AND up.college_id = ? AND up.deleted_at IS NULL "
                    + "AND NOT EXISTS ("
                    + "  SELECT 1 FROM iam.role_assignments ra "
                    + "  INNER JOIN iam.roles r ON r.id = ra.role_id "
                    + "  WHERE ra.user_id = up.id AND ra.deleted_at IS NULL "
                    + "    AND (ra.valid_to IS NULL OR ra.valid_to > now()) "
                    + "    AND upper(coalesce(r.code, r.name)) IN ("
                    + "      'STUDENT','R25','PARENT','GUARDIAN','R26','R27'"
                    + "    )"
                    + ") "
                    + "ORDER BY up.full_name ASC, up.email ASC";

    public static final String FIND_BY_ID_SQL =
            "SELECT " + SAFE_SELECT_COLUMNS + " FROM iam.user_profiles "
                    + "WHERE id = ? AND tenant_id = ? AND college_id = ? AND deleted_at IS NULL";

    public static final String FIND_BY_EMAIL_SQL =
            "SELECT " + SAFE_SELECT_COLUMNS + " FROM iam.user_profiles "
                    + "WHERE tenant_id = ? AND college_id = ? AND lower(email) = lower(?) AND deleted_at IS NULL "
                    + "LIMIT 1";

    /** US-021 — EXISTS only; no college/tenant columns in the result set. */
    public static final String EMAIL_EXISTS_ANYWHERE_SQL =
            "SELECT EXISTS ("
                    + "SELECT 1 FROM iam.user_profiles "
                    + "WHERE lower(email) = lower(?) AND deleted_at IS NULL"
                    + ")";

    public static final String INSERT_INVITE_SQL =
            "INSERT INTO iam.user_profiles "
                    + "(id, tenant_id, college_id, email, full_name, username, status, preferences, created_by, updated_by) "
                    + "VALUES (?, ?, ?, ?, ?, ?, 'ACTIVE', CAST(? AS jsonb), ?, ?) "
                    + "RETURNING " + SAFE_SELECT_COLUMNS;

    public static final String UPDATE_DISPLAY_SQL =
            "UPDATE iam.user_profiles SET full_name = ?, username = ?, "
                    + "updated_at = now(), updated_by = ?, row_version = row_version + 1 "
                    + "WHERE id = ? AND tenant_id = ? AND college_id = ? AND deleted_at IS NULL "
                    + "AND row_version = ? "
                    + "RETURNING " + SAFE_SELECT_COLUMNS;

    public static final String UPDATE_STATUS_SQL =
            "UPDATE iam.user_profiles SET status = ?, "
                    + "updated_at = now(), updated_by = ?, row_version = row_version + 1 "
                    + "WHERE id = ? AND tenant_id = ? AND college_id = ? AND deleted_at IS NULL "
                    + "RETURNING " + SAFE_SELECT_COLUMNS;

    @Override
    public List<UserProfileRecord> listByCollege(Connection conn, UUID tenantId, UUID collegeId) throws SQLException {
        List<UserProfileRecord> out = new ArrayList<UserProfileRecord>();
        try (PreparedStatement ps = conn.prepareStatement(LIST_BY_COLLEGE_SQL)) {
            ps.setObject(1, tenantId);
            ps.setObject(2, collegeId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    out.add(mapRow(rs));
                }
            }
        }
        return out;
    }

    @Override
    public UserProfileRecord findById(Connection conn, UUID tenantId, UUID collegeId, UUID profileId)
            throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(FIND_BY_ID_SQL)) {
            ps.setObject(1, profileId);
            ps.setObject(2, tenantId);
            ps.setObject(3, collegeId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    return null;
                }
                return mapRow(rs);
            }
        }
    }

    @Override
    public UserProfileRecord findByEmail(Connection conn, UUID tenantId, UUID collegeId, String email)
            throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(FIND_BY_EMAIL_SQL)) {
            ps.setObject(1, tenantId);
            ps.setObject(2, collegeId);
            ps.setString(3, email);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    return null;
                }
                return mapRow(rs);
            }
        }
    }

    @Override
    public boolean emailExistsAnywhere(Connection conn, String email) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(EMAIL_EXISTS_ANYWHERE_SQL)) {
            ps.setString(1, email);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() && rs.getBoolean(1);
            }
        }
    }

    @Override
    public UserProfileRecord insertInviteProfile(
            Connection conn,
            UUID tenantId,
            UUID collegeId,
            UUID profileId,
            String email,
            String fullName,
            String intendedCategory,
            UUID createdBy) throws SQLException {
        String category = intendedCategory == null ? "" : intendedCategory.trim().toLowerCase();
        String prefs = "{\"cadm02IntendedCategory\":\"" + escapeJson(category) + "\",\"cadm02Invite\":true}";
        String username = email == null ? null : email.trim().toLowerCase();
        try (PreparedStatement ps = conn.prepareStatement(INSERT_INVITE_SQL)) {
            ps.setObject(1, profileId);
            ps.setObject(2, tenantId);
            ps.setObject(3, collegeId);
            ps.setString(4, email.trim().toLowerCase());
            ps.setString(5, fullName.trim());
            ps.setString(6, username);
            ps.setString(7, prefs);
            ps.setObject(8, createdBy);
            ps.setObject(9, createdBy);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    throw new SQLException("invite insert returned no row");
                }
                return mapRow(rs);
            }
        }
    }

    private static String escapeJson(String s) {
        if (s == null) return "";
        return s.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    @Override
    public UserProfileRecord updateDisplayFields(
            Connection conn,
            UUID tenantId,
            UUID collegeId,
            UUID profileId,
            String fullName,
            String username,
            int expectedVersion,
            UUID updatedBy) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(UPDATE_DISPLAY_SQL)) {
            ps.setString(1, fullName);
            ps.setString(2, username);
            ps.setObject(3, updatedBy);
            ps.setObject(4, profileId);
            ps.setObject(5, tenantId);
            ps.setObject(6, collegeId);
            ps.setInt(7, expectedVersion);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    Integer current = readCurrentVersion(conn, tenantId, collegeId, profileId);
                    throw new ProfileVersionConflictException(expectedVersion, current);
                }
                return mapRow(rs);
            }
        }
    }

    @Override
    public UserProfileRecord updateAccountStatus(
            Connection conn,
            UUID tenantId,
            UUID collegeId,
            UUID profileId,
            String status,
            UUID updatedBy) throws SQLException {
        String normalized = status == null ? "" : status.trim().toUpperCase();
        if (!"ACTIVE".equals(normalized) && !"INACTIVE".equals(normalized)) {
            throw new SQLException("unsupported account status");
        }
        try (PreparedStatement ps = conn.prepareStatement(UPDATE_STATUS_SQL)) {
            ps.setString(1, normalized);
            ps.setObject(2, updatedBy);
            ps.setObject(3, profileId);
            ps.setObject(4, tenantId);
            ps.setObject(5, collegeId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    throw new SQLException("account status update matched no row");
                }
                return mapRow(rs);
            }
        }
    }

    private static Integer readCurrentVersion(Connection conn, UUID tenantId, UUID collegeId, UUID profileId)
            throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT row_version FROM iam.user_profiles "
                        + "WHERE id = ? AND tenant_id = ? AND college_id = ? AND deleted_at IS NULL")) {
            ps.setObject(1, profileId);
            ps.setObject(2, tenantId);
            ps.setObject(3, collegeId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    return null;
                }
                return Integer.valueOf(rs.getInt(1));
            }
        }
    }

    private static UserProfileRecord mapRow(ResultSet rs) throws SQLException {
        return new UserProfileRecord(
                (UUID) rs.getObject("id"),
                (UUID) rs.getObject("tenant_id"),
                (UUID) rs.getObject("college_id"),
                (UUID) rs.getObject("department_id"),
                (UUID) rs.getObject("person_id"),
                rs.getString("email"),
                rs.getString("full_name"),
                rs.getString("username"),
                rs.getString("status"),
                rs.getInt("row_version"));
    }
}
