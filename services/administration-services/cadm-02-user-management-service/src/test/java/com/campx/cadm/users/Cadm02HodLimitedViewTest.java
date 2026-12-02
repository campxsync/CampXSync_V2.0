package com.campx.cadm.users;

import com.campx.cadm.users.audit.ExternalAuthCallGate;
import com.campx.cadm.users.idempotency.IdempotencyStore;
import com.campx.cadm.users.model.UserProfileRecord;
import com.campx.cadm.users.repository.UserProfileRepository;
import com.campx.cadm.users.scope.HttpHodDepartmentScopeClient;
import com.campx.cadm.users.scope.StaticHodDepartmentScopeClient;
import com.campx.cadm.users.security.CollegeScopeGuard;
import com.campx.cadm.users.service.Cadm02DomainService;
import org.junit.Assert;
import org.junit.Test;

import java.sql.Connection;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

/**
 * Limited-view Head of Department (HOD / R08) department scope — fail-closed against ACD-01 contract.
 */
public class Cadm02HodLimitedViewTest {

    private static final UUID USER = UUID.fromString("c08a0000-0000-4000-8000-000000000008");
    private static final UUID TENANT = UUID.fromString("a0000000-0000-0000-0000-000000000001");
    private static final UUID COLLEGE = UUID.fromString("a0000000-0000-0000-0000-000000000002");
    private static final UUID DEPT_OWN = UUID.fromString("d08a0000-0000-4000-8000-000000000001");
    private static final UUID DEPT_OTHER = UUID.fromString("d08a0000-0000-4000-8000-000000000099");
    private static final UUID IN_ID = UUID.fromString("e08a0000-0000-4000-8000-000000000011");
    private static final UUID OUT_ID = UUID.fromString("e08a0000-0000-4000-8000-000000000022");

    @Test
    public void inDepartmentIncludedOutDepartmentExcluded() {
        UserProfileRecord inDept = profile(IN_ID, DEPT_OWN, "in.dept@test.local");
        UserProfileRecord outDept = profile(OUT_ID, DEPT_OTHER, "out.dept@test.local");
        List<UserProfileRecord> scoped = Cadm02DomainService.applyDepartmentScope(
                Arrays.asList(inDept, outDept), Collections.singletonList(DEPT_OWN));
        Assert.assertEquals(1, scoped.size());
        Assert.assertEquals(IN_ID, scoped.get(0).id);
        Assert.assertTrue(Cadm02DomainService.isProfileInDepartmentScope(inDept, Collections.singletonList(DEPT_OWN)));
        Assert.assertFalse(Cadm02DomainService.isProfileInDepartmentScope(outDept, Collections.singletonList(DEPT_OWN)));
    }

    @Test
    public void emptyScopeSeesNothing() {
        UserProfileRecord inDept = profile(IN_ID, DEPT_OWN, "in.dept@test.local");
        List<UserProfileRecord> scoped = Cadm02DomainService.applyDepartmentScope(
                Collections.singletonList(inDept), Collections.<UUID>emptyList());
        Assert.assertTrue(scoped.isEmpty());
        Assert.assertFalse(Cadm02DomainService.isProfileInDepartmentScope(inDept, Collections.<UUID>emptyList()));
    }

    @Test
    public void serviceFailureSeesNothingOnList() {
        Cadm02DomainService service = new Cadm02DomainService(
                null,
                unusedRepo(),
                new ExternalAuthCallGate.RecordingStub(),
                new IdempotencyStore(),
                StaticHodDepartmentScopeClient.failing());
        CollegeScopeGuard.Scope scope = new CollegeScopeGuard.Scope(USER, TENANT, COLLEGE, "R08");
        List<UUID> ids = service.resolveLimitedDepartmentIds(scope);
        Assert.assertTrue(ids.isEmpty());
        UserProfileRecord inDept = profile(IN_ID, DEPT_OWN, "in.dept@test.local");
        Assert.assertTrue(Cadm02DomainService.applyDepartmentScope(
                Collections.singletonList(inDept), ids).isEmpty());
        Assert.assertEquals(Cadm02DomainService.ACD01_DEPARTMENT_SCOPE_SOURCE,
                Cadm02DomainService.ACD01_DEPARTMENT_SCOPE_SOURCE);
    }

    @Test
    public void emptyClientSeesNothingOnList() {
        Cadm02DomainService service = new Cadm02DomainService(
                null,
                unusedRepo(),
                new ExternalAuthCallGate.RecordingStub(),
                new IdempotencyStore(),
                StaticHodDepartmentScopeClient.empty());
        CollegeScopeGuard.Scope scope = new CollegeScopeGuard.Scope(USER, TENANT, COLLEGE, "HOD");
        List<UUID> ids = service.resolveLimitedDepartmentIds(scope);
        Assert.assertTrue(ids.isEmpty());
        UserProfileRecord inDept = profile(IN_ID, DEPT_OWN, "in.dept@test.local");
        Assert.assertTrue(Cadm02DomainService.applyDepartmentScope(
                Collections.singletonList(inDept), ids).isEmpty());
    }

    @Test
    public void parseDepartmentIdsFromAcResponse() {
        String body = "{\"tenantId\":\"" + TENANT + "\",\"collegeId\":\"" + COLLEGE
                + "\",\"userId\":\"" + USER + "\",\"departmentIds\":[\"" + DEPT_OWN + "\",\"" + DEPT_OTHER + "\"]}";
        List<UUID> ids = HttpHodDepartmentScopeClient.parseDepartmentIds(body);
        Assert.assertEquals(2, ids.size());
        Assert.assertTrue(ids.contains(DEPT_OWN));
        Assert.assertTrue(ids.contains(DEPT_OTHER));
        Assert.assertTrue(HttpHodDepartmentScopeClient.parseDepartmentIds(
                "{\"departmentIds\":[]}").isEmpty());
    }

    @Test
    public void multiDepartmentListIncludesBoth() {
        UserProfileRecord a = profile(IN_ID, DEPT_OWN, "a@test.local");
        UserProfileRecord b = profile(OUT_ID, DEPT_OTHER, "b@test.local");
        List<UserProfileRecord> scoped = Cadm02DomainService.applyDepartmentScope(
                Arrays.asList(a, b), Arrays.asList(DEPT_OWN, DEPT_OTHER));
        Assert.assertEquals(2, scoped.size());
    }

    private static UserProfileRecord profile(UUID id, UUID dept, String email) {
        return new UserProfileRecord(id, TENANT, COLLEGE, dept, null, email, "Name", "user", "ACTIVE", 1);
    }

    private static UserProfileRepository unusedRepo() {
        return new UserProfileRepository() {
            @Override
            public List<UserProfileRecord> listByCollege(Connection conn, UUID tenantId, UUID collegeId) {
                throw new AssertionError("DB must not be hit when HOD scope is empty/fail-closed");
            }

            @Override
            public UserProfileRecord findById(Connection conn, UUID tenantId, UUID collegeId, UUID profileId) {
                throw new AssertionError("DB must not be hit when HOD scope is empty/fail-closed");
            }

            @Override
            public UserProfileRecord findByEmail(Connection conn, UUID tenantId, UUID collegeId, String email) {
                return null;
            }

            @Override
            public boolean emailExistsAnywhere(Connection conn, String email) {
                return false;
            }

            @Override
            public UserProfileRecord insertInviteProfile(
                    Connection conn, UUID tenantId, UUID collegeId, UUID profileId,
                    String email, String fullName, String intendedCategory, UUID createdBy) {
                return null;
            }

            @Override
            public UserProfileRecord updateDisplayFields(
                    Connection conn, UUID tenantId, UUID collegeId, UUID profileId,
                    String fullName, String username, int expectedVersion, UUID updatedBy) {
                return null;
            }

            @Override
            public UserProfileRecord updateAccountStatus(
                    Connection conn, UUID tenantId, UUID collegeId, UUID profileId,
                    String status, UUID updatedBy) {
                return null;
            }
        };
    }
}
