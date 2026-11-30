package com.campx.cadm.profile.service;

import com.campx.cadm.profile.config.DatabaseConnectionManager;
import com.campx.cadm.profile.delegation.DelegationLookup;
import com.campx.cadm.profile.delegation.DelegationLookupFactory;
import com.campx.cadm.profile.delegation.DelegationOutcome;
import com.campx.cadm.profile.delegation.DelegationResult;
import com.campx.cadm.profile.delegation.EffectiveConfigClient;
import com.campx.cadm.profile.delegation.HttpIadm02DelegationLookup;
import com.campx.cadm.profile.delegation.HttpIadm02EffectiveConfigClient;
import com.campx.cadm.profile.delegation.UnavailableDelegationLookup;
import com.campx.cadm.profile.security.Cadm01PermissionMatrix;
import com.campx.cadm.profile.security.UserSecurityContext;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * CADM-01 College Profile &amp; Configuration domain service.
 * Plain language: read college profile/config; edit website/email/phone only after a valid
 * IADM-02 delegation lookup; settings writes stay deferred (US-020).
 */
public class Cadm01DomainService {
    private final DatabaseConnectionManager db;
    private final DelegationLookup delegationLookup;
    private final EffectiveConfigClient effectiveConfigClient;

    public Cadm01DomainService() {
        this(DatabaseConnectionManager.getInstance(),
                DelegationLookupFactory.create(),
                HttpIadm02EffectiveConfigClient.createDefault());
    }

    public Cadm01DomainService(DatabaseConnectionManager db, DelegationLookup delegationLookup) {
        this(db, delegationLookup, new EffectiveConfigClient.Unavailable());
    }

    public Cadm01DomainService(DatabaseConnectionManager db, DelegationLookup delegationLookup,
                               EffectiveConfigClient effectiveConfigClient) {
        this.db = db == null ? DatabaseConnectionManager.getInstance() : db;
        this.delegationLookup = delegationLookup == null ? new UnavailableDelegationLookup() : delegationLookup;
        this.effectiveConfigClient = effectiveConfigClient == null
                ? new EffectiveConfigClient.Unavailable() : effectiveConfigClient;
    }

    public Map<String, Object> health() {
        Map<String, Object> out = new LinkedHashMap<String, Object>();
        out.put("status", "UP");
        out.put("service", "cadm-01-college-profile-service");
        out.put("port", Integer.valueOf(8107));
        out.put("prefix", "/api/v1/cadm/01");
        out.put("mode", "profile-writes-via-iadm02-delegation");
        out.put("delegationLookup", delegationLookup.getClass().getSimpleName());
        out.put("effectiveConfigClient", effectiveConfigClient.getClass().getSimpleName());
        out.put("delegableProfileFields", ProfileFieldValidation.DELEGABLE_PROFILE_FIELDS.toArray());
        return out;
    }

    private DelegationLookup lookupFor(UserSecurityContext ctx, String role) {
        if (delegationLookup instanceof HttpIadm02DelegationLookup) {
            return ((HttpIadm02DelegationLookup) delegationLookup).forActor(ctx.getUserId(), role);
        }
        return delegationLookup;
    }

    public Map<String, Object> overview(final UserSecurityContext ctx, final String role,
                                        final String selectedCollegeId, final String fault) {
        assertNoServiceFault(fault);
        assertNoAccessFault(fault);
        requireView(role, Cadm01PermissionMatrix.PROFILE_VIEW);
        final DelegationLookup lookup = lookupFor(ctx, role);
        return ctx.executeInTransaction(db, new UserSecurityContext.TransactionCallback<Map<String, Object>>() {
            @Override
            public Map<String, Object> execute(Connection conn) throws SQLException {
                Scope scope = resolveScope(conn, ctx, role, selectedCollegeId);
                boolean anyDelegated = false;
                for (String f : ProfileFieldValidation.DELEGABLE_PROFILE_FIELDS) {
                    if (lookup.lookup(scope.tenantId, scope.collegeId, f).permitsEdit()) {
                        anyDelegated = true;
                        break;
                    }
                }
                boolean canManage = Cadm01PermissionMatrix.allows(role, Cadm01PermissionMatrix.PROFILE_MANAGE)
                        && !Cadm01PermissionMatrix.isReadOnlyActor(role);
                Map<String, Object> out = new LinkedHashMap<String, Object>();
                out.put("actorRole", role);
                out.put("roleLabel", roleLabel(role));
                out.put("readOnly", Boolean.valueOf(!canManage || !anyDelegated));
                out.put("posture", Cadm01PermissionMatrix.isReadOnlyActor(role)
                        ? "View only"
                        : (anyDelegated
                        ? "Can manage delegated profile fields (website, email, phone when granted)"
                        : "No active profile-field delegation — edits blocked"));
                out.put("canEditProfile", Boolean.valueOf(canManage && anyDelegated));
                out.put("canEditSettings", Boolean.FALSE);
                out.put("canViewHistory", Boolean.valueOf(Cadm01PermissionMatrix.canViewHistory(role)));
                out.put("delegationState", anyDelegated
                        ? "College-managed (at least one profile field)"
                        : "Unavailable / delegation not confirmed");
                out.put("contractPending", Boolean.FALSE);
                out.put("collegeId", scope.collegeId.toString());
                out.put("collegeName", scope.collegeName);
                out.put("collegeCode", scope.collegeCode);
                out.put("tenantId", scope.tenantId.toString());
                out.put("contextSource", "verified identity and authoritative records");
                out.put("lastUpdatedAt", scope.updatedAt);
                out.put("showCollegeSelector", Boolean.valueOf(isInstitutionAdmin(role)));
                return out;
            }
        });
    }

    public Map<String, Object> profile(final UserSecurityContext ctx, final String role,
                                       final String selectedCollegeId, final String fault) {
        assertNoServiceFault(fault);
        assertNoAccessFault(fault);
        requireView(role, Cadm01PermissionMatrix.PROFILE_VIEW);
        final DelegationLookup lookup = lookupFor(ctx, role);
        return ctx.executeInTransaction(db, new UserSecurityContext.TransactionCallback<Map<String, Object>>() {
            @Override
            public Map<String, Object> execute(Connection conn) throws SQLException {
                Scope scope = resolveScope(conn, ctx, role, selectedCollegeId);
                return runPrivilegedRead(conn, new SqlWork<Map<String, Object>>() {
                    @Override
                    public Map<String, Object> execute(Connection privilegedConn) throws SQLException {
                        try (PreparedStatement ps = privilegedConn.prepareStatement(
                                "SELECT code, name, legal_name, status, email, phone, website, affiliating_university, "
                                        + "established_year, row_version, updated_at "
                                        + "FROM core.colleges WHERE id = ? AND tenant_id = ? AND deleted_at IS NULL")) {
                            ps.setObject(1, scope.collegeId);
                            ps.setObject(2, scope.tenantId);
                            try (ResultSet rs = ps.executeQuery()) {
                                if (!rs.next()) throw new IllegalStateException("CADM01_NOT_FOUND");
                                boolean canManage = Cadm01PermissionMatrix.allows(role, Cadm01PermissionMatrix.PROFILE_MANAGE)
                                        && !Cadm01PermissionMatrix.isReadOnlyActor(role);
                                List<Map<String, Object>> fields = fieldMeta(scope, lookup, canManage);
                                boolean anyEditable = false;
                                for (Map<String, Object> f : fields) {
                                    if ("editable".equals(String.valueOf(f.get("editability")))) {
                                        anyEditable = true;
                                        break;
                                    }
                                }
                                Map<String, Object> out = new LinkedHashMap<String, Object>();
                                out.put("collegeId", scope.collegeId.toString());
                                out.put("collegeCode", rs.getString("code"));
                                out.put("displayName", rs.getString("name"));
                                out.put("legalName", rs.getString("legal_name"));
                                out.put("status", rs.getString("status"));
                                out.put("email", rs.getString("email"));
                                out.put("phone", rs.getString("phone"));
                                out.put("website", rs.getString("website"));
                                out.put("affiliatingUniversity", rs.getString("affiliating_university"));
                                out.put("establishedYear", rs.getObject("established_year"));
                                out.put("currentVersion", rs.getObject("row_version"));
                                out.put("updatedAt", rs.getTimestamp("updated_at") == null
                                        ? null : rs.getTimestamp("updated_at").toInstant().toString());
                                out.put("readOnly", Boolean.valueOf(!anyEditable));
                                out.put("fields", fields);
                                out.put("editableReason", anyEditable
                                        ? "Delegated profile fields (website, email, phone) are editable when IADM confirms DELEGATED_VALID."
                                        : "No active IADM delegation for website, email or phone — CADM-01 fails closed (no edit).");
                                out.put("contractPending", Boolean.FALSE);
                                out.put("canEditProfile", Boolean.valueOf(anyEditable));
                                out.put("validationRules", "DEFAULT — see ProfileFieldValidation");
                                return out;
                            }
                        }
                    }
                });
            }
        });
    }

    public Map<String, Object> effectiveConfig(final UserSecurityContext ctx, final String role,
                                               final String selectedCollegeId, final String fault) {
        assertNoServiceFault(fault);
        assertNoAccessFault(fault);
        requireView(role, Cadm01PermissionMatrix.CONFIG_VIEW);
        final DelegationLookup lookup = lookupFor(ctx, role);
        return ctx.executeInTransaction(db, new UserSecurityContext.TransactionCallback<Map<String, Object>>() {
            @Override
            public Map<String, Object> execute(Connection conn) throws SQLException {
                Scope scope = resolveScope(conn, ctx, role, selectedCollegeId);
                List<Map<String, Object>> items = new ArrayList<Map<String, Object>>();
                boolean iadmAvailable = false;
                String composeReason = null;
                if (!isFault(fault, "empty")) {
                    Map<String, Object> iadm = effectiveConfigClient.readEffectiveConfig(
                            scope.tenantId, scope.collegeId, ctx.getUserId(), role);
                    iadmAvailable = Boolean.TRUE.equals(iadm.get("available"));
                    if (iadmAvailable) {
                        @SuppressWarnings("unchecked")
                        List<Map<String, Object>> settings =
                                (List<Map<String, Object>>) iadm.get("settings");
                        if (settings != null) {
                            for (Map<String, Object> s : settings) {
                                items.add(mapIadmSettingRow(s));
                            }
                        }
                    } else {
                        composeReason = String.valueOf(iadm.get("reason"));
                        // Fallback: compose Locked / Inherited / Unavailable from definitions + per-key lookup
                        items = composeFromDefinitions(conn, scope, lookup);
                    }
                }
                boolean anyCollegeManaged = false;
                for (Map<String, Object> row : items) {
                    if ("College-managed".equals(String.valueOf(row.get("state")))) {
                        anyCollegeManaged = true;
                        break;
                    }
                }
                Map<String, Object> out = new LinkedHashMap<String, Object>();
                out.put("collegeId", scope.collegeId.toString());
                out.put("items", items);
                out.put("readOnly", Boolean.TRUE);
                out.put("noDelegatedSettingsAvailable", Boolean.valueOf(!anyCollegeManaged));
                out.put("contractPending", Boolean.FALSE);
                out.put("iadmEffectiveConfigAvailable", Boolean.valueOf(iadmAvailable));
                if (composeReason != null) {
                    out.put("iadmEffectiveConfigNote", composeReason
                            + " — composed Locked/Inherited from definitions + live lookup.");
                }
                out.put("states", new String[]{
                        "College-managed", "Inherited from IADM",
                        "Locked by IADM policy", "Unavailable / delegation not confirmed"});
                return out;
            }
        });
    }

    private Map<String, Object> mapIadmSettingRow(Map<String, Object> s) {
        Map<String, Object> row = new LinkedHashMap<String, Object>();
        String key = firstString(s, "itemKey", "key");
        row.put("key", key);
        row.put("owner", "IADM");
        row.put("dataType", "not supplied");
        row.put("effectiveValue", s.get("value"));
        row.put("source", firstString(s, "sourceAuthority", "source"));
        row.put("scope", s.get("scope") == null ? "not supplied" : String.valueOf(s.get("scope")));
        row.put("version", s.get("version") == null ? "not supplied" : String.valueOf(s.get("version")));
        String state = s.get("state") == null
                ? "Unavailable / delegation not confirmed" : String.valueOf(s.get("state"));
        row.put("state", state);
        row.put("delegationOutcome", s.get("delegationOutcome"));
        row.put("editable", Boolean.valueOf("College-managed".equals(state)));
        row.put("reason", state);
        row.put("contractPending", Boolean.FALSE);
        return row;
    }

    private List<Map<String, Object>> composeFromDefinitions(Connection conn, Scope scope,
                                                             DelegationLookup lookup) throws SQLException {
        return runPrivilegedRead(conn, new SqlWork<List<Map<String, Object>>>() {
            @Override
            public List<Map<String, Object>> execute(Connection privilegedConn) throws SQLException {
                List<Map<String, Object>> rows = new ArrayList<Map<String, Object>>();
                try (PreparedStatement defs = privilegedConn.prepareStatement(
                        "SELECT setting_key, data_type, default_value, allowed_scopes, row_version, "
                                + "locked_against_college_change "
                                + "FROM cfg.setting_definitions WHERE deleted_at IS NULL ORDER BY setting_key")) {
                    try (ResultSet rs = defs.executeQuery()) {
                        while (rs.next()) {
                            String key = rs.getString("setting_key");
                            boolean locked = false;
                            try {
                                locked = rs.getBoolean("locked_against_college_change");
                            } catch (SQLException ignore) {
                                locked = false;
                            }
                            DelegationResult d = lookup.lookup(scope.tenantId, scope.collegeId, key);
                            Map<String, Object> row = new LinkedHashMap<String, Object>();
                            row.put("key", key);
                            row.put("owner", "IADM platform default");
                            row.put("dataType", rs.getString("data_type"));
                            row.put("effectiveValue", rs.getObject("default_value"));
                            row.put("source", "IADM platform default");
                            row.put("scope", rs.getObject("allowed_scopes") == null
                                    ? "not supplied" : String.valueOf(rs.getObject("allowed_scopes")));
                            row.put("version", rs.getObject("row_version"));
                            String state;
                            if (locked) {
                                state = "Locked by IADM policy";
                            } else if (d.permitsEdit()) {
                                state = "College-managed";
                            } else if (d.getOutcome() == DelegationOutcome.LOOKUP_UNAVAILABLE
                                    || d.getOutcome() == DelegationOutcome.AMBIGUOUS) {
                                state = "Unavailable / delegation not confirmed";
                            } else {
                                state = "Inherited from IADM";
                            }
                            row.put("state", state);
                            row.put("delegationOutcome", d.getOutcome().name());
                            row.put("editable", Boolean.FALSE);
                            row.put("reason", d.getReason());
                            row.put("contractPending", Boolean.FALSE);
                            rows.add(row);
                        }
                    }
                }
                return rows;
            }
        });
    }

    public Map<String, Object> listColleges(final UserSecurityContext ctx, final String role, final String fault) {
        assertNoServiceFault(fault);
        assertNoAccessFault(fault);
        if (!isInstitutionAdmin(role)) {
            throw new IllegalStateException("CADM01_SELECTOR_FORBIDDEN");
        }
        requireView(role, Cadm01PermissionMatrix.PROFILE_VIEW);
        return ctx.executeInTransaction(db, new UserSecurityContext.TransactionCallback<Map<String, Object>>() {
            @Override
            public Map<String, Object> execute(Connection conn) throws SQLException {
                List<Map<String, Object>> items = new ArrayList<Map<String, Object>>();
                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT id, code, name FROM plat.iadm01_list_colleges(?, NULL) ORDER BY name ASC")) {
                    ps.setObject(1, ctx.getTenantId());
                    try (ResultSet rs = ps.executeQuery()) {
                        while (rs.next()) {
                            Map<String, Object> row = new LinkedHashMap<String, Object>();
                            row.put("collegeId", rs.getObject("id").toString());
                            row.put("collegeCode", rs.getString("code"));
                            row.put("collegeName", rs.getString("name"));
                            items.add(row);
                        }
                    }
                }
                Map<String, Object> out = new LinkedHashMap<String, Object>();
                out.put("items", items);
                out.put("roleLabel", "View only");
                out.put("canEdit", Boolean.FALSE);
                out.put("note", "Selector limited to colleges of the actor's own institute; never grants edit.");
                return out;
            }
        });
    }

    public Map<String, Object> history(final UserSecurityContext ctx, final String role,
                                       final String selectedCollegeId, final String fault,
                                       final boolean revealValues) {
        assertNoServiceFault(fault);
        assertNoAccessFault(fault);
        if (!Cadm01PermissionMatrix.canViewHistory(role)) {
            throw new IllegalStateException("CADM01_HISTORY_FORBIDDEN");
        }
        return ctx.executeInTransaction(db, new UserSecurityContext.TransactionCallback<Map<String, Object>>() {
            @Override
            public Map<String, Object> execute(Connection conn) throws SQLException {
                Scope scope = resolveScope(conn, ctx, role, selectedCollegeId);
                List<Map<String, Object>> items = new ArrayList<Map<String, Object>>();
                boolean showValues = revealValues && Cadm01PermissionMatrix.canViewHistory(role);
                if (!isFault(fault, "empty")) {
                    try (PreparedStatement ps = conn.prepareStatement(
                            "SELECT id, event_time, principal_id, action, resource_type, resource_id, status, "
                                    + "correlation_id, detail::text "
                                    + "FROM audit.events WHERE tenant_id = ? AND action LIKE 'CADM01_%' "
                                    + "ORDER BY event_time DESC LIMIT 50")) {
                        ps.setObject(1, scope.tenantId);
                        try (ResultSet rs = ps.executeQuery()) {
                            while (rs.next()) {
                                Map<String, Object> row = new LinkedHashMap<String, Object>();
                                row.put("auditReference", rs.getObject("id") == null ? null : rs.getObject("id").toString());
                                row.put("time", rs.getTimestamp("event_time") == null
                                        ? null : rs.getTimestamp("event_time").toInstant().toString());
                                row.put("actor", rs.getObject("principal_id") == null
                                        ? null : rs.getObject("principal_id").toString());
                                row.put("item", rs.getString("action"));
                                row.put("outcome", rs.getString("status"));
                                row.put("changeSummary", rs.getString("action"));
                                row.put("resourceType", rs.getString("resource_type"));
                                row.put("resourceId", rs.getString("resource_id"));
                                row.put("correlationId", rs.getString("correlation_id"));
                                String detail = rs.getString("detail");
                                if (showValues && detail != null) {
                                    row.put("beforeValue", extractJsonField(detail, "beforeValue"));
                                    row.put("afterValue", extractJsonField(detail, "afterValue"));
                                    row.put("valuesRevealed", Boolean.TRUE);
                                } else {
                                    row.put("beforeValue", "hidden");
                                    row.put("afterValue", "hidden");
                                    row.put("valuesRevealed", Boolean.FALSE);
                                }
                                items.add(row);
                            }
                        }
                    }
                }
                Map<String, Object> out = new LinkedHashMap<String, Object>();
                out.put("collegeId", scope.collegeId.toString());
                out.put("items", items);
                out.put("beforeAfterVisible", Boolean.valueOf(showValues));
                out.put("source", "audit.events (shared audit; no CADM-01 history table)");
                return out;
            }
        });
    }

    public Map<String, Object> auditProbe(final UserSecurityContext ctx, final String role,
                                          final String outcome) {
        if (!Cadm01PermissionMatrix.allows(role, Cadm01PermissionMatrix.PROFILE_VIEW)
                && !Cadm01PermissionMatrix.allows(role, Cadm01PermissionMatrix.CONFIG_VIEW)) {
            throw new IllegalStateException("CADM01_FORBIDDEN");
        }
        return ctx.executeInTransaction(db, new UserSecurityContext.TransactionCallback<Map<String, Object>>() {
            @Override
            public Map<String, Object> execute(Connection conn) throws SQLException {
                String oc = outcome == null || outcome.trim().isEmpty() ? "success" : outcome.trim();
                UUID id = DurableAuditWriter.append(conn, ctx, ctx.getTenantId(),
                        DurableAuditWriter.ACTION_TEST_PROBE, "CADM01_TEST", null,
                        "CADM01_TEST_AUDIT_PROBE", oc);
                Map<String, Object> out = new LinkedHashMap<String, Object>();
                out.put("auditReference", id.toString());
                out.put("action", DurableAuditWriter.ACTION_TEST_PROBE);
                out.put("outcome", oc);
                out.put("note", "Test event only — no CADM-01 profile/setting data change.");
                return out;
            }
        });
    }

    public Map<String, Object> versionCheck(Map<String, Object> body) {
        Integer expected = body == null || body.get("expectedVersion") == null
                ? null : Integer.valueOf(String.valueOf(body.get("expectedVersion")));
        Integer current = body == null || body.get("currentVersion") == null
                ? null : Integer.valueOf(String.valueOf(body.get("currentVersion")));
        VersionCheck.Result r = VersionCheck.check(expected, current);
        Map<String, Object> out = new LinkedHashMap<String, Object>();
        out.put("accepted", Boolean.valueOf(r.accepted));
        out.put("code", r.code);
        out.put("detail", r.detail);
        out.put("winnerVersion", Integer.valueOf(r.winnerVersion));
        return out;
    }

    /**
     * CADM-01-US-018/019/021/022/023/024/029 — save a delegated profile field.
     */
    public Map<String, Object> saveProfileField(final UserSecurityContext ctx, final String role,
                                                final Map<String, Object> body, final String fault) {
        assertNoServiceFault(fault);
        if (Cadm01PermissionMatrix.isReadOnlyActor(role)
                || !Cadm01PermissionMatrix.allows(role, Cadm01PermissionMatrix.PROFILE_MANAGE)) {
            return resultPanel("blocked", null, null, null, null, null,
                    "CADM01_FORBIDDEN", "You are not authorized to edit college profile fields.", null);
        }
        final String field = body == null || body.get("field") == null
                ? null : String.valueOf(body.get("field")).trim().toLowerCase(Locale.ROOT);
        final String rawValue = body == null || body.get("value") == null
                ? "" : String.valueOf(body.get("value"));
        final String selectedCollegeId = body == null || body.get("selectedCollegeId") == null
                ? null : String.valueOf(body.get("selectedCollegeId"));
        Integer expectedVersion = null;
        if (body != null && body.get("expectedVersion") != null
                && !String.valueOf(body.get("expectedVersion")).trim().isEmpty()) {
            try {
                expectedVersion = Integer.valueOf(String.valueOf(body.get("expectedVersion")).trim());
            } catch (NumberFormatException e) {
                return resultPanel("validation", field, rawValue, null, null, null,
                        "CADM01_VERSION_REQUIRED", "A numeric version is required on every save attempt.", null);
            }
        }
        if (isFault(fault, "stale-version") || isFault(fault, "conflict")) {
            expectedVersion = Integer.valueOf(-1);
        }
        final boolean auditFault = isFault(fault, "audit-unavailable");
        if (auditFault) {
            DurableAuditWriter.setAuditUnavailableFault(true);
        }
        final Integer expected = expectedVersion;
        final DelegationLookup lookup = lookupFor(ctx, role);
        try {
            return ctx.executeInTransaction(db, new UserSecurityContext.TransactionCallback<Map<String, Object>>() {
                @Override
                public Map<String, Object> execute(Connection conn) throws SQLException {
                    Scope scope = resolveScope(conn, ctx, role, selectedCollegeId);

                    ProfileFieldValidation.Result validation = ProfileFieldValidation.validate(field, rawValue);
                    if (!validation.valid) {
                        DurableAuditWriter.append(conn, ctx, scope.tenantId,
                                DurableAuditWriter.ACTION_BLOCKED, "CADM01_PROFILE", scope.collegeId.toString(),
                                field == null ? "unknown" : field, "validation");
                        return resultPanel("validation", field, rawValue, null, null, null,
                                "CADM01_VALIDATION", validation.message, null);
                    }

                    // Load current row (privileged read of authorized college)
                    CurrentProfile current = runPrivilegedRead(conn, new SqlWork<CurrentProfile>() {
                        @Override
                        public CurrentProfile execute(Connection privilegedConn) throws SQLException {
                            try (PreparedStatement ps = privilegedConn.prepareStatement(
                                    "SELECT email, phone, website, row_version FROM core.colleges "
                                            + "WHERE id = ? AND tenant_id = ? AND deleted_at IS NULL")) {
                                ps.setObject(1, scope.collegeId);
                                ps.setObject(2, scope.tenantId);
                                try (ResultSet rs = ps.executeQuery()) {
                                    if (!rs.next()) {
                                        throw new IllegalStateException("CADM01_NOT_FOUND");
                                    }
                                    return new CurrentProfile(
                                            rs.getString("email"),
                                            rs.getString("phone"),
                                            rs.getString("website"),
                                            rs.getObject("row_version") == null
                                                    ? null : Integer.valueOf(rs.getInt("row_version")));
                                }
                            }
                        }
                    });

                    String previous = current.valueOf(validation.field);
                    VersionCheck.Result vcr = VersionCheck.check(expected, current.rowVersion);
                    if (!vcr.accepted) {
                        DurableAuditWriter.append(conn, ctx, scope.tenantId,
                                DurableAuditWriter.ACTION_BLOCKED, "CADM01_PROFILE", scope.collegeId.toString(),
                                validation.field, "conflict");
                        return resultPanel("conflict", validation.field, validation.normalizedValue, previous,
                                current.rowVersion, null, vcr.code, vcr.detail, null);
                    }

                    // Save-time re-check (US-021)
                    DelegationResult d = lookup.lookup(scope.tenantId, scope.collegeId, validation.field);
                    if (!d.permitsEdit()) {
                        DurableAuditWriter.append(conn, ctx, scope.tenantId,
                                DurableAuditWriter.ACTION_BLOCKED, "CADM01_PROFILE", scope.collegeId.toString(),
                                validation.field, "blocked");
                        return resultPanel("blocked", validation.field, validation.normalizedValue, previous,
                                current.rowVersion, null, "CADM01_NOT_DELEGATED",
                                "Save blocked — " + (d.getReason() == null
                                        ? "this field is not delegated to your college." : d.getReason()),
                                d.getOutcome().name());
                    }

                    // Refuse IADM-controlled / non-catalogue (US-022) — already gated by validation
                    String column = validation.field; // website|email|phone
                    Integer updated = runPrivilegedWrite(conn, new SqlWork<Integer>() {
                        @Override
                        public Integer execute(Connection privilegedConn) throws SQLException {
                            try (PreparedStatement ps = privilegedConn.prepareStatement(
                                    "UPDATE core.colleges SET " + column + " = ?, row_version = row_version + 1, "
                                            + "updated_at = NOW() "
                                            + "WHERE id = ? AND tenant_id = ? AND row_version = ? AND deleted_at IS NULL")) {
                                ps.setString(1, validation.normalizedValue);
                                ps.setObject(2, scope.collegeId);
                                ps.setObject(3, scope.tenantId);
                                ps.setInt(4, current.rowVersion.intValue());
                                return Integer.valueOf(ps.executeUpdate());
                            }
                        }
                    });
                    if (updated == null || updated.intValue() != 1) {
                        DurableAuditWriter.append(conn, ctx, scope.tenantId,
                                DurableAuditWriter.ACTION_BLOCKED, "CADM01_PROFILE", scope.collegeId.toString(),
                                validation.field, "conflict");
                        return resultPanel("conflict", validation.field, validation.normalizedValue, previous,
                                current.rowVersion, null, "CADM01_VERSION_CONFLICT",
                                "The data changed since you loaded it. Reload and try again.", null);
                    }

                    UUID auditId = DurableAuditWriter.append(conn, ctx, scope.tenantId,
                            DurableAuditWriter.ACTION_PROFILE_UPDATED, "CADM01_PROFILE",
                            scope.collegeId.toString(), validation.field, "success",
                            previous, validation.normalizedValue);

                    int newVersion = current.rowVersion.intValue() + 1;
                    return resultPanel("saved", validation.field, validation.normalizedValue, previous,
                            Integer.valueOf(newVersion), auditId.toString(), "OK",
                            "Profile field saved.", null);
                }
            });
        } catch (IllegalStateException ex) {
            if ("CADM01_AUDIT_UNAVAILABLE".equals(ex.getMessage())) {
                return resultPanel("technical", field, rawValue, null, null, null,
                        "CADM01_AUDIT_UNAVAILABLE",
                        "The change was not reported as successful because audit recording could not be confirmed.",
                        null);
            }
            if ("CADM01_SCOPE_DENIED".equals(ex.getMessage())) {
                return resultPanel("blocked", field, rawValue, null, null, null,
                        "CADM01_SCOPE_DENIED",
                        "You cannot open that college. Returning to a college you are allowed to see.", null);
            }
            throw ex;
        } finally {
            if (auditFault) {
                DurableAuditWriter.setAuditUnavailableFault(false);
            }
        }
    }

    public Map<String, Object> refuseSave(final UserSecurityContext ctx, final String role, final String item) {
        // US-020 deferred / US-022 — settings path never writes
        try {
            return ctx.executeInTransaction(db, new UserSecurityContext.TransactionCallback<Map<String, Object>>() {
                @Override
                public Map<String, Object> execute(Connection conn) throws SQLException {
                    UUID auditId = DurableAuditWriter.append(conn, ctx, ctx.getTenantId(),
                            DurableAuditWriter.ACTION_BLOCKED, "CADM01_SAVE", null,
                            item == null ? "unknown" : item, "blocked");
                    Map<String, Object> out = resultPanel("blocked", item, null, null, null, auditId.toString(),
                            "CADM01_SETTING_WRITE_DEFERRED",
                            "Delegated setting changes are deferred (US-020). Profile fields use /profile save.",
                            null);
                    out.put("saved", Boolean.FALSE);
                    return out;
                }
            });
        } catch (IllegalStateException ex) {
            if ("CADM01_AUDIT_UNAVAILABLE".equals(ex.getMessage())) {
                return resultPanel("technical", item, null, null, null, null,
                        "CADM01_AUDIT_UNAVAILABLE",
                        "The change was not reported as successful because audit recording could not be confirmed.",
                        null);
            }
            throw ex;
        }
    }

    private static Map<String, Object> resultPanel(String outcome, String field, String newValue,
                                                   String previousValue, Integer version,
                                                   String auditReference, String code, String message,
                                                   String delegationOutcome) {
        Map<String, Object> out = new LinkedHashMap<String, Object>();
        out.put("panel", "S06");
        out.put("outcome", outcome);
        out.put("saved", Boolean.valueOf("saved".equals(outcome)));
        out.put("field", field);
        out.put("newValue", newValue);
        out.put("previousValue", previousValue);
        out.put("currentVersion", version);
        out.put("auditReference", auditReference);
        out.put("code", code);
        out.put("detail", message);
        out.put("message", message);
        if (delegationOutcome != null) {
            out.put("delegationOutcome", delegationOutcome);
        }
        return out;
    }

    private List<Map<String, Object>> fieldMeta(Scope scope, DelegationLookup lookup, boolean canManage) {
        String[][] fields = new String[][]{
                {"collegeCode", "required"},
                {"displayName", "required"},
                {"legalName", "optional"},
                {"email", "optional"},
                {"phone", "optional"},
                {"website", "optional"},
                {"affiliatingUniversity", "optional"},
                {"establishedYear", "optional"}
        };
        List<Map<String, Object>> list = new ArrayList<Map<String, Object>>();
        for (String[] f : fields) {
            String name = f[0];
            DelegationResult d;
            if (ProfileFieldValidation.isDelegableProfileField(name)) {
                d = lookup.lookup(scope.tenantId, scope.collegeId, name);
            } else {
                d = new DelegationResult(DelegationOutcome.NOT_DELEGATED, name,
                        "Not in first delegable catalogue", null, null, false);
            }
            boolean editable = canManage && ProfileFieldValidation.isDelegableProfileField(name) && d.permitsEdit();
            Map<String, Object> row = new LinkedHashMap<String, Object>();
            row.put("name", name);
            row.put("requiredness", f[1]);
            row.put("editability", editable ? "editable" : "read-only");
            row.put("delegationOutcome", d.getOutcome().name());
            row.put("state", d.permitsEdit() ? "College-managed" : d.settingStateLabel());
            row.put("contractPending", Boolean.FALSE);
            list.add(row);
        }
        return list;
    }

    private Scope resolveScope(Connection conn, UserSecurityContext ctx, String role, String selectedCollegeId)
            throws SQLException {
        if (isInstitutionAdmin(role)) {
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT id, code, name, tenant_id, NULL::timestamptz AS updated_at "
                            + "FROM plat.iadm01_list_colleges(?, NULL) "
                            + "WHERE (?::uuid IS NULL OR id = ?::uuid) "
                            + "ORDER BY name ASC LIMIT 1")) {
                UUID requested = null;
                if (selectedCollegeId != null && !selectedCollegeId.trim().isEmpty()) {
                    try {
                        requested = UUID.fromString(selectedCollegeId.trim());
                    } catch (IllegalArgumentException e) {
                        throw new IllegalStateException("CADM01_SCOPE_DENIED");
                    }
                }
                ps.setObject(1, ctx.getTenantId());
                ps.setObject(2, requested);
                ps.setObject(3, requested);
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) throw new IllegalStateException("CADM01_SCOPE_DENIED");
                    return mapScope(rs);
                }
            }
        }
        if (ctx.getCollegeId() != null) {
            return runPrivilegedRead(conn, new SqlWork<Scope>() {
                @Override
                public Scope execute(Connection privilegedConn) throws SQLException {
                    try (PreparedStatement ps = privilegedConn.prepareStatement(
                            "SELECT id, code, name, tenant_id, updated_at FROM core.colleges "
                                    + "WHERE id = ? AND tenant_id = ? AND deleted_at IS NULL")) {
                        ps.setObject(1, ctx.getCollegeId());
                        ps.setObject(2, ctx.getTenantId());
                        try (ResultSet rs = ps.executeQuery()) {
                            if (rs.next()) {
                                if (selectedCollegeId != null && !selectedCollegeId.trim().isEmpty()) {
                                    try {
                                        UUID forged = UUID.fromString(selectedCollegeId.trim());
                                        if (!forged.equals(ctx.getCollegeId())) {
                                            throw new IllegalStateException("CADM01_SCOPE_DENIED");
                                        }
                                    } catch (IllegalArgumentException e) {
                                        throw new IllegalStateException("CADM01_SCOPE_DENIED");
                                    }
                                }
                                return mapScope(rs);
                            }
                        }
                    }
                    throw new IllegalStateException("CADM01_SCOPE_DENIED");
                }
            });
        }
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT up.tenant_id, COALESCE(up.college_id, ra.college_id) AS college_id, "
                        + "c.code, c.name, c.updated_at "
                        + "FROM iam.user_profiles up "
                        + "LEFT JOIN LATERAL ("
                        + "  SELECT ra2.college_id FROM iam.role_assignments ra2 "
                        + "  WHERE ra2.user_id = up.id AND ra2.tenant_id = up.tenant_id "
                        + "    AND ra2.deleted_at IS NULL AND ra2.college_id IS NOT NULL "
                        + "  ORDER BY ra2.created_at DESC LIMIT 1"
                        + ") ra ON TRUE "
                        + "JOIN core.colleges c ON c.id = COALESCE(up.college_id, ra.college_id) "
                        + "  AND c.deleted_at IS NULL "
                        + "WHERE up.id = ? AND up.tenant_id = ? AND up.deleted_at IS NULL")) {
            ps.setObject(1, ctx.getUserId());
            ps.setObject(2, ctx.getTenantId());
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) throw new IllegalStateException("CADM01_SCOPE_DENIED");
                if (selectedCollegeId != null && !selectedCollegeId.trim().isEmpty()) {
                    try {
                        UUID forged = UUID.fromString(selectedCollegeId.trim());
                        UUID bound = (UUID) rs.getObject("college_id");
                        if (!forged.equals(bound)) {
                            throw new IllegalStateException("CADM01_SCOPE_DENIED");
                        }
                    } catch (IllegalArgumentException e) {
                        throw new IllegalStateException("CADM01_SCOPE_DENIED");
                    }
                }
                return new Scope((UUID) rs.getObject("tenant_id"), (UUID) rs.getObject("college_id"),
                        rs.getString("code"), rs.getString("name"),
                        rs.getTimestamp("updated_at") == null ? null
                                : rs.getTimestamp("updated_at").toInstant().toString());
            }
        }
    }

    private Scope mapScope(ResultSet rs) throws SQLException {
        String updatedAt = null;
        try {
            if (rs.getTimestamp("updated_at") != null) {
                updatedAt = rs.getTimestamp("updated_at").toInstant().toString();
            }
        } catch (SQLException ignore) {
            // Some scope queries intentionally omit updated_at.
        }
        return new Scope((UUID) rs.getObject("tenant_id"), (UUID) rs.getObject("id"),
                rs.getString("code"), rs.getString("name"), updatedAt);
    }

    private interface SqlWork<T> {
        T execute(Connection conn) throws SQLException;
    }

    private <T> T runPrivilegedRead(Connection conn, SqlWork<T> work) throws SQLException {
        try (Statement resetRole = conn.createStatement()) {
            resetRole.execute("RESET ROLE");
        }
        try {
            return work.execute(conn);
        } finally {
            try (Statement setRole = conn.createStatement()) {
                setRole.execute("SET LOCAL ROLE authenticated");
            }
        }
    }

    private <T> T runPrivilegedWrite(Connection conn, SqlWork<T> work) throws SQLException {
        return runPrivilegedRead(conn, work);
    }

    private void requireView(String role, String key) {
        if (!Cadm01PermissionMatrix.allows(role, key)) {
            throw new IllegalStateException("CADM01_FORBIDDEN");
        }
    }

    private void assertNoServiceFault(String fault) {
        if (fault != null && "service".equalsIgnoreCase(fault.trim())) {
            throw new IllegalStateException("CADM01_SERVICE_UNAVAILABLE");
        }
    }

    private void assertNoAccessFault(String fault) {
        if (fault != null && "no-access".equalsIgnoreCase(fault.trim())) {
            throw new IllegalStateException("CADM01_SCOPE_DENIED");
        }
    }

    private boolean isFault(String fault, String expected) {
        return fault != null && expected.equalsIgnoreCase(fault.trim());
    }

    private boolean isInstitutionAdmin(String role) {
        if (role == null) return false;
        String n = role.trim().toUpperCase();
        return "INSTITUTION_ADMIN".equals(n) || "R03".equals(n);
    }

    private String roleLabel(String role) {
        if (isInstitutionAdmin(role)) return "Institution Admin — View only";
        if (role == null) return "Unknown";
        String n = role.trim().toUpperCase();
        if ("COLLEGE_ADMIN".equals(n) || "R04".equals(n)) {
            return "College Admin — Can manage delegated items";
        }
        if ("PRINCIPAL".equals(n) || "R05".equals(n)) return "Principal — View only";
        if ("REGISTRAR".equals(n) || "R31".equals(n)) return "Registrar — View only";
        return role;
    }

    private static String firstString(Map<String, Object> m, String a, String b) {
        if (m.get(a) != null) return String.valueOf(m.get(a));
        if (m.get(b) != null) return String.valueOf(m.get(b));
        return null;
    }

    private static String extractJsonField(String json, String field) {
        if (json == null) return null;
        String needle = "\"" + field + "\"";
        int idx = json.indexOf(needle);
        if (idx < 0) return null;
        int colon = json.indexOf(':', idx + needle.length());
        if (colon < 0) return null;
        int start = colon + 1;
        while (start < json.length() && Character.isWhitespace(json.charAt(start))) start++;
        if (start >= json.length() || json.charAt(start) != '"') return null;
        start++;
        StringBuilder sb = new StringBuilder();
        for (int i = start; i < json.length(); i++) {
            char c = json.charAt(i);
            if (c == '\\' && i + 1 < json.length()) {
                sb.append(json.charAt(i + 1));
                i++;
                continue;
            }
            if (c == '"') break;
            sb.append(c);
        }
        return sb.toString();
    }

    private static final class CurrentProfile {
        private final String email;
        private final String phone;
        private final String website;
        private final Integer rowVersion;

        private CurrentProfile(String email, String phone, String website, Integer rowVersion) {
            this.email = email;
            this.phone = phone;
            this.website = website;
            this.rowVersion = rowVersion;
        }

        private String valueOf(String field) {
            if ("email".equals(field)) return email;
            if ("phone".equals(field)) return phone;
            if ("website".equals(field)) return website;
            return null;
        }
    }

    private static final class Scope {
        private final UUID tenantId;
        private final UUID collegeId;
        private final String collegeCode;
        private final String collegeName;
        private final String updatedAt;

        private Scope(UUID tenantId, UUID collegeId, String collegeCode, String collegeName, String updatedAt) {
            this.tenantId = tenantId;
            this.collegeId = collegeId;
            this.collegeCode = collegeCode;
            this.collegeName = collegeName;
            this.updatedAt = updatedAt;
        }
    }
}
