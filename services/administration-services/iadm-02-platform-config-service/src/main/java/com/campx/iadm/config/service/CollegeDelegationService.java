package com.campx.iadm.config.service;

import com.campx.iadm.config.config.DatabaseConnectionManager;
import com.campx.iadm.config.exception.InstituteAdminException;
import com.campx.iadm.config.exception.MalformedPayloadException;
import com.campx.iadm.config.exception.ResourceNotFoundException;
import com.campx.iadm.config.exception.UserProfileAccessDeniedException;
import com.campx.iadm.config.security.UserSecurityContext;
import com.campx.logger.CampXLogger;
import com.campx.logger.CampXLoggerFactory;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * IADM-02 college-setting delegation (addendum US-034…047).
 * Plain language: grant/revoke/renew/list/lookup for one college + one catalogue item.
 * Agreement §3.2: CampXLogger; no secrets in logs; mutations fail closed without durable audit.
 */
public class CollegeDelegationService {

    private static final CampXLogger logger = CampXLoggerFactory.getLogger(CollegeDelegationService.class);

    public static final int VALIDITY_DAYS = 90;
    public static final int EXPIRING_SOON_DAYS = 14;

    public static final String OUTCOME_DELEGATED_VALID = "DELEGATED_VALID";
    public static final String OUTCOME_NOT_DELEGATED = "NOT_DELEGATED";
    public static final String OUTCOME_AMBIGUOUS = "AMBIGUOUS";
    public static final String OUTCOME_EXPIRED = "EXPIRED";
    public static final String OUTCOME_REVOKED = "REVOKED";
    public static final String OUTCOME_LOOKUP_UNAVAILABLE = "LOOKUP_UNAVAILABLE";

    private final DatabaseConnectionManager db;

    public CollegeDelegationService() {
        this(DatabaseConnectionManager.getInstance());
    }

    public CollegeDelegationService(DatabaseConnectionManager db) {
        this.db = db;
    }

    public List<Map<String, Object>> listCatalogue(UserSecurityContext ctx) {
        return ctx.executeInTransaction(db, conn -> {
            requireViewOrGrant(conn, ctx);
            List<Map<String, Object>> out = new ArrayList<Map<String, Object>>();
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT item_key, label, kind, validation_rule "
                            + "FROM cfg.delegable_catalogue WHERE deleted_at IS NULL ORDER BY item_key")) {
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        Map<String, Object> row = new LinkedHashMap<String, Object>();
                        row.put("itemKey", rs.getString("item_key"));
                        row.put("label", rs.getString("label"));
                        row.put("kind", rs.getString("kind"));
                        row.put("validationRule", rs.getString("validation_rule"));
                        out.add(row);
                    }
                }
            }
            return out;
        });
    }

    public List<Map<String, Object>> listDelegations(UserSecurityContext ctx, String statusFilter,
                                                     String collegeIdFilter, String itemKeyFilter) {
        return ctx.executeInTransaction(db, conn -> {
            requireViewOrGrant(conn, ctx);
            boolean platform = isPlatformAdmin(conn, ctx);
            if (platform) {
                try (Statement elevate = conn.createStatement()) {
                    elevate.execute("RESET ROLE");
                }
            }
            StringBuilder sql = new StringBuilder(
                    "SELECT d.id, d.tenant_id, d.college_id, c.code AS college_code, c.name AS college_name, "
                            + "d.item_key, d.granted_by, d.granted_at, d.valid_from, d.valid_until, d.status, "
                            + "d.reason, d.renewed_from_id, d.revoked_at, d.revoke_reason "
                            + "FROM cfg.college_delegations d "
                            + "LEFT JOIN core.colleges c ON c.id = d.college_id AND c.deleted_at IS NULL "
                            + "WHERE d.deleted_at IS NULL ");
            List<Object> params = new ArrayList<Object>();
            if (!platform) {
                sql.append("AND d.tenant_id = ? ");
                params.add(ctx.getTenantId());
            }
            if (statusFilter != null && !statusFilter.trim().isEmpty()
                    && !"ALL".equalsIgnoreCase(statusFilter.trim())) {
                String sf = statusFilter.trim().toUpperCase(Locale.ROOT);
                if ("EXPIRED".equals(sf)) {
                    sql.append("AND d.status = 'ACTIVE' AND d.valid_until <= now() ");
                } else if ("ACTIVE".equals(sf)) {
                    sql.append("AND d.status = 'ACTIVE' AND d.valid_until > now() ");
                } else {
                    sql.append("AND d.status = ? ");
                    params.add(sf);
                }
            }
            if (collegeIdFilter != null && !collegeIdFilter.trim().isEmpty()) {
                sql.append("AND d.college_id = ?::uuid ");
                params.add(collegeIdFilter.trim());
            }
            if (itemKeyFilter != null && !itemKeyFilter.trim().isEmpty()) {
                sql.append("AND d.item_key = ? ");
                params.add(itemKeyFilter.trim());
            }
            sql.append("ORDER BY d.valid_until ASC, d.granted_at DESC");

            List<Map<String, Object>> out = new ArrayList<Map<String, Object>>();
            Instant soon = Instant.now().plus(EXPIRING_SOON_DAYS, ChronoUnit.DAYS);
            try (PreparedStatement ps = conn.prepareStatement(sql.toString())) {
                for (int i = 0; i < params.size(); i++) {
                    ps.setObject(i + 1, params.get(i));
                }
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        out.add(mapDelegation(rs, soon));
                    }
                }
            }
            return out;
        });
    }

    public Map<String, Object> grant(UserSecurityContext ctx, String collegeIdRaw, String itemKeyRaw,
                                     String reason, String correlationId) {
        final UUID collegeId = parseUuid(collegeIdRaw, "collegeId");
        final String itemKey = requireItemKey(itemKeyRaw);
        final String grantReason = requireReason(reason, "reason");
        return ctx.executeInTransaction(db, conn -> {
            requireGrant(conn, ctx);
            boolean platform = isPlatformAdmin(conn, ctx);
            if (platform) {
                // Platform operators may grant across institutes; college row RLS is tenant-scoped.
                try (Statement elevate = conn.createStatement()) {
                    elevate.execute("RESET ROLE");
                }
            }
            UUID tenantId = resolveCollegeTenant(conn, collegeId);
            assertInstituteScopeForMutation(conn, ctx, tenantId);

            // Lock wins even if somehow listed; check before catalogue membership.
            if (isLockedSetting(conn, itemKey)) {
                throw new InstituteAdminException(403, "IADM02_DELEGATION_LOCKED",
                        "This setting is locked by IADM policy and can never be delegated.");
            }
            if (!isOnCatalogue(conn, itemKey)) {
                throw new InstituteAdminException(400, "IADM02_DELEGATION_OFF_CATALOGUE",
                        "This item is not on the delegable catalogue and cannot be granted.");
            }
            if (hasActiveDelegation(conn, tenantId, collegeId, itemKey)) {
                throw new InstituteAdminException(409, "IADM02_DELEGATION_ALREADY_ACTIVE",
                        "An active delegation already exists for this college and item.");
            }

            Instant from = Instant.now();
            Instant until = from.plus(VALIDITY_DAYS, ChronoUnit.DAYS);
            UUID id = UUID.randomUUID();
            if (platform) {
                // Keep elevated insert for platform-wide grants (RLS WITH CHECK allows is_platform_admin).
            } else {
                ctx.applyClaimsAndRole(conn);
            }
            try (PreparedStatement ps = conn.prepareStatement(
                    "INSERT INTO cfg.college_delegations ("
                            + "id, tenant_id, college_id, item_key, granted_by, granted_at, "
                            + "valid_from, valid_until, status, reason, correlation_id, created_by) "
                            + "VALUES (?, ?, ?, ?, ?, now(), ?, ?, 'ACTIVE', ?, ?, ?)")) {
                ps.setObject(1, id);
                ps.setObject(2, tenantId);
                ps.setObject(3, collegeId);
                ps.setString(4, itemKey);
                ps.setObject(5, ctx.getUserId());
                ps.setTimestamp(6, Timestamp.from(from));
                ps.setTimestamp(7, Timestamp.from(until));
                ps.setString(8, grantReason);
                ps.setString(9, correlationId);
                ps.setObject(10, ctx.getUserId());
                ps.executeUpdate();
            }

            if (platform) {
                ctx.applyClaimsAndRole(conn);
            }
            appendDurableAudit(conn, ctx, tenantId, "IADM02_DELEGATION_GRANTED", "COLLEGE_DELEGATION",
                    id.toString(),
                    "Granted " + itemKey + " to college " + collegeId + " until " + until);

            Map<String, Object> out = new LinkedHashMap<String, Object>();
            out.put("delegationId", id.toString());
            out.put("tenantId", tenantId.toString());
            out.put("collegeId", collegeId.toString());
            out.put("itemKey", itemKey);
            out.put("status", "ACTIVE");
            out.put("validFrom", from.toString());
            out.put("validUntil", until.toString());
            out.put("validityDays", Integer.valueOf(VALIDITY_DAYS));
            out.put("schemaVersion", Integer.valueOf(1));
            logger.info("IADM-02 delegation granted id={} item={}", id, itemKey);
            return out;
        });
    }

    public Map<String, Object> revoke(UserSecurityContext ctx, UUID delegationId, String revokeReason) {
        final String reason = requireReason(revokeReason, "reason");
        return ctx.executeInTransaction(db, conn -> {
            requireRevoke(conn, ctx);
            Map<String, Object> existing = loadDelegation(conn, delegationId);
            UUID tenantId = UUID.fromString(String.valueOf(existing.get("tenantId")));
            assertInstituteScopeForMutation(conn, ctx, tenantId);
            if (!"ACTIVE".equals(String.valueOf(existing.get("status")))) {
                throw new InstituteAdminException(409, "IADM02_DELEGATION_NOT_ACTIVE",
                        "Only an active delegation can be revoked.");
            }
            try (PreparedStatement ps = conn.prepareStatement(
                    "UPDATE cfg.college_delegations SET status = 'REVOKED', revoked_at = now(), "
                            + "revoked_by = ?, revoke_reason = ?, updated_at = now(), updated_by = ?, "
                            + "row_version = row_version + 1 "
                            + "WHERE id = ? AND deleted_at IS NULL AND status = 'ACTIVE'")) {
                ps.setObject(1, ctx.getUserId());
                ps.setString(2, reason);
                ps.setObject(3, ctx.getUserId());
                ps.setObject(4, delegationId);
                if (ps.executeUpdate() != 1) {
                    throw new InstituteAdminException(409, "IADM02_DELEGATION_CONFLICT",
                            "Delegation could not be revoked (conflict).");
                }
            }
            appendDurableAudit(conn, ctx, tenantId, "IADM02_DELEGATION_REVOKED", "COLLEGE_DELEGATION",
                    delegationId.toString(),
                    "Revoked " + existing.get("itemKey") + " for college " + existing.get("collegeId"));
            Map<String, Object> out = new LinkedHashMap<String, Object>(existing);
            out.put("status", "REVOKED");
            out.put("revokeReason", reason);
            logger.info("IADM-02 delegation revoked id={}", delegationId);
            return out;
        });
    }

    public Map<String, Object> renew(UserSecurityContext ctx, UUID previousId, String reason,
                                     String correlationId) {
        final String grantReason = requireReason(reason, "reason");
        return ctx.executeInTransaction(db, conn -> {
            requireGrant(conn, ctx);
            Map<String, Object> previous = loadDelegation(conn, previousId);
            UUID tenantId = UUID.fromString(String.valueOf(previous.get("tenantId")));
            UUID collegeId = UUID.fromString(String.valueOf(previous.get("collegeId")));
            String itemKey = String.valueOf(previous.get("itemKey"));
            assertInstituteScopeForMutation(conn, ctx, tenantId);

            if (!isOnCatalogue(conn, itemKey)) {
                throw new InstituteAdminException(400, "IADM02_DELEGATION_OFF_CATALOGUE",
                        "This item is not on the delegable catalogue and cannot be renewed.");
            }
            if (isLockedSetting(conn, itemKey)) {
                throw new InstituteAdminException(403, "IADM02_DELEGATION_LOCKED",
                        "This setting is locked by IADM policy and can never be delegated.");
            }

            // Close prior active row (keep history) then insert a new 90-day grant linked to it.
            if ("ACTIVE".equals(String.valueOf(previous.get("status")))) {
                try (PreparedStatement ps = conn.prepareStatement(
                        "UPDATE cfg.college_delegations SET status = 'REVOKED', revoked_at = now(), "
                                + "revoked_by = ?, revoke_reason = ?, updated_at = now(), updated_by = ?, "
                                + "row_version = row_version + 1 "
                                + "WHERE id = ? AND deleted_at IS NULL AND status = 'ACTIVE'")) {
                    ps.setObject(1, ctx.getUserId());
                    ps.setString(2, "Superseded by renewal");
                    ps.setObject(3, ctx.getUserId());
                    ps.setObject(4, previousId);
                    ps.executeUpdate();
                }
            }

            Instant from = Instant.now();
            Instant until = from.plus(VALIDITY_DAYS, ChronoUnit.DAYS);
            UUID id = UUID.randomUUID();
            try (PreparedStatement ps = conn.prepareStatement(
                    "INSERT INTO cfg.college_delegations ("
                            + "id, tenant_id, college_id, item_key, granted_by, granted_at, "
                            + "valid_from, valid_until, status, reason, renewed_from_id, correlation_id, created_by) "
                            + "VALUES (?, ?, ?, ?, ?, now(), ?, ?, 'ACTIVE', ?, ?, ?, ?)")) {
                ps.setObject(1, id);
                ps.setObject(2, tenantId);
                ps.setObject(3, collegeId);
                ps.setString(4, itemKey);
                ps.setObject(5, ctx.getUserId());
                ps.setTimestamp(6, Timestamp.from(from));
                ps.setTimestamp(7, Timestamp.from(until));
                ps.setString(8, grantReason);
                ps.setObject(9, previousId);
                ps.setString(10, correlationId);
                ps.setObject(11, ctx.getUserId());
                ps.executeUpdate();
            }

            appendDurableAudit(conn, ctx, tenantId, "IADM02_DELEGATION_RENEWED", "COLLEGE_DELEGATION",
                    id.toString(),
                    "Renewed " + itemKey + " from " + previousId + " until " + until);

            Map<String, Object> out = new LinkedHashMap<String, Object>();
            out.put("delegationId", id.toString());
            out.put("renewedFromId", previousId.toString());
            out.put("tenantId", tenantId.toString());
            out.put("collegeId", collegeId.toString());
            out.put("itemKey", itemKey);
            out.put("status", "ACTIVE");
            out.put("validFrom", from.toString());
            out.put("validUntil", until.toString());
            out.put("validityDays", Integer.valueOf(VALIDITY_DAYS));
            out.put("schemaVersion", Integer.valueOf(1));
            logger.info("IADM-02 delegation renewed id={} from={}", id, previousId);
            return out;
        });
    }

    /**
     * CADM-01 lookup — institute/college from verified identity headers only.
     * Plain lookups are NOT audited (US-044 DEFAULT).
     */
    public Map<String, Object> lookup(UserSecurityContext ctx, UUID tenantId, UUID collegeId, String itemKeyRaw) {
        if (tenantId == null || collegeId == null) {
            return unavailable(itemKeyRaw, "Verified institute and college identity are required");
        }
        final String itemKey = itemKeyRaw == null ? "" : itemKeyRaw.trim();
        if (itemKey.isEmpty() || isWildcard(itemKey)) {
            return unavailable(itemKey, "Item key missing or invalid");
        }
        try {
            return ctx.executeInTransaction(db, conn -> {
                // CADM-01 / consumer path: institute + college are already verified by gateway headers.
                // Elevate so catalogue + college_delegations rows are visible; college roles' RLS
                // otherwise hides both and every lookup falsely becomes NOT_DELEGATED.
                // Identity authority remains the verified headers — never the request body.
                try (Statement elevate = conn.createStatement()) {
                    elevate.execute("RESET ROLE");
                }
                return evaluateLookup(conn, tenantId, collegeId, itemKey);
            });
        } catch (Exception e) {
            logger.warn("IADM-02 delegation lookup unavailable: {}", e.getMessage());
            return unavailable(itemKey, "Lookup unavailable");
        }
    }

    /**
     * Effective configuration for a college (US-037): value, source, scope, version, state.
     */
    public Map<String, Object> effectiveCollegeConfig(UserSecurityContext ctx, UUID tenantId, UUID collegeId) {
        if (tenantId == null || collegeId == null) {
            throw new InstituteAdminException(503, "IADM02_LOOKUP_UNAVAILABLE",
                    "Verified institute and college identity are required.");
        }
        return ctx.executeInTransaction(db, conn -> {
            if (isPlatformAdmin(conn, ctx)
                    || hasConsumerRead(conn, ctx)
                    || hasDelegationView(conn, ctx)
                    || hasEffectiveCollegeView(conn, ctx)) {
                // ok — R04/R05/R31 hold cfg.effective.college.view (view-only; no grant/revoke)
            } else {
                throw new InstituteAdminException(403, "IADM02_FORBIDDEN",
                        "You are not authorized to read college effective configuration.");
            }
            try (Statement elevate = conn.createStatement()) {
                elevate.execute("RESET ROLE");
            }

            Map<String, Object> active = loadActiveVersion(conn);
            List<Map<String, Object>> settings = new ArrayList<Map<String, Object>>();
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT setting_key, default_value::text, locked_against_college_change, allowed_scopes "
                            + "FROM cfg.setting_definitions WHERE deleted_at IS NULL ORDER BY setting_key")) {
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        String key = rs.getString("setting_key");
                        boolean locked = rs.getBoolean("locked_against_college_change");
                        Map<String, Object> row = new LinkedHashMap<String, Object>();
                        row.put("itemKey", key);
                        row.put("kind", "SETTING");
                        Object val = valueFromPayload(active, key);
                        if (val == null) {
                            val = stripJson(rs.getString("default_value"));
                        }
                        row.put("value", val);
                        row.put("sourceAuthority", "platform");
                        row.put("scope", "PLATFORM");
                        row.put("version", active.get("versionLabel") != null
                                ? active.get("versionLabel") : "not supplied");
                        if (locked) {
                            row.put("state", "Locked by IADM policy");
                        } else {
                            Map<String, Object> look = evaluateLookup(conn, tenantId, collegeId, key);
                            String outcome = String.valueOf(look.get("outcome"));
                            if (OUTCOME_DELEGATED_VALID.equals(outcome)) {
                                row.put("state", "College-managed");
                                row.put("sourceAuthority", "college");
                                row.put("scope", "COLLEGE");
                            } else if (OUTCOME_LOOKUP_UNAVAILABLE.equals(outcome)
                                    || OUTCOME_AMBIGUOUS.equals(outcome)) {
                                row.put("state", "Unavailable / delegation not confirmed");
                            } else {
                                row.put("state", "Inherited from IADM");
                            }
                            row.put("delegationOutcome", outcome);
                        }
                        settings.add(row);
                    }
                }
            }

            List<Map<String, Object>> profileFields = new ArrayList<Map<String, Object>>();
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT item_key, label, kind FROM cfg.delegable_catalogue "
                            + "WHERE deleted_at IS NULL AND kind = 'PROFILE_FIELD' ORDER BY item_key")) {
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        String key = rs.getString("item_key");
                        Map<String, Object> row = new LinkedHashMap<String, Object>();
                        row.put("itemKey", key);
                        row.put("label", rs.getString("label"));
                        row.put("kind", "PROFILE_FIELD");
                        row.put("value", "not supplied");
                        row.put("sourceAuthority", "college-profile");
                        row.put("scope", "COLLEGE");
                        row.put("version", "not supplied");
                        Map<String, Object> look = evaluateLookup(conn, tenantId, collegeId, key);
                        String outcome = String.valueOf(look.get("outcome"));
                        if (OUTCOME_DELEGATED_VALID.equals(outcome)) {
                            row.put("state", "College-managed");
                        } else {
                            row.put("state", "Unavailable / delegation not confirmed");
                        }
                        row.put("delegationOutcome", outcome);
                        profileFields.add(row);
                    }
                }
            }

            Map<String, Object> out = new LinkedHashMap<String, Object>();
            out.put("schemaVersion", Integer.valueOf(1));
            out.put("tenantId", tenantId.toString());
            out.put("collegeId", collegeId.toString());
            out.put("configVersionId", active.get("versionId"));
            out.put("configVersionLabel", active.get("versionLabel"));
            out.put("settings", settings);
            out.put("profileFields", profileFields);
            return out;
        });
    }

    // --- lookup evaluation ---

    private Map<String, Object> evaluateLookup(Connection conn, UUID tenantId, UUID collegeId, String itemKey)
            throws SQLException {
        Map<String, Object> out = new LinkedHashMap<String, Object>();
        out.put("itemKey", itemKey);
        out.put("tenantId", tenantId.toString());
        out.put("collegeId", collegeId.toString());
        out.put("schemaVersion", Integer.valueOf(1));

        if (!collegeBelongsToTenant(conn, tenantId, collegeId)) {
            out.put("outcome", OUTCOME_LOOKUP_UNAVAILABLE);
            out.put("reason", "College does not belong to the verified institute");
            return out;
        }

        boolean onCatalogue = isOnCatalogue(conn, itemKey);
        if (isLockedSetting(conn, itemKey)) {
            out.put("outcome", OUTCOME_NOT_DELEGATED);
            out.put("reason", "Locked by IADM policy");
            out.put("locked", Boolean.TRUE);
            return out;
        }

        List<Map<String, Object>> actives = new ArrayList<Map<String, Object>>();
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT id, status, valid_from, valid_until, item_key "
                        + "FROM cfg.college_delegations "
                        + "WHERE tenant_id = ? AND college_id = ? AND item_key = ? "
                        + "AND deleted_at IS NULL AND status = 'ACTIVE' "
                        + "ORDER BY granted_at DESC")) {
            ps.setObject(1, tenantId);
            ps.setObject(2, collegeId);
            ps.setString(3, itemKey);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Map<String, Object> row = new LinkedHashMap<String, Object>();
                    row.put("id", rs.getObject("id").toString());
                    row.put("status", rs.getString("status"));
                    Timestamp vf = rs.getTimestamp("valid_from");
                    Timestamp vu = rs.getTimestamp("valid_until");
                    row.put("validFrom", vf != null ? vf.toInstant().toString() : null);
                    row.put("validUntil", vu != null ? vu.toInstant().toString() : null);
                    actives.add(row);
                }
            }
        }

        if (actives.size() > 1) {
            out.put("outcome", OUTCOME_AMBIGUOUS);
            out.put("reason", "More than one active record for the same college and item");
            return out;
        }

        if (!actives.isEmpty() && !onCatalogue) {
            out.put("outcome", OUTCOME_AMBIGUOUS);
            out.put("reason", "Active record does not match the delegable catalogue");
            return out;
        }

        if (actives.isEmpty()) {
            // Prefer revoked/expired history over plain not-delegated when present
            Map<String, Object> latest = loadLatestAnyStatus(conn, tenantId, collegeId, itemKey);
            if (latest != null) {
                if ("REVOKED".equals(String.valueOf(latest.get("status")))) {
                    out.put("outcome", OUTCOME_REVOKED);
                    out.put("reason", "Delegation was revoked");
                    out.put("delegationId", latest.get("id"));
                    out.put("validFrom", latest.get("validFrom"));
                    out.put("validUntil", latest.get("validUntil"));
                    return out;
                }
            }
            if (!onCatalogue) {
                out.put("outcome", OUTCOME_NOT_DELEGATED);
                out.put("reason", "Item is not on the delegable catalogue");
                return out;
            }
            out.put("outcome", OUTCOME_NOT_DELEGATED);
            out.put("reason", "No delegation has been granted");
            return out;
        }

        Map<String, Object> active = actives.get(0);
        Instant until = Instant.parse(String.valueOf(active.get("validUntil")));
        Instant from = Instant.parse(String.valueOf(active.get("validFrom")));
        if (!until.isAfter(Instant.now())) {
            out.put("outcome", OUTCOME_EXPIRED);
            out.put("reason", "Delegation validity has ended");
            out.put("delegationId", active.get("id"));
            out.put("validFrom", from.toString());
            out.put("validUntil", until.toString());
            out.put("scope", "COLLEGE");
            return out;
        }

        out.put("outcome", OUTCOME_DELEGATED_VALID);
        out.put("reason", "Delegation is active and valid");
        out.put("delegationId", active.get("id"));
        out.put("validFrom", from.toString());
        out.put("validUntil", until.toString());
        out.put("scope", "COLLEGE");
        out.put("version", "not supplied");
        return out;
    }

    private Map<String, Object> unavailable(String itemKey, String reason) {
        Map<String, Object> out = new LinkedHashMap<String, Object>();
        out.put("outcome", OUTCOME_LOOKUP_UNAVAILABLE);
        out.put("itemKey", itemKey);
        out.put("reason", reason);
        out.put("schemaVersion", Integer.valueOf(1));
        return out;
    }

    // --- helpers ---

    private Map<String, Object> mapDelegation(ResultSet rs, Instant soonThreshold) throws SQLException {
        Map<String, Object> row = new LinkedHashMap<String, Object>();
        row.put("delegationId", rs.getObject("id").toString());
        row.put("tenantId", rs.getObject("tenant_id").toString());
        row.put("collegeId", rs.getObject("college_id").toString());
        row.put("collegeCode", rs.getString("college_code"));
        row.put("collegeName", rs.getString("college_name"));
        row.put("itemKey", rs.getString("item_key"));
        row.put("grantedBy", rs.getObject("granted_by").toString());
        Timestamp grantedAt = rs.getTimestamp("granted_at");
        Timestamp validFrom = rs.getTimestamp("valid_from");
        Timestamp validUntil = rs.getTimestamp("valid_until");
        row.put("grantedAt", grantedAt != null ? grantedAt.toInstant().toString() : null);
        row.put("validFrom", validFrom != null ? validFrom.toInstant().toString() : null);
        row.put("validUntil", validUntil != null ? validUntil.toInstant().toString() : null);
        String status = rs.getString("status");
        boolean expired = "ACTIVE".equals(status) && validUntil != null
                && !validUntil.toInstant().isAfter(Instant.now());
        String displayStatus = expired ? "EXPIRED" : status;
        row.put("status", displayStatus);
        row.put("reason", rs.getString("reason"));
        Object renewed = rs.getObject("renewed_from_id");
        row.put("renewedFromId", renewed != null ? renewed.toString() : null);
        Timestamp revokedAt = rs.getTimestamp("revoked_at");
        row.put("revokedAt", revokedAt != null ? revokedAt.toInstant().toString() : null);
        row.put("revokeReason", rs.getString("revoke_reason"));
        boolean expiringSoon = "ACTIVE".equals(displayStatus) && validUntil != null
                && !validUntil.toInstant().isAfter(soonThreshold);
        row.put("expiringSoon", Boolean.valueOf(expiringSoon));
        row.put("expiringSoonDays", Integer.valueOf(EXPIRING_SOON_DAYS));
        return row;
    }

    private Map<String, Object> loadDelegation(Connection conn, UUID id) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT id, tenant_id, college_id, item_key, granted_by, granted_at, valid_from, valid_until, "
                        + "status, reason, renewed_from_id "
                        + "FROM cfg.college_delegations WHERE id = ? AND deleted_at IS NULL")) {
            ps.setObject(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    throw new ResourceNotFoundException("Delegation was not found.");
                }
                Map<String, Object> row = new LinkedHashMap<String, Object>();
                row.put("delegationId", rs.getObject("id").toString());
                row.put("tenantId", rs.getObject("tenant_id").toString());
                row.put("collegeId", rs.getObject("college_id").toString());
                row.put("itemKey", rs.getString("item_key"));
                row.put("grantedBy", rs.getObject("granted_by").toString());
                Timestamp vf = rs.getTimestamp("valid_from");
                Timestamp vu = rs.getTimestamp("valid_until");
                row.put("validFrom", vf != null ? vf.toInstant().toString() : null);
                row.put("validUntil", vu != null ? vu.toInstant().toString() : null);
                row.put("status", rs.getString("status"));
                row.put("reason", rs.getString("reason"));
                Object renewed = rs.getObject("renewed_from_id");
                row.put("renewedFromId", renewed != null ? renewed.toString() : null);
                return row;
            }
        }
    }

    private Map<String, Object> loadLatestAnyStatus(Connection conn, UUID tenantId, UUID collegeId, String itemKey)
            throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT id, status, valid_from, valid_until FROM cfg.college_delegations "
                        + "WHERE tenant_id = ? AND college_id = ? AND item_key = ? AND deleted_at IS NULL "
                        + "ORDER BY granted_at DESC LIMIT 1")) {
            ps.setObject(1, tenantId);
            ps.setObject(2, collegeId);
            ps.setString(3, itemKey);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    return null;
                }
                Map<String, Object> row = new LinkedHashMap<String, Object>();
                row.put("id", rs.getObject("id").toString());
                row.put("status", rs.getString("status"));
                Timestamp vf = rs.getTimestamp("valid_from");
                Timestamp vu = rs.getTimestamp("valid_until");
                row.put("validFrom", vf != null ? vf.toInstant().toString() : null);
                row.put("validUntil", vu != null ? vu.toInstant().toString() : null);
                return row;
            }
        }
    }

    private boolean hasActiveDelegation(Connection conn, UUID tenantId, UUID collegeId, String itemKey)
            throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT 1 FROM cfg.college_delegations "
                        + "WHERE tenant_id = ? AND college_id = ? AND item_key = ? "
                        + "AND deleted_at IS NULL AND status = 'ACTIVE' LIMIT 1")) {
            ps.setObject(1, tenantId);
            ps.setObject(2, collegeId);
            ps.setString(3, itemKey);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        }
    }

    private boolean isOnCatalogue(Connection conn, String itemKey) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT 1 FROM cfg.delegable_catalogue WHERE item_key = ? AND deleted_at IS NULL")) {
            ps.setString(1, itemKey);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        }
    }

    private boolean isLockedSetting(Connection conn, String itemKey) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT locked_against_college_change FROM cfg.setting_definitions "
                        + "WHERE setting_key = ? AND deleted_at IS NULL")) {
            ps.setString(1, itemKey);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    return false;
                }
                return rs.getBoolean(1);
            }
        }
    }

    private UUID resolveCollegeTenant(Connection conn, UUID collegeId) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT tenant_id FROM core.colleges WHERE id = ? AND deleted_at IS NULL")) {
            ps.setObject(1, collegeId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    throw new ResourceNotFoundException("College was not found.");
                }
                return (UUID) rs.getObject(1);
            }
        }
    }

    private boolean collegeBelongsToTenant(Connection conn, UUID tenantId, UUID collegeId) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT 1 FROM core.colleges WHERE id = ? AND tenant_id = ? AND deleted_at IS NULL")) {
            ps.setObject(1, collegeId);
            ps.setObject(2, tenantId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        }
    }

    private void assertInstituteScopeForMutation(Connection conn, UserSecurityContext ctx, UUID collegeTenant)
            throws SQLException {
        if (isPlatformAdmin(conn, ctx)) {
            return;
        }
        if (ctx.getTenantId() == null || !ctx.getTenantId().equals(collegeTenant)) {
            throw new InstituteAdminException(403, "IADM02_DELEGATION_WRONG_INSTITUTE",
                    "You can only manage delegations for colleges in your own institute.");
        }
    }

    private void requireViewOrGrant(Connection conn, UserSecurityContext ctx) throws SQLException {
        if (isPlatformAdmin(conn, ctx)) {
            return;
        }
        try {
            ctx.checkPermission(conn, "cfg.delegation.view");
            return;
        } catch (UserProfileAccessDeniedException ignored) {
            /* try grant */
        }
        try {
            ctx.checkPermission(conn, "cfg.delegation.grant");
        } catch (UserProfileAccessDeniedException ex) {
            throw new InstituteAdminException(403, "IADM02_FORBIDDEN",
                    "You are not authorized to view college-setting delegations.");
        }
    }

    private void requireGrant(Connection conn, UserSecurityContext ctx) throws SQLException {
        denyCollegeAdminAndOthers(conn, ctx);
        if (isPlatformAdmin(conn, ctx)) {
            return;
        }
        try {
            ctx.checkPermission(conn, "cfg.delegation.grant");
        } catch (UserProfileAccessDeniedException ex) {
            throw new InstituteAdminException(403, "IADM02_FORBIDDEN",
                    "You are not authorized to grant college-setting delegations.");
        }
    }

    private void requireRevoke(Connection conn, UserSecurityContext ctx) throws SQLException {
        denyCollegeAdminAndOthers(conn, ctx);
        if (isPlatformAdmin(conn, ctx)) {
            return;
        }
        try {
            ctx.checkPermission(conn, "cfg.delegation.revoke");
        } catch (UserProfileAccessDeniedException ex) {
            throw new InstituteAdminException(403, "IADM02_FORBIDDEN",
                    "You are not authorized to revoke college-setting delegations.");
        }
    }

    private void denyCollegeAdminAndOthers(Connection conn, UserSecurityContext ctx) throws SQLException {
        String role = resolveTenantBusinessRole(conn, ctx);
        if ("COLLEGE_ADMIN".equals(role) || "R04".equals(role) || "ADMIN".equals(role)
                || "PRINCIPAL".equals(role) || "R05".equals(role)
                || "REGISTRAR".equals(role) || "R31".equals(role)
                || "AUDITOR".equals(role) || "R28".equals(role)) {
            throw new InstituteAdminException(403, "IADM02_DELEGATION_ROLE_DENIED",
                    "This role cannot grant, widen, extend or revoke college-setting delegations.");
        }
    }

    private String resolveTenantBusinessRole(Connection conn, UserSecurityContext ctx) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT upper(r.code) FROM iam.role_assignments ra "
                        + "JOIN iam.roles r ON r.id = ra.role_id "
                        + "WHERE ra.user_id = ? AND ra.deleted_at IS NULL "
                        + "ORDER BY ra.created_at DESC NULLS LAST LIMIT 1")) {
            ps.setObject(1, ctx.getUserId());
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return rs.getString(1);
                }
            }
        }
        return null;
    }

    private boolean isPlatformAdmin(Connection conn, UserSecurityContext ctx) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT role_code FROM plat.platform_admins "
                        + "WHERE user_id = ? AND status = 'ACTIVE' AND deleted_at IS NULL LIMIT 1")) {
            ps.setObject(1, ctx.getUserId());
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    return false;
                }
                String code = rs.getString(1);
                return "SUPER_ADMIN".equalsIgnoreCase(code)
                        || "PLATFORM_ADMIN".equalsIgnoreCase(code)
                        || "R01".equalsIgnoreCase(code);
            }
        }
    }

    private boolean hasConsumerRead(Connection conn, UserSecurityContext ctx) {
        try {
            ctx.checkPermission(conn, "cfg.consumer.read");
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private boolean hasEffectiveCollegeView(Connection conn, UserSecurityContext ctx) {
        try {
            ctx.checkPermission(conn, "cfg.effective.college.view");
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private boolean hasDelegationView(Connection conn, UserSecurityContext ctx) {
        try {
            ctx.checkPermission(conn, "cfg.delegation.view");
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private Map<String, Object> loadActiveVersion(Connection conn) throws SQLException {
        Map<String, Object> m = new LinkedHashMap<String, Object>();
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT id, version_label, payload::text FROM cfg.config_versions "
                        + "WHERE deleted_at IS NULL AND status = 'PUBLISHED' "
                        + "ORDER BY effective_from DESC LIMIT 1")) {
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    m.put("versionId", rs.getObject("id").toString());
                    m.put("versionLabel", rs.getString("version_label"));
                    m.put("payload", rs.getString("payload"));
                }
            }
        }
        return m;
    }

    private Object valueFromPayload(Map<String, Object> active, String key) {
        Object payload = active.get("payload");
        if (payload == null) {
            return null;
        }
        String json = String.valueOf(payload);
        String needle = "\"" + key + "\"";
        int i = json.indexOf(needle);
        if (i < 0) {
            return null;
        }
        int colon = json.indexOf(':', i + needle.length());
        if (colon < 0) {
            return null;
        }
        int start = colon + 1;
        while (start < json.length() && Character.isWhitespace(json.charAt(start))) {
            start++;
        }
        if (start >= json.length()) {
            return null;
        }
        if (json.charAt(start) == '"') {
            int end = json.indexOf('"', start + 1);
            return end > start ? json.substring(start + 1, end) : null;
        }
        int end = start;
        while (end < json.length() && ",}]".indexOf(json.charAt(end)) < 0) {
            end++;
        }
        String raw = json.substring(start, end).trim();
        try {
            return Integer.valueOf(raw);
        } catch (NumberFormatException e) {
            return raw;
        }
    }

    private static String stripJson(String raw) {
        if (raw == null) {
            return null;
        }
        String t = raw.trim();
        if (t.startsWith("\"") && t.endsWith("\"") && t.length() >= 2) {
            return t.substring(1, t.length() - 1);
        }
        return t;
    }

    private void appendDurableAudit(Connection conn, UserSecurityContext ctx, UUID tenantId,
                                    String action, String resourceType, String resourceId, String detail)
            throws SQLException {
        String detailJson = "{\"message\":\"" + escape(detail) + "\"}";
        UUID resourceUuid = null;
        try {
            resourceUuid = UUID.fromString(resourceId.trim());
        } catch (Exception ignored) {
            resourceUuid = null;
        }
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT audit.log_event(?, ?, ?, ?, ?, ?, 'INFO', NULL, ?::jsonb, NULL)")) {
            ps.setObject(1, tenantId);
            ps.setObject(2, ctx.getUserId());
            ps.setString(3, action);
            ps.setString(4, resourceType);
            ps.setObject(5, resourceUuid);
            ps.setString(6, "SUCCESS");
            ps.setString(7, detailJson);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next() || rs.getObject(1) == null) {
                    throw new SQLException("audit.log_event returned no id — mutation cannot succeed without durable audit");
                }
            }
        }
    }

    private static String escape(String s) {
        if (s == null) {
            return "";
        }
        return s.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    private static UUID parseUuid(String raw, String field) {
        if (raw == null || raw.trim().isEmpty()) {
            throw new MalformedPayloadException(field + " is required");
        }
        try {
            return UUID.fromString(raw.trim());
        } catch (IllegalArgumentException e) {
            throw new MalformedPayloadException(field + " must be a UUID");
        }
    }

    private static String requireItemKey(String raw) {
        if (raw == null || raw.trim().isEmpty()) {
            throw new MalformedPayloadException("itemKey is required");
        }
        String key = raw.trim();
        if (isWildcard(key)) {
            throw new InstituteAdminException(400, "IADM02_DELEGATION_WILDCARD",
                    "Wildcard or all-settings delegation is not allowed.");
        }
        return key;
    }

    private static boolean isWildcard(String key) {
        if (key == null) {
            return true;
        }
        String k = key.trim().toLowerCase(Locale.ROOT);
        return k.contains("*") || k.contains("%")
                || "all".equals(k) || "all_settings".equals(k) || "any".equals(k);
    }

    private static String requireReason(String raw, String field) {
        if (raw == null || raw.trim().isEmpty()) {
            throw new MalformedPayloadException(field + " is required");
        }
        return raw.trim();
    }
}
