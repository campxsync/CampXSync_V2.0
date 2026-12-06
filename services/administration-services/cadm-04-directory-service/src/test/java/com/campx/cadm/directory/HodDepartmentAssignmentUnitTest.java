package com.campx.cadm.directory;

import com.campx.cadm.directory.adapter.HodScopeAdapter;
import com.campx.cadm.directory.adapter.SourceAdapterException;
import com.campx.cadm.directory.assignment.HodAssignmentException;
import com.campx.cadm.directory.assignment.HodDepartmentAssignment;
import com.campx.cadm.directory.assignment.HodDepartmentAssignmentRepository;
import com.campx.cadm.directory.security.CollegeScopeGuard;
import com.campx.cadm.directory.service.Cadm04DomainService;
import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.Map;
import java.util.UUID;

import static org.junit.Assert.*;

public class HodDepartmentAssignmentUnitTest {

    private final UUID tenant = UUID.randomUUID();
    private final UUID college = UUID.randomUUID();
    private final UUID user = UUID.randomUUID();
    private final UUID dept = UUID.randomUUID();

    private CollegeScopeGuard.Scope hodScope() {
        return new CollegeScopeGuard.Scope(user, tenant, college, "HOD", "R08");
    }

    @Test
    public void requireSingleDepartment_passWhenResolved() {
        HodDepartmentAssignment a = new HodDepartmentAssignment(
                tenant, college, user, Collections.singletonList(dept), Collections.<UUID>emptyList(),
                HodDepartmentAssignment.Resolution.RESOLVED);
        assertEquals(dept, a.requireSingleDepartmentId());
    }

    @Test
    public void requireSingleDepartment_failClosedWhenMissing() {
        HodDepartmentAssignment a = new HodDepartmentAssignment(
                tenant, college, user, Collections.<UUID>emptyList(), Collections.<UUID>emptyList(),
                HodDepartmentAssignment.Resolution.MISSING);
        try {
            a.requireSingleDepartmentId();
            fail();
        } catch (HodAssignmentException ex) {
            assertEquals("CADM04_HOD_SCOPE_MISSING", ex.getErrorCode());
        }
    }

    @Test
    public void adapterFailsClosedOnInactive() {
        HodScopeAdapter adapter = new HodScopeAdapter(new HodDepartmentAssignmentRepository() {
            @Override
            public HodDepartmentAssignment resolve(UUID tenantId, UUID collegeId, UUID userId) {
                return new HodDepartmentAssignment(tenantId, collegeId, userId,
                        Collections.<UUID>emptyList(), Collections.singletonList(dept),
                        HodDepartmentAssignment.Resolution.INACTIVE);
            }
        });
        try {
            adapter.resolveHodDepartments(hodScope());
            fail();
        } catch (SourceAdapterException ex) {
            assertTrue(ex.getErrorCode().startsWith("CADM04_HOD_SCOPE_"));
        }
    }

    @Test
    public void consumptionContractReturnsExactlyOneDepartment() {
        HodScopeAdapter adapter = new HodScopeAdapter(new HodDepartmentAssignmentRepository() {
            @Override
            public HodDepartmentAssignment resolve(UUID tenantId, UUID collegeId, UUID userId) {
                return new HodDepartmentAssignment(tenantId, collegeId, userId,
                        Collections.singletonList(dept), Collections.<UUID>emptyList(),
                        HodDepartmentAssignment.Resolution.RESOLVED);
            }
        });
        Cadm04DomainService svc = new Cadm04DomainService(null, null, null, adapter) {
            @Override
            public void requireDbPermission(CollegeScopeGuard.Scope scope, String permissionCode) {
                // not used by consumption contract
            }
        };
        Map<String, Object> out = svc.resolveHodDepartmentScope(hodScope());
        assertEquals(dept.toString(), ((java.util.List<?>) out.get("departmentIds")).get(0));
        assertEquals("RESOLVED", out.get("resolution"));
        assertTrue(String.valueOf(out.get("source")).contains("CADM-04"));
    }

    @Test
    public void consumptionContractFailsClosedOnAmbiguous() {
        HodScopeAdapter adapter = new HodScopeAdapter(new HodDepartmentAssignmentRepository() {
            @Override
            public HodDepartmentAssignment resolve(UUID tenantId, UUID collegeId, UUID userId) {
                return new HodDepartmentAssignment(tenantId, collegeId, userId,
                        Arrays.asList(dept, UUID.randomUUID()), Collections.<UUID>emptyList(),
                        HodDepartmentAssignment.Resolution.AMBIGUOUS);
            }
        });
        Cadm04DomainService svc = new Cadm04DomainService(null, null, null, adapter);
        try {
            svc.resolveHodDepartmentScope(hodScope());
            fail();
        } catch (HodAssignmentException ex) {
            assertEquals("CADM04_HOD_SCOPE_AMBIGUOUS", ex.getErrorCode());
        }
    }

    @Test
    public void crossTenantResolve_failClosedMissing() {
        // Repository SQL predicates tenant_id + college_id + user; a foreign tenant must not resolve.
        final UUID foreignTenant = UUID.randomUUID();
        HodScopeAdapter adapter = new HodScopeAdapter(new HodDepartmentAssignmentRepository() {
            @Override
            public HodDepartmentAssignment resolve(UUID tenantId, UUID collegeId, UUID userId) {
                if (!tenant.equals(tenantId)) {
                    return new HodDepartmentAssignment(tenantId, collegeId, userId,
                            Collections.<UUID>emptyList(), Collections.<UUID>emptyList(),
                            HodDepartmentAssignment.Resolution.MISSING);
                }
                return new HodDepartmentAssignment(tenantId, collegeId, userId,
                        Collections.singletonList(dept), Collections.<UUID>emptyList(),
                        HodDepartmentAssignment.Resolution.RESOLVED);
            }
        });
        Cadm04DomainService svc = new Cadm04DomainService(null, null, null, adapter);
        CollegeScopeGuard.Scope foreign = new CollegeScopeGuard.Scope(user, foreignTenant, college, "HOD", "R08");
        try {
            svc.resolveHodDepartmentScope(foreign);
            fail("Expected cross-tenant assignment resolve to fail closed");
        } catch (HodAssignmentException ex) {
            assertEquals("CADM04_HOD_SCOPE_MISSING", ex.getErrorCode());
        }
    }

    @Test
    public void crossCollegeResolve_failClosedMissing() {
        final UUID foreignCollege = UUID.randomUUID();
        HodScopeAdapter adapter = new HodScopeAdapter(new HodDepartmentAssignmentRepository() {
            @Override
            public HodDepartmentAssignment resolve(UUID tenantId, UUID collegeId, UUID userId) {
                if (!college.equals(collegeId)) {
                    return new HodDepartmentAssignment(tenantId, collegeId, userId,
                            Collections.<UUID>emptyList(), Collections.<UUID>emptyList(),
                            HodDepartmentAssignment.Resolution.MISSING);
                }
                return new HodDepartmentAssignment(tenantId, collegeId, userId,
                        Collections.singletonList(dept), Collections.<UUID>emptyList(),
                        HodDepartmentAssignment.Resolution.RESOLVED);
            }
        });
        Cadm04DomainService svc = new Cadm04DomainService(null, null, null, adapter);
        CollegeScopeGuard.Scope foreign = new CollegeScopeGuard.Scope(user, tenant, foreignCollege, "HOD", "R08");
        try {
            svc.resolveHodDepartmentScope(foreign);
            fail("Expected cross-college assignment resolve to fail closed");
        } catch (HodAssignmentException ex) {
            assertEquals("CADM04_HOD_SCOPE_MISSING", ex.getErrorCode());
        }
    }

    @Test
    public void nullIdentityContext_failClosedMissing() {
        HodDepartmentAssignment a = new HodDepartmentAssignment(
                null, college, user, Collections.<UUID>emptyList(), Collections.<UUID>emptyList(),
                HodDepartmentAssignment.Resolution.MISSING);
        try {
            a.requireSingleDepartmentId();
            fail();
        } catch (HodAssignmentException ex) {
            assertEquals("CADM04_HOD_SCOPE_MISSING", ex.getErrorCode());
        }
    }
}
