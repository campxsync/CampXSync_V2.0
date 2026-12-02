package com.campx.cadm.users.service;

import com.campx.cadm.users.audit.DisplayEditAuditSequence;
import com.campx.cadm.users.audit.DurableAuditWriter;
import com.campx.cadm.users.audit.ExternalAuthCallGate;
import com.campx.cadm.users.audit.InviteAuditSequence;
import com.campx.cadm.users.audit.SharedAuditHistoryReader;
import com.campx.cadm.users.audit.SharedAuditPort;
import com.campx.cadm.users.auth.AdapterBackedAuthGate;
import com.campx.cadm.users.auth.Cadm02SupabaseAuthAdapter;
import com.campx.cadm.users.config.DatabaseConnectionManager;
import com.campx.cadm.users.idempotency.IdempotencyStore;
import com.campx.cadm.users.idempotency.IdempotentOperations;
import com.campx.cadm.users.model.UserProfileRecord;
import com.campx.cadm.users.repository.PostgresUserProfileRepository;
import com.campx.cadm.users.repository.UserProfileRepository;
import com.campx.cadm.users.scope.HodDepartmentScopeClient;
import com.campx.cadm.users.scope.HttpHodDepartmentScopeClient;
import com.campx.cadm.users.security.AccountActionGuardrails;
import com.campx.cadm.users.security.Cadm02ContactMask;
import com.campx.cadm.users.security.Cadm02PermissionDeniedException;
import com.campx.cadm.users.security.Cadm02PermissionMatrix;
import com.campx.cadm.users.security.CollegeScopeGuard;
import com.campx.cadm.users.security.GatewayHmacVerifier;
import com.campx.cadm.users.security.HandoverGate;
import com.campx.cadm.users.security.UserSecurityContext;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * CADM-02 domain service. US-007 health; US-008 scope; US-010 profile reuse.
 */
public class Cadm02DomainService {

    /** US-021 — identical copy for same-college, other-college, and other-institute collisions. */
    public static final String NEUTRAL_EMAIL_REFUSAL =
            "This email cannot be used.";
    public static final String EMAIL_UNAVAILABLE_CODE = "CADM02_EMAIL_EXISTS";

    public static final String ACD01_DEPARTMENT_SCOPE_SOURCE =
            "GET /api/v1/courses/hod-department-scope (ACD-01; core.departments.head_employee_id → hrm.employees → iam.user_profiles)";

    private final DatabaseConnectionManager db;
    private final UserProfileRepository profiles;
    private final InviteAuditSequence inviteSequence;
    private final DisplayEditAuditSequence displayEditSequence;
    private final ExternalAuthCallGate authGate;
    private final Cadm02SupabaseAuthAdapter authAdapter;
    private final AdapterBackedAuthGate adapterGate;
    private final IdempotencyStore idempotencyStore;
    private final HodDepartmentScopeClient hodDepartmentScopeClient;

    public Cadm02DomainService() {
        this(DatabaseConnectionManager.getInstance(), new PostgresUserProfileRepository(),
                new Cadm02SupabaseAuthAdapter(), new IdempotencyStore(), new HttpHodDepartmentScopeClient());
    }

    public Cadm02DomainService(DatabaseConnectionManager db, UserProfileRepository profiles) {
        this(db, profiles, new Cadm02SupabaseAuthAdapter(), new IdempotencyStore(), new HttpHodDepartmentScopeClient());
    }

    public Cadm02DomainService(DatabaseConnectionManager db, UserProfileRepository profiles,
                               Cadm02SupabaseAuthAdapter authAdapter, IdempotencyStore idempotencyStore) {
        this(db, profiles, authAdapter, idempotencyStore, new HttpHodDepartmentScopeClient());
    }

    public Cadm02DomainService(DatabaseConnectionManager db, UserProfileRepository profiles,
                               Cadm02SupabaseAuthAdapter authAdapter, IdempotencyStore idempotencyStore,
                               HodDepartmentScopeClient hodDepartmentScopeClient) {
        this.db = db;
        this.profiles = profiles == null ? new PostgresUserProfileRepository() : profiles;
        this.authAdapter = authAdapter == null ? new Cadm02SupabaseAuthAdapter() : authAdapter;
        this.adapterGate = new AdapterBackedAuthGate(this.authAdapter);
        this.authGate = this.adapterGate;
        this.idempotencyStore = idempotencyStore == null ? new IdempotencyStore() : idempotencyStore;
        this.inviteSequence = new InviteAuditSequence(new SharedAuditPort(), this.authGate, this.idempotencyStore);
        this.displayEditSequence = new DisplayEditAuditSequence(new SharedAuditPort(), this.idempotencyStore);
        this.hodDepartmentScopeClient = hodDepartmentScopeClient == null
                ? new HttpHodDepartmentScopeClient() : hodDepartmentScopeClient;
    }

    /** Test constructor with injectable Auth gate (RecordingStub). */
    public Cadm02DomainService(DatabaseConnectionManager db, UserProfileRepository profiles,
                               ExternalAuthCallGate authGate, IdempotencyStore idempotencyStore) {
        this(db, profiles, authGate, idempotencyStore, new HttpHodDepartmentScopeClient());
    }

    /** Test constructor with injectable Auth gate and HOD scope client. */
    public Cadm02DomainService(DatabaseConnectionManager db, UserProfileRepository profiles,
                               ExternalAuthCallGate authGate, IdempotencyStore idempotencyStore,
                               HodDepartmentScopeClient hodDepartmentScopeClient) {
        this.db = db;
        this.profiles = profiles == null ? new PostgresUserProfileRepository() : profiles;
        this.authAdapter = new Cadm02SupabaseAuthAdapter("", "", false);
        this.adapterGate = new AdapterBackedAuthGate(this.authAdapter);
        this.authGate = authGate == null ? this.adapterGate : authGate;
        this.idempotencyStore = idempotencyStore == null ? new IdempotencyStore() : idempotencyStore;
        this.inviteSequence = new InviteAuditSequence(new SharedAuditPort(), this.authGate, this.idempotencyStore);
        this.displayEditSequence = new DisplayEditAuditSequence(new SharedAuditPort(), this.idempotencyStore);
        this.hodDepartmentScopeClient = hodDepartmentScopeClient == null
                ? new HttpHodDepartmentScopeClient() : hodDepartmentScopeClient;
    }

    public IdempotencyStore getIdempotencyStore() {
        return idempotencyStore;
    }

    public Cadm02SupabaseAuthAdapter getAuthAdapter() {
        return authAdapter;
    }

    public Map<String, Object> authCapabilities() {
        return authAdapter.capabilities();
    }

    public Map<String, Object> health() {
        Map<String, Object> out = new LinkedHashMap<String, Object>();
        out.put("status", "UP");
        out.put("service", "cadm-02-user-management-service");
        out.put("port", Integer.valueOf(8108));
        out.put("prefix", "/api/v1/cadm/02");
        out.put("profileStore", "iam.user_profiles");
        return out;
    }

    public CollegeScopeGuard.Scope requireScope(
            GatewayHmacVerifier.VerificationResult auth,
            String clientClaimedCollegeId,
            boolean handoverCompleted) {
        return CollegeScopeGuard.resolve(
                auth.getUserId(),
                auth.getTenantId(),
                auth.getCollegeId(),
                auth.getUserRole(),
                clientClaimedCollegeId,
                handoverCompleted);
    }

    /**
     * Authoritative IADM-01 signal — never inferred from accounts or invitations (US-011).
     */
    public boolean isHandoverCompleted(GatewayHmacVerifier.VerificationResult auth) {
        UUID tenant = parseUuidOrNull(auth.getTenantId());
        UUID college = parseUuidOrNull(auth.getCollegeId());
        if (tenant == null || college == null) {
            return false;
        }
        UUID actor = parseUuidOrNull(auth.getUserId());
        if (actor == null) {
            actor = UUID.fromString(UserSecurityContext.DEFAULT_PLATFORM_ADMIN_ID);
        }
        final UUID tenantId = tenant;
        final UUID collegeId = college;
        UserSecurityContext ctx = new UserSecurityContext(actor, tenant, college);
        Boolean done = ctx.executeInTransaction(db, new UserSecurityContext.TransactionCallback<Boolean>() {
            @Override
            public Boolean execute(java.sql.Connection conn) throws java.sql.SQLException {
                return Boolean.valueOf(HandoverGate.isCompleted(conn, tenantId, collegeId));
            }
        });
        return done != null && done.booleanValue();
    }

    private static UUID parseUuidOrNull(String raw) {
        if (raw == null || raw.trim().isEmpty()) return null;
        try {
            return UUID.fromString(raw.trim());
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /**
     * Runtime authorization via {@code iam.has_permission} (DB grants). Role-name matrix is not authority.
     */
    public void requireDbPermission(CollegeScopeGuard.Scope scope, String permissionCode) {
        if (scope.tenantId == null || scope.userId == null) {
            throw new Cadm02PermissionDeniedException(permissionCode);
        }
        UserSecurityContext ctx = new UserSecurityContext(scope.userId, scope.tenantId, scope.collegeId);
        ctx.executeInTransaction(db, new UserSecurityContext.TransactionCallback<Void>() {
            @Override
            public Void execute(java.sql.Connection conn) throws java.sql.SQLException {
                ctx.requirePermission(conn, permissionCode);
                return null;
            }
        });
    }

    /**
     * US-018 / US-032 manage writes: re-check manage key on every mutation.
     * Read-only roles refused immediately; manage actors missing the live grant are
     * {@link com.campx.cadm.users.security.Cadm02AuthorityRevokedException} (authority withdrawn).
     * Every refuse records {@code CADM02_ACTION_BLOCKED} (best effort).
     */
    public void requireManagePermission(CollegeScopeGuard.Scope scope, String operationRef) {
        if (scope == null) {
            throw new Cadm02PermissionDeniedException(Cadm02PermissionMatrix.USERS_MANAGE);
        }
        // Fail closed for non-manage actors (R05/R31/R08/R28/unknown) before irreversible work.
        if (!Cadm02PermissionMatrix.canManage(scope.role)) {
            recordActionBlocked(scope, operationRef);
            throw new Cadm02PermissionDeniedException(Cadm02PermissionMatrix.USERS_MANAGE);
        }
        try {
            // US-032 — identity/scope already revalidated at controller; re-check live DB grant here.
            requireDbPermission(scope, Cadm02PermissionMatrix.USERS_MANAGE);
        } catch (Cadm02PermissionDeniedException denied) {
            recordActionBlocked(scope, operationRef);
            throw new com.campx.cadm.users.security.Cadm02AuthorityRevokedException(
                    Cadm02PermissionMatrix.USERS_MANAGE);
        }
    }

    /** Last blocked operation ref (unit-test probe; never a secret). */
    private volatile String lastBlockedOperationRef;

    public String getLastBlockedOperationRef() {
        return lastBlockedOperationRef;
    }

    public void recordActionBlocked(CollegeScopeGuard.Scope scope, String operationRef) {
        final String op = operationRef == null || operationRef.trim().isEmpty() ? "manage" : operationRef.trim();
        lastBlockedOperationRef = op;
        if (scope == null || scope.tenantId == null || scope.userId == null || db == null) {
            return;
        }
        try {
            UserSecurityContext ctx = new UserSecurityContext(scope.userId, scope.tenantId, scope.collegeId);
            ctx.executeInTransaction(db, new UserSecurityContext.TransactionCallback<Void>() {
                @Override
                public Void execute(java.sql.Connection conn) throws java.sql.SQLException {
                    DurableAuditWriter.writeBlocked(
                            conn,
                            ctx,
                            scope.tenantId,
                            scope.collegeId == null ? scope.userId.toString() : scope.collegeId.toString(),
                            op,
                            "operationRef,actorId,collegeId");
                    return null;
                }
            });
        } catch (RuntimeException ignored) {
            // Best effort — refusal still stands.
        }
    }

    public Map<String, Object> overview(CollegeScopeGuard.Scope scope) {
        return overview(scope, true);
    }

    /** S01 overview — college context, viewer posture, handover state (US-015). */
    public Map<String, Object> overview(CollegeScopeGuard.Scope scope, boolean handoverCompleted) {
        Map<String, Object> out = new LinkedHashMap<String, Object>();
        out.put("service", "cadm-02-user-management-service");
        out.put("collegeId", scope.collegeId.toString());
        out.put("tenantId", scope.tenantId == null ? null : scope.tenantId.toString());
        out.put("collegeName", loadCollegeName(scope));
        out.put("viewerRole", scope.role);
        out.put("viewerPosture", postureLabel(scope.role));
        out.put("viewerReadOnly", Boolean.valueOf(Cadm02PermissionMatrix.isReadOnlyActor(scope.role)));
        out.put("viewerLimitedScope", Boolean.valueOf(Cadm02PermissionMatrix.isLimitedViewActor(scope.role)));
        out.put("handoverCompleted", Boolean.valueOf(handoverCompleted));
        out.put("administrationAvailable", Boolean.valueOf(handoverCompleted));
        if (!handoverCompleted) {
            out.put("administrationPrerequisite",
                    "College user administration is available only after the first College Admin handover is completed.");
        }
        out.put("contextSource", "verified identity and authoritative records");
        out.put("roleAssignmentAvailable", Boolean.FALSE);
        out.put("roleAssignmentMessage", "Role assignment is not available yet.");
        out.put("release1Screens", Arrays.asList(
                "overview", "userList", "accountDetails", "invite", "accountAction", "history"));
        out.put("unavailableScreens", Collections.singletonList("roleAssignment"));
        out.put("profileStore", "iam.user_profiles");
        if (handoverCompleted) {
            List<Map<String, Object>> items = listUserMaps(scope);
            out.put("itemCount", Integer.valueOf(items.size()));
            out.put("items", items);
        } else {
            out.put("itemCount", Integer.valueOf(0));
            out.put("items", Collections.emptyList());
        }
        return out;
    }

    private String loadCollegeName(CollegeScopeGuard.Scope scope) {
        if (scope.tenantId == null || scope.collegeId == null) {
            return null;
        }
        UserSecurityContext ctx = new UserSecurityContext(scope.userId, scope.tenantId, scope.collegeId);
        return ctx.executeInTransaction(db, new UserSecurityContext.TransactionCallback<String>() {
            @Override
            public String execute(java.sql.Connection conn) throws java.sql.SQLException {
                try (java.sql.PreparedStatement ps = conn.prepareStatement(
                        "SELECT name FROM core.colleges WHERE id = ? AND tenant_id = ? AND deleted_at IS NULL")) {
                    ps.setObject(1, scope.collegeId);
                    ps.setObject(2, scope.tenantId);
                    try (java.sql.ResultSet rs = ps.executeQuery()) {
                        if (rs.next()) {
                            return rs.getString(1);
                        }
                    }
                }
                return null;
            }
        });
    }

    private static String postureLabel(String role) {
        if (Cadm02PermissionMatrix.canManage(role)) {
            return "Manage";
        }
        if (Cadm02PermissionMatrix.isLimitedViewActor(role)) {
            return "Limited view";
        }
        if (Cadm02PermissionMatrix.canView(role)) {
            return "View only";
        }
        return "No access";
    }

    public Map<String, Object> listUsers(CollegeScopeGuard.Scope scope) {
        Map<String, Object> out = new LinkedHashMap<String, Object>();
        out.put("collegeId", scope.collegeId.toString());
        out.put("collegeName", loadCollegeName(scope));
        out.put("profileStore", "iam.user_profiles");
        out.put("viewerPosture", postureLabel(scope.role));
        out.put("viewerReadOnly", Boolean.valueOf(
                Cadm02PermissionMatrix.isReadOnlyActor(scope.role)
                        || Cadm02PermissionMatrix.isLimitedViewActor(scope.role)));
        out.put("viewerLimitedScope", Boolean.valueOf(Cadm02PermissionMatrix.isLimitedViewActor(scope.role)));
        out.put("accountCategoryStatus", "OWNER-OPEN");
        out.put("includedScope", "staff_faculty_default");
        out.put("excludedRoles", Arrays.asList("STUDENT", "PARENT", "GUARDIAN"));
        out.put("filterableFields", Arrays.asList("fullName", "email", "status", "username"));
        out.put("contactMask", Cadm02PermissionMatrix.isLimitedViewActor(scope.role)
                ? "DEFAULT first-local-char***@domain"
                : "none");
        // US-019: ACD-01 HOD department-scope contract (D-02 Option 1). Fail-closed when empty.
        out.put("departmentScopeSource", Cadm02PermissionMatrix.isLimitedViewActor(scope.role)
                ? ACD01_DEPARTMENT_SCOPE_SOURCE
                : "college");
        List<Map<String, Object>> items = listUserMaps(scope);
        out.put("itemCount", Integer.valueOf(items.size()));
        out.put("items", items);
        if (Cadm02PermissionMatrix.isLimitedViewActor(scope.role) && items.isEmpty()) {
            out.put("emptyReason", "NO_AUTHORISED_DEPARTMENT_SCOPE");
            out.put("emptyDetail", "No authorised department scope is available for this limited view.");
        }
        return out;
    }

    public Map<String, Object> getUser(CollegeScopeGuard.Scope scope, UUID profileId) {
        if (scope.tenantId == null) {
            throw new IllegalStateException("Tenant required for profile read");
        }
        final List<UUID> actorDepts = Cadm02PermissionMatrix.isLimitedViewActor(scope.role)
                ? loadActorDepartmentIds(scope) : Collections.<UUID>emptyList();
        UserSecurityContext ctx = new UserSecurityContext(scope.userId, scope.tenantId, scope.collegeId);
        final DetailBundle bundle = ctx.executeInTransaction(db, new UserSecurityContext.TransactionCallback<DetailBundle>() {
            @Override
            public DetailBundle execute(java.sql.Connection conn) throws java.sql.SQLException {
                UserProfileRecord row = profiles.findById(conn, scope.tenantId, scope.collegeId, profileId);
                if (row != null && Cadm02PermissionMatrix.isLimitedViewActor(scope.role)
                        && !isProfileInDepartmentScope(row, actorDepts)) {
                    // Do not reveal out-of-department existence.
                    return new DetailBundle(null, Collections.<String>emptyList());
                }
                List<String> roles = row == null ? Collections.<String>emptyList() : loadRoleCodes(conn, profileId);
                return new DetailBundle(row, roles);
            }
        });
        Map<String, Object> out = new LinkedHashMap<String, Object>();
        out.put("collegeId", scope.collegeId.toString());
        out.put("collegeName", loadCollegeName(scope));
        out.put("viewerPosture", postureLabel(scope.role));
        out.put("viewerReadOnly", Boolean.valueOf(
                Cadm02PermissionMatrix.isReadOnlyActor(scope.role)
                        || Cadm02PermissionMatrix.isLimitedViewActor(scope.role)));
        out.put("viewerLimitedScope", Boolean.valueOf(Cadm02PermissionMatrix.isLimitedViewActor(scope.role)));
        out.put("profileStore", "iam.user_profiles");
        out.put("secretsPolicy", "never-return-password-token-or-invite-secret");
        if (bundle.row == null) {
            out.put("item", null);
            return out;
        }
        Map<String, Object> item = toMap(bundle.row, Cadm02PermissionMatrix.isLimitedViewActor(scope.role));
        // Distinct sections for S03 (US-017) — no secrets.
        Map<String, Object> account = new LinkedHashMap<String, Object>();
        account.put("id", item.get("id"));
        account.put("email", item.get("email"));
        account.put("username", item.get("username"));
        account.put("status", item.get("status"));
        account.put("rowVersion", item.get("rowVersion"));
        account.put("contactMasked", item.get("contactMasked"));
        Map<String, Object> directory = new LinkedHashMap<String, Object>();
        directory.put("fullName", item.get("fullName"));
        directory.put("departmentId", item.get("departmentId"));
        directory.put("personId", item.get("personId"));
        directory.put("accountCategory", item.get("accountCategory"));
        directory.put("accountCategoryStatus", item.get("accountCategoryStatus"));
        Map<String, Object> roleInfo = new LinkedHashMap<String, Object>();
        roleInfo.put("assignedRoleCodes", bundle.roleCodes);
        boolean hasAppRole = !bundle.roleCodes.isEmpty();
        roleInfo.put("hasApplicationAccess", Boolean.valueOf(hasAppRole));
        if (!hasAppRole) {
            roleInfo.put("accessMessage", "No application access until a role is assigned.");
        }
        roleInfo.put("roleAssignmentAvailable", Boolean.FALSE);
        out.put("account", account);
        out.put("directory", directory);
        out.put("roles", roleInfo);
        out.put("item", item);
        return out;
    }

    private static List<String> loadRoleCodes(java.sql.Connection conn, UUID userId) throws java.sql.SQLException {
        List<String> codes = new ArrayList<String>();
        try (java.sql.PreparedStatement ps = conn.prepareStatement(
                "SELECT DISTINCT upper(coalesce(r.code, r.name)) AS role_code "
                        + "FROM iam.role_assignments ra "
                        + "INNER JOIN iam.roles r ON r.id = ra.role_id "
                        + "WHERE ra.user_id = ? AND ra.deleted_at IS NULL "
                        + "AND (ra.valid_to IS NULL OR ra.valid_to > now()) "
                        + "ORDER BY 1")) {
            ps.setObject(1, userId);
            try (java.sql.ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    String code = rs.getString(1);
                    if (code != null && !code.trim().isEmpty()) {
                        codes.add(code.trim());
                    }
                }
            }
        }
        return codes;
    }

    private static final class DetailBundle {
        final UserProfileRecord row;
        final List<String> roleCodes;

        DetailBundle(UserProfileRecord row, List<String> roleCodes) {
            this.row = row;
            this.roleCodes = roleCodes == null ? Collections.<String>emptyList() : roleCodes;
        }
    }

    /**
     * Display-field update: Step 0 permitted fields only (fullName, username),
     * optimistic version check + durable audit sequence (US-013 / US-022).
     * Email / account category / status are not mutated here.
     */
    public Map<String, Object> updateDisplayFields(
            CollegeScopeGuard.Scope scope,
            UUID profileId,
            String fullName,
            String username,
            int expectedVersion,
            String idempotencyRef) {
        final String name = fullName == null ? "" : fullName.trim();
        final String user = username == null ? null : username.trim();
        if (name.isEmpty()) {
            throw new IllegalArgumentException("fullName is required");
        }
        if (user != null && user.isEmpty()) {
            throw new IllegalArgumentException("username cannot be blank when provided");
        }
        requireManagePermission(scope, "profile.edit");
        if (scope.tenantId == null) {
            throw new IllegalStateException("Tenant required for profile update");
        }
        if (profileId == null) {
            throw new IllegalArgumentException("profileId is required");
        }
        final String idem = requireIdempotencyRef(idempotencyRef);
        Map<String, Object> prior = idempotencyStore.findCompleted(IdempotentOperations.PROFILE_EDIT, idem);
        if (prior != null && Boolean.TRUE.equals(prior.get("success"))) {
            Map<String, Object> resumed = new LinkedHashMap<String, Object>(prior);
            resumed.put("resumed", Boolean.TRUE);
            return resumed;
        }

        final UserProfileRecord[] holder = new UserProfileRecord[1];
        UserSecurityContext ctx = new UserSecurityContext(scope.userId, scope.tenantId, scope.collegeId);
        Map<String, Object> seq = ctx.executeInTransaction(db, new UserSecurityContext.TransactionCallback<Map<String, Object>>() {
            @Override
            public Map<String, Object> execute(java.sql.Connection conn) {
                return displayEditSequence.run(
                        conn,
                        ctx,
                        scope.tenantId,
                        profileId.toString(),
                        idem,
                        new DisplayEditAuditSequence.WriteStep() {
                            @Override
                            public void execute(java.sql.Connection c) throws Exception {
                                holder[0] = profiles.updateDisplayFields(
                                        c,
                                        scope.tenantId,
                                        scope.collegeId,
                                        profileId,
                                        name,
                                        user,
                                        expectedVersion,
                                        scope.userId);
                            }
                        });
            }
        });

        if (Boolean.TRUE.equals(seq.get("success")) && holder[0] != null) {
            seq.put("item", toMap(holder[0]));
            seq.put("collegeId", scope.collegeId.toString());
            seq.put("permittedFields", Arrays.asList("fullName", "username"));
        }
        return seq;
    }

    /**
     * Deactivate (US-023) / reactivate (US-024) / resend — US-026 rails then Auth Admin ban/unban.
     * Sequence DEFAULT: intent → profile status → Auth → outcome (not atomic across Auth + profile).
     * Never claims immediate session kill; session revocation remains NOT_SUPPORTED.
     */
    public Map<String, Object> lifecycleMutation(
            CollegeScopeGuard.Scope scope,
            UUID targetUserId,
            String operation,
            String idempotencyRef) {
        return lifecycleMutation(scope, targetUserId, operation, idempotencyRef, null);
    }

    public Map<String, Object> lifecycleMutation(
            CollegeScopeGuard.Scope scope,
            UUID targetUserId,
            String operation,
            String idempotencyRef,
            String fault) {
        requireManagePermission(scope, operation);
        if (scope.tenantId == null || scope.collegeId == null) {
            throw new IllegalStateException("College scope required");
        }
        if (targetUserId == null) {
            throw new IllegalArgumentException("targetUserId is required");
        }
        final String idem = requireIdempotencyRef(idempotencyRef);
        Map<String, Object> prior = idempotencyStore.findCompleted(operation, idem);
        if (prior != null) {
            Map<String, Object> resumed = new LinkedHashMap<String, Object>(prior);
            resumed.put("resumed", Boolean.TRUE);
            return resumed;
        }

        if (!IdempotentOperations.DEACTIVATE.equals(operation)
                && !IdempotentOperations.REACTIVATE.equals(operation)) {
            Cadm02SupabaseAuthAdapter.AuthResult resend = authAdapter.resendInvitation(null, idem);
            Map<String, Object> unsupported = new LinkedHashMap<String, Object>();
            unsupported.put("success", Boolean.FALSE);
            unsupported.put("resumed", Boolean.FALSE);
            unsupported.put("idempotencyRef", idem);
            unsupported.put("errorCode", resend.code);
            unsupported.put("detail", resend.detail);
            unsupported.put("operation", operation);
            unsupported.put("unsupported", Boolean.TRUE);
            unsupported.put("sessionRevocation", "NOT_SUPPORTED");
            unsupported.put("authCapability", "NOT_SUPPORTED");
            unsupported.put("timingNote", "Resend invitation remains NOT_SUPPORTED.");
            idempotencyStore.rememberCompleted(operation, idem, unsupported);
            return unsupported;
        }

        final boolean deactivate = IdempotentOperations.DEACTIVATE.equals(operation);
        final String desiredStatus = deactivate ? "INACTIVE" : "ACTIVE";
        final String faultNorm = fault == null ? "" : fault.trim().toLowerCase();

        UserSecurityContext ctx = new UserSecurityContext(scope.userId, scope.tenantId, scope.collegeId);
        AccountActionGuardrails.Refusal refusal = ctx.executeInTransaction(db,
                new UserSecurityContext.TransactionCallback<AccountActionGuardrails.Refusal>() {
                    @Override
                    public AccountActionGuardrails.Refusal execute(java.sql.Connection conn)
                            throws java.sql.SQLException {
                        UserProfileRecord target = profiles.findById(
                                conn, scope.tenantId, scope.collegeId, targetUserId);
                        List<String> roles = AccountActionGuardrails.loadRoleCodes(conn, targetUserId);
                        int admins = AccountActionGuardrails.countActiveCollegeAdmins(
                                conn, scope.tenantId, scope.collegeId);
                        return AccountActionGuardrails.evaluate(scope, target, roles, admins);
                    }
                });
        if (refusal != null) {
            Map<String, Object> blocked = new LinkedHashMap<String, Object>();
            blocked.put("success", Boolean.FALSE);
            blocked.put("blocked", Boolean.TRUE);
            blocked.put("errorCode", refusal.errorCode);
            blocked.put("detail", refusal.detail);
            blocked.put("idempotencyRef", idem);
            blocked.put("operation", operation);
            blocked.put("sessionRevocation", "NOT_SUPPORTED");
            blocked.put("timingNote", "No sign-in change was applied.");
            recordActionBlocked(scope, operation + "." + refusal.errorCode);
            return blocked;
        }

        final UserProfileRecord[] profileHolder = new UserProfileRecord[1];
        final Cadm02SupabaseAuthAdapter.AuthResult[] authHolder = new Cadm02SupabaseAuthAdapter.AuthResult[1];
        final Map<String, Object> seq = ctx.executeInTransaction(db,
                new UserSecurityContext.TransactionCallback<Map<String, Object>>() {
                    @Override
                    public Map<String, Object> execute(java.sql.Connection conn) throws java.sql.SQLException {
                        Map<String, Object> out = new LinkedHashMap<String, Object>();
                        out.put("success", Boolean.FALSE);
                        out.put("resumed", Boolean.FALSE);
                        out.put("idempotencyRef", idem);
                        out.put("operation", operation);
                        out.put("targetUserId", targetUserId.toString());
                        out.put("sessionRevocation", "NOT_SUPPORTED");
                        out.put("authCapability", "SUPPORTED");
                        out.put("timingNote",
                                "Ban blocks new sign-in and refresh; existing access tokens remain until expiry. Never Immediate.");

                        UUID intentId;
                        try {
                            intentId = DurableAuditWriter.writeIntent(
                                    conn, ctx, scope.tenantId,
                                    DurableAuditWriter.ACTION_LIFECYCLE_INTENT,
                                    targetUserId.toString(), idem, "status");
                            if (intentId == null) {
                                out.put("errorCode", "CADM02_AUDIT_UNAVAILABLE");
                                out.put("detail", "Audit intent could not be confirmed; no Auth or profile change was made.");
                                return out;
                            }
                        } catch (DurableAuditWriter.AuditUnavailableException ex) {
                            out.put("errorCode", "CADM02_AUDIT_UNAVAILABLE");
                            out.put("detail", "Audit intent could not be confirmed; no Auth or profile change was made.");
                            return out;
                        }
                        out.put("intentAuditId", intentId.toString());

                        // US-028 fault: Auth succeeds, then profile fails (Auth-first partial path).
                        if ("auth-ok-profile-fail".equals(faultNorm)) {
                            authHolder[0] = deactivate
                                    ? authAdapter.deactivate(targetUserId.toString(), idem)
                                    : authAdapter.reactivate(targetUserId.toString(), idem);
                            out.put("authCalled", Boolean.TRUE);
                            out.put("authCode", authHolder[0].code);
                            out.put("profileWritten", Boolean.FALSE);
                            out.put("partialFailure", "AUTH_OK_PROFILE_FAIL");
                            out.put("errorCode", "CADM02_PROFILE_WRITE_FAILED");
                            out.put("detail",
                                    "Authentication completed but the profile status could not be updated. Reconciliation may be required.");
                            out.put("reconciliationRequired", Boolean.TRUE);
                            try {
                                UUID outcomeId = DurableAuditWriter.writeOutcome(
                                        conn, ctx, scope.tenantId,
                                        DurableAuditWriter.ACTION_LIFECYCLE_OUTCOME,
                                        targetUserId.toString(), idem, "status", "PARTIAL");
                                if (outcomeId != null) {
                                    out.put("outcomeAuditId", outcomeId.toString());
                                }
                            } catch (Exception ignored) {
                                /* keep primary partial failure */
                            }
                            return out;
                        }

                        // Default: profile status then Auth (invite-sequence order).
                        try {
                            if ("profile-fail".equals(faultNorm)) {
                                throw new IllegalStateException("forced profile failure");
                            }
                            profileHolder[0] = profiles.updateAccountStatus(
                                    conn, scope.tenantId, scope.collegeId, targetUserId,
                                    desiredStatus, scope.userId);
                            out.put("profileWritten", Boolean.TRUE);
                            out.put("profileStatus", desiredStatus);
                        } catch (Exception ex) {
                            out.put("profileWritten", Boolean.FALSE);
                            out.put("errorCode", "CADM02_PROFILE_WRITE_FAILED");
                            out.put("detail", "Profile status could not be updated; Auth was not called.");
                            out.put("authCalled", Boolean.FALSE);
                            try {
                                UUID outcomeId = DurableAuditWriter.writeOutcome(
                                        conn, ctx, scope.tenantId,
                                        DurableAuditWriter.ACTION_LIFECYCLE_OUTCOME,
                                        targetUserId.toString(), idem, "status", "FAILED");
                                if (outcomeId != null) {
                                    out.put("outcomeAuditId", outcomeId.toString());
                                }
                            } catch (Exception ignored) {
                                /* keep write failure */
                            }
                            return out;
                        }

                        if ("profile-ok-auth-fail".equals(faultNorm)) {
                            out.put("authCalled", Boolean.TRUE);
                            out.put("partialFailure", "PROFILE_OK_AUTH_FAIL");
                            out.put("errorCode", "CADM02_AUTH_LIFECYCLE_FAILED");
                            out.put("detail",
                                    "Profile status was updated but authentication lifecycle failed. Reconciliation may be required.");
                            out.put("reconciliationRequired", Boolean.TRUE);
                            out.put("authCode", "CADM02_AUTH_DEACTIVATE_FAILED");
                            try {
                                UUID outcomeId = DurableAuditWriter.writeOutcome(
                                        conn, ctx, scope.tenantId,
                                        DurableAuditWriter.ACTION_LIFECYCLE_OUTCOME,
                                        targetUserId.toString(), idem, "status", "PARTIAL");
                                if (outcomeId != null) {
                                    out.put("outcomeAuditId", outcomeId.toString());
                                }
                            } catch (Exception ignored) {
                                /* keep primary */
                            }
                            return out;
                        }

                        authHolder[0] = deactivate
                                ? authAdapter.deactivate(targetUserId.toString(), idem)
                                : authAdapter.reactivate(targetUserId.toString(), idem);
                        out.put("authCalled", Boolean.TRUE);
                        out.put("authCode", authHolder[0].code);
                        out.put("unsupported", Boolean.valueOf(authHolder[0].unsupported));

                        if (!authHolder[0].success) {
                            out.put("partialFailure", "PROFILE_OK_AUTH_FAIL");
                            out.put("errorCode", authHolder[0].code);
                            out.put("detail",
                                    "Profile status was updated but authentication lifecycle failed. Reconciliation may be required.");
                            out.put("reconciliationRequired", Boolean.TRUE);
                            try {
                                UUID outcomeId = DurableAuditWriter.writeOutcome(
                                        conn, ctx, scope.tenantId,
                                        DurableAuditWriter.ACTION_LIFECYCLE_OUTCOME,
                                        targetUserId.toString(), idem, "status", "PARTIAL");
                                if (outcomeId != null) {
                                    out.put("outcomeAuditId", outcomeId.toString());
                                }
                            } catch (Exception ignored) {
                                /* keep auth failure */
                            }
                            return out;
                        }

                        try {
                            UUID outcomeId = DurableAuditWriter.writeOutcome(
                                    conn, ctx, scope.tenantId,
                                    DurableAuditWriter.ACTION_LIFECYCLE_OUTCOME,
                                    targetUserId.toString(), idem, "status", "SUCCESS");
                            if (outcomeId == null) {
                                out.put("errorCode", "CADM02_AUDIT_OUTCOME_UNCONFIRMED");
                                out.put("detail", "The result could not be confirmed");
                                out.put("reconciliationRequired", Boolean.TRUE);
                                return out;
                            }
                            out.put("outcomeAuditId", outcomeId.toString());
                        } catch (DurableAuditWriter.AuditUnavailableException ex) {
                            out.put("errorCode", "CADM02_AUDIT_UNAVAILABLE");
                            out.put("detail", "The result could not be confirmed");
                            out.put("reconciliationRequired", Boolean.TRUE);
                            return out;
                        } catch (DurableAuditWriter.AuditUnconfirmedException ex) {
                            out.put("errorCode", "CADM02_AUDIT_OUTCOME_UNCONFIRMED");
                            out.put("detail", "The result could not be confirmed");
                            out.put("reconciliationRequired", Boolean.TRUE);
                            return out;
                        }

                        out.put("success", Boolean.TRUE);
                        out.put("errorCode", authHolder[0].code);
                        out.put("detail", deactivate
                                ? "Account deactivated. Sign-in is blocked after the next token refresh."
                                : "Account reactivated. Sign-in is allowed after the next successful authentication.");
                        if (profileHolder[0] != null) {
                            out.put("item", toMap(profileHolder[0]));
                        }
                        out.put("auditReference", out.get("outcomeAuditId"));
                        return out;
                    }
                });

        idempotencyStore.rememberCompleted(operation, idem, seq);
        return seq;
    }

    /** Legacy path without target — still requires targetUserId via {@link #lifecycleMutation}. */
    public Map<String, Object> unsupportedLifecycleMutation(
            CollegeScopeGuard.Scope scope, String operation, String idempotencyRef) {
        throw new IllegalArgumentException("targetUserId is required");
    }

    private static String requireIdempotencyRef(String idempotencyRef) {
        if (idempotencyRef == null || idempotencyRef.trim().isEmpty()) {
            throw new IllegalArgumentException("idempotencyRef required");
        }
        return idempotencyRef.trim();
    }

    /**
     * US-030 S08 — R04 history from shared {@code audit.events} (no CADM-02 history table).
     * Offline matrix refuse for non-history actors before DB; DB grant remains authoritative.
     */
    public Map<String, Object> history(CollegeScopeGuard.Scope scope) {
        if (scope == null || !Cadm02PermissionMatrix.canViewHistory(scope.role)) {
            throw new Cadm02PermissionDeniedException(Cadm02PermissionMatrix.HISTORY_VIEW);
        }
        requireDbPermission(scope, Cadm02PermissionMatrix.HISTORY_VIEW);
        if (scope.tenantId == null || scope.collegeId == null) {
            throw new IllegalStateException("College scope required");
        }
        UserSecurityContext ctx = new UserSecurityContext(scope.userId, scope.tenantId, scope.collegeId);
        List<Map<String, Object>> items = ctx.executeInTransaction(db,
                new UserSecurityContext.TransactionCallback<List<Map<String, Object>>>() {
                    @Override
                    public List<Map<String, Object>> execute(java.sql.Connection conn) throws java.sql.SQLException {
                        return SharedAuditHistoryReader.listForCollege(conn, scope.tenantId, scope.collegeId);
                    }
                });
        Map<String, Object> out = new LinkedHashMap<String, Object>();
        out.put("collegeId", scope.collegeId.toString());
        out.put("collegeName", null);
        out.put("items", items);
        out.put("auditStore", "shared-audit-only");
        out.put("source", "audit.events (shared audit; no CADM-02 history table)");
        out.put("valuesRevealed", Boolean.FALSE);
        out.put("viewerPosture", "manage");
        return out;
    }

    /**
     * US-012 invite/create audit sequence probe (Auth via {@link AdapterBackedAuthGate} / US-014).
     * Fault: {@code intent-unavailable} | {@code outcome-unconfirmed}.
     */
    public Map<String, Object> runInviteAuditSequence(CollegeScopeGuard.Scope scope, String idempotencyRef, String fault) {
        return runInviteAuditSequence(scope, idempotencyRef, fault, null, null);
    }

    public Map<String, Object> runInviteAuditSequence(
            CollegeScopeGuard.Scope scope, String idempotencyRef, String fault, String email, String displayName) {
        requireManagePermission(scope, "invite.audit-sequence");
        if (scope.tenantId == null) {
            throw new IllegalStateException("Tenant required");
        }
        final String idem = (idempotencyRef == null || idempotencyRef.trim().isEmpty())
                ? UUID.randomUUID().toString() : idempotencyRef.trim();
        final String entityRef = UUID.randomUUID().toString();
        if (authGate instanceof AdapterBackedAuthGate) {
            ((AdapterBackedAuthGate) authGate).setPendingInvite(email, displayName);
        }
        DurableAuditWriter.resetFaults();
        if ("intent-unavailable".equalsIgnoreCase(fault)) {
            DurableAuditWriter.setAuditUnavailableFault(true);
        } else if ("outcome-unconfirmed".equalsIgnoreCase(fault)) {
            DurableAuditWriter.setOutcomeUnconfirmedFault(true);
        }
        try {
            UserSecurityContext ctx = new UserSecurityContext(scope.userId, scope.tenantId, scope.collegeId);
            return ctx.executeInTransaction(db, new UserSecurityContext.TransactionCallback<Map<String, Object>>() {
                @Override
                public Map<String, Object> execute(java.sql.Connection conn) {
                    return inviteSequence.run(conn, ctx, scope.tenantId, entityRef, idem,
                            new InviteAuditSequence.ProfileWriteStep() {
                                @Override
                                public void execute(java.sql.Connection c) {
                                    // Probe path — real profile write is inviteUser (US-020).
                                }
                            });
                }
            });
        } finally {
            DurableAuditWriter.resetFaults();
        }
    }

    /**
     * US-020 invite/create: validate → US-012 sequence with profile insert → Auth → confirmed outcome.
     * No password. No role assignment (no application access until CADM-03).
     */
    public Map<String, Object> inviteUser(
            CollegeScopeGuard.Scope scope,
            String fullName,
            String email,
            String accountCategory,
            String idempotencyRef) {
        final String name = fullName == null ? "" : fullName.trim();
        final String mail = email == null ? "" : email.trim().toLowerCase();
        final String category = accountCategory == null ? "" : accountCategory.trim().toLowerCase();
        if (name.isEmpty()) {
            throw new IllegalArgumentException("fullName is required");
        }
        if (mail.isEmpty() || mail.indexOf('@') < 1) {
            throw new IllegalArgumentException("email is required");
        }
        if (!"staff".equals(category) && !"faculty".equals(category)) {
            throw new IllegalArgumentException("accountCategory must be staff or faculty");
        }
        final String idem = requireIdempotencyRef(idempotencyRef);
        requireManagePermission(scope, "invite.create");
        if (scope.tenantId == null) {
            throw new IllegalStateException("Tenant required");
        }

        Map<String, Object> prior = idempotencyStore.findCompleted(IdempotentOperations.INVITE_CREATE, idem);
        if (prior != null && Boolean.TRUE.equals(prior.get("success"))) {
            Map<String, Object> resumed = new LinkedHashMap<String, Object>(prior);
            resumed.put("resumed", Boolean.TRUE);
            return resumed;
        }

        // US-021: always the same EXISTS-only probe + identical refusal (no college/tenant leak).
        if (emailTakenAnywhere(mail)) {
            return neutralEmailRefusal(idem);
        }

        final UUID profileId = UUID.randomUUID();
        if (authGate instanceof AdapterBackedAuthGate) {
            ((AdapterBackedAuthGate) authGate).setPendingInvite(mail, name);
        }

        UserSecurityContext ctx = new UserSecurityContext(scope.userId, scope.tenantId, scope.collegeId);
        Map<String, Object> seq = ctx.executeInTransaction(db, new UserSecurityContext.TransactionCallback<Map<String, Object>>() {
            @Override
            public Map<String, Object> execute(java.sql.Connection conn) {
                return inviteSequence.run(conn, ctx, scope.tenantId, profileId.toString(), idem,
                        new InviteAuditSequence.ProfileWriteStep() {
                            @Override
                            public void execute(java.sql.Connection c) throws Exception {
                                profiles.insertInviteProfile(
                                        c,
                                        scope.tenantId,
                                        scope.collegeId,
                                        profileId,
                                        mail,
                                        name,
                                        category,
                                        scope.userId);
                            }
                        });
            }
        });

        seq.put("profileId", profileId.toString());
        seq.put("accountCategory", category);
        seq.put("accountCategoryStatus", "OWNER-OPEN");
        seq.put("hasApplicationAccess", Boolean.FALSE);
        seq.put("accessMessage", "No application access until a role is assigned.");
        seq.put("collegeId", scope.collegeId.toString());
        if (Boolean.TRUE.equals(seq.get("success"))) {
            seq.put("detail", "Invitation completed; durable audit outcome confirmed.");
        }
        return seq;
    }

    /**
     * Privileged EXISTS-only probe (pool role; no SET LOCAL ROLE).
     * Required because authenticated RLS cannot see other colleges/tenants (US-021).
     * Never returns college_id / tenant_id.
     */
    boolean emailTakenAnywhere(String email) {
        try (java.sql.Connection conn = db.getConnection()) {
            return profiles.emailExistsAnywhere(conn, email);
        } catch (java.sql.SQLException ex) {
            throw new IllegalStateException(ex.getMessage(), ex);
        }
    }

    public static Map<String, Object> neutralEmailRefusal(String idempotencyRef) {
        Map<String, Object> dup = new LinkedHashMap<String, Object>();
        dup.put("success", Boolean.FALSE);
        dup.put("errorCode", EMAIL_UNAVAILABLE_CODE);
        dup.put("detail", NEUTRAL_EMAIL_REFUSAL);
        dup.put("idempotencyRef", idempotencyRef);
        dup.put("neutral", Boolean.TRUE);
        return dup;
    }

    private List<Map<String, Object>> listUserMaps(CollegeScopeGuard.Scope scope) {
        if (scope.tenantId == null) {
            return Collections.emptyList();
        }
        final boolean limited = Cadm02PermissionMatrix.isLimitedViewActor(scope.role);
        final List<UUID> actorDepts = limited ? loadActorDepartmentIds(scope) : Collections.<UUID>emptyList();
        if (limited && actorDepts.isEmpty()) {
            return Collections.emptyList();
        }
        UserSecurityContext ctx = new UserSecurityContext(scope.userId, scope.tenantId, scope.collegeId);
        List<UserProfileRecord> rows = ctx.executeInTransaction(db, new UserSecurityContext.TransactionCallback<List<UserProfileRecord>>() {
            @Override
            public List<UserProfileRecord> execute(java.sql.Connection conn) throws java.sql.SQLException {
                List<UserProfileRecord> all = profiles.listByCollege(conn, scope.tenantId, scope.collegeId);
                if (!limited) {
                    return all;
                }
                return applyDepartmentScope(all, actorDepts);
            }
        });
        List<Map<String, Object>> items = new ArrayList<Map<String, Object>>();
        for (UserProfileRecord row : rows) {
            items.add(toMap(row, limited));
        }
        return items;
    }

    /**
     * Limited-view HOD departments from ACD-01. Fail-closed: empty on client miss/error.
     * Interim {@code iam.role_assignments.department_id} query removed (D-02 Option 1).
     */
    private List<UUID> loadActorDepartmentIds(CollegeScopeGuard.Scope scope) {
        if (scope == null || scope.tenantId == null || scope.collegeId == null || scope.userId == null) {
            return Collections.emptyList();
        }
        List<UUID> ids = hodDepartmentScopeClient.listDepartmentIds(
                scope.tenantId, scope.collegeId, scope.userId, scope.role);
        return ids == null ? Collections.<UUID>emptyList() : ids;
    }

    /** Test-visible fail-closed resolver used by limited-view list/detail filters. */
    public List<UUID> resolveLimitedDepartmentIds(CollegeScopeGuard.Scope scope) {
        return loadActorDepartmentIds(scope);
    }

    /** Visible for limited-view unit tests (HOD / R08). */
    public static List<UserProfileRecord> applyDepartmentScope(List<UserProfileRecord> all, List<UUID> actorDepts) {
        if (all == null || all.isEmpty() || actorDepts == null || actorDepts.isEmpty()) {
            return Collections.emptyList();
        }
        List<UserProfileRecord> scoped = new ArrayList<UserProfileRecord>();
        for (UserProfileRecord row : all) {
            if (isProfileInDepartmentScope(row, actorDepts)) {
                scoped.add(row);
            }
        }
        return scoped;
    }

    /** Visible for limited-view unit tests — false never reveals out-of-dept existence. */
    public static boolean isProfileInDepartmentScope(UserProfileRecord row, List<UUID> actorDepts) {
        return row != null
                && row.departmentId != null
                && actorDepts != null
                && !actorDepts.isEmpty()
                && actorDepts.contains(row.departmentId);
    }

    private static Map<String, Object> toMap(UserProfileRecord row) {
        return toMap(row, false);
    }

    private static Map<String, Object> toMap(UserProfileRecord row, boolean maskContacts) {
        Map<String, Object> m = new LinkedHashMap<String, Object>();
        m.put("id", row.id.toString());
        m.put("tenantId", row.tenantId == null ? null : row.tenantId.toString());
        m.put("collegeId", row.collegeId == null ? null : row.collegeId.toString());
        m.put("departmentId", row.departmentId == null ? null : row.departmentId.toString());
        m.put("personId", row.personId == null ? null : row.personId.toString());
        m.put("email", maskContacts ? Cadm02ContactMask.maskEmail(row.email) : row.email);
        m.put("fullName", row.fullName);
        m.put("username", maskContacts ? Cadm02ContactMask.maskUsername(row.username) : row.username);
        m.put("status", row.status);
        m.put("rowVersion", Integer.valueOf(row.rowVersion));
        m.put("contactMasked", Boolean.valueOf(maskContacts));
        // Account category OWNER-OPEN (Blueprint Panel 11) — not invented here.
        m.put("accountCategory", null);
        m.put("accountCategoryStatus", "OWNER-OPEN");
        return m;
    }
}
