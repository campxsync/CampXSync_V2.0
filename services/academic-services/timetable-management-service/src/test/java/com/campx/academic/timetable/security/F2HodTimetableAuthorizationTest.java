package com.campx.academic.timetable.security;

import com.campx.academic.timetable.exception.TimetableForbiddenException;
import com.campx.academic.timetable.model.TimetableModels.CreateTimetableRequest;
import com.campx.academic.timetable.model.TimetableModels.Timetable;
import com.campx.academic.timetable.model.TimetableModels.UpdateTimetableRequest;
import com.campx.academic.timetable.repository.InMemoryTimetableRepository;
import com.campx.academic.timetable.scope.HodDepartmentScopeClient;
import com.campx.academic.timetable.scope.HodDepartmentScopeException;
import com.campx.academic.timetable.service.TimetableDomainService;
import org.junit.Before;
import org.junit.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.Assert.*;

/**
 * F2 — HOD department-scoped timetable authorization (CADM-04 assignment contract).
 */
public class F2HodTimetableAuthorizationTest {

    private static final UUID TENANT = UUID.fromString("a0000000-0000-4000-8000-000000000001");
    private static final UUID COLLEGE = UUID.fromString("a0000000-0000-4000-8000-000000000010");
    private static final UUID HOD_USER = UUID.fromString("b0000000-0000-4000-8000-000000000008");
    private static final UUID DEPT_OWN = UUID.fromString("c0000000-0000-4000-8000-0000000000d1");
    private static final UUID DEPT_OTHER = UUID.fromString("c0000000-0000-4000-8000-0000000000d2");

    private TimetableDomainService service;

    @Before
    public void setUp() {
        service = new TimetableDomainService(new InMemoryTimetableRepository());
        service.setHodDepartmentScopeClient(fixedDeptClient(DEPT_OWN));
    }

    private static HodDepartmentScopeClient fixedDeptClient(final UUID dept) {
        return new HodDepartmentScopeClient() {
            @Override
            public UUID requireAuthorizedDepartment(UUID tenantId, UUID collegeId, UUID userId, String role) {
                return dept;
            }
        };
    }

    private static HodDepartmentScopeClient failingClient(final String code) {
        return new HodDepartmentScopeClient() {
            @Override
            public UUID requireAuthorizedDepartment(UUID tenantId, UUID collegeId, UUID userId, String role) {
                throw new HodDepartmentScopeException(code, "fail-closed test");
            }
        };
    }

    private UserSecurityContext hodContext() {
        return new UserSecurityContext(HOD_USER, TENANT, COLLEGE, null, "HOD", false);
    }

    private CreateTimetableRequest draftReq(UUID departmentId) {
        CreateTimetableRequest req = new CreateTimetableRequest();
        req.timetableCode = "TT-F2-" + UUID.randomUUID().toString().substring(0, 8);
        req.name = "F2 HOD Draft";
        req.academicYear = "2026-27";
        req.departmentId = departmentId.toString();
        req.semester = "1";
        return req;
    }

    @Test
    public void hodCreatesOwnDepartmentTimetable_pass() {
        Timetable created = service.createDraft(draftReq(DEPT_OWN), TENANT.toString(), HOD_USER.toString(), hodContext());
        assertEquals(DEPT_OWN.toString(), created.getDepartmentId());
    }

    @Test
    public void hodCreatesAnotherDepartmentTimetable_deny() {
        try {
            service.createDraft(draftReq(DEPT_OTHER), TENANT.toString(), HOD_USER.toString(), hodContext());
            fail("Expected deny for other department create");
        } catch (TimetableForbiddenException ex) {
            assertEquals("ACD_TIMETABLE_HOD_DEPARTMENT_DENIED", ex.getErrorCode());
        }
    }

    @Test
    public void hodEditsOwnDepartmentTimetable_pass() {
        Timetable created = service.createDraft(draftReq(DEPT_OWN), TENANT.toString(), HOD_USER.toString(), hodContext());
        UpdateTimetableRequest upd = new UpdateTimetableRequest();
        upd.name = "Renamed Own Dept";
        upd.version = created.getVersion();
        Timetable updated = service.updateDraftMetadata(created.getId(), upd, TENANT.toString(), HOD_USER.toString(), hodContext());
        assertEquals("Renamed Own Dept", updated.getName());
    }

    @Test
    public void hodEditsAnotherDepartmentTimetable_deny() {
        // Seed as admin (no HOD gate), then HOD attempts edit
        CreateTimetableRequest req = draftReq(DEPT_OTHER);
        Timetable created = service.createDraft(req, TENANT.toString(), "admin-user");
        UpdateTimetableRequest upd = new UpdateTimetableRequest();
        upd.name = "Hijack";
        upd.version = created.getVersion();
        try {
            service.updateDraftMetadata(created.getId(), upd, TENANT.toString(), HOD_USER.toString(), hodContext());
            fail("Expected deny for other department edit");
        } catch (TimetableForbiddenException ex) {
            assertEquals("ACD_TIMETABLE_HOD_DEPARTMENT_DENIED", ex.getErrorCode());
        }
    }

    @Test
    public void hodDeletesOwnDepartmentTimetable_pass() {
        Timetable created = service.createDraft(draftReq(DEPT_OWN), TENANT.toString(), HOD_USER.toString(), hodContext());
        service.deleteDraft(created.getId(), TENANT.toString(), HOD_USER.toString(), hodContext());
        assertTrue(created.isDeleted());
    }

    @Test
    public void hodDeletesAnotherDepartmentTimetable_deny() {
        Timetable created = service.createDraft(draftReq(DEPT_OTHER), TENANT.toString(), "admin-user");
        try {
            service.deleteDraft(created.getId(), TENANT.toString(), HOD_USER.toString(), hodContext());
            fail("Expected deny for other department delete");
        } catch (TimetableForbiddenException ex) {
            assertEquals("ACD_TIMETABLE_HOD_DEPARTMENT_DENIED", ex.getErrorCode());
        }
    }

    @Test
    public void hodViewsAnotherDepartmentPath_deny() {
        try {
            service.getDepartmentTimetablesScoped(DEPT_OTHER.toString(), TENANT.toString(), hodContext());
            fail("Expected deny for other department view");
        } catch (TimetableForbiddenException ex) {
            assertEquals("ACD_TIMETABLE_HOD_DEPARTMENT_DENIED", ex.getErrorCode());
        }
    }

    @Test
    public void hodViewsOwnDepartmentPath_pass() {
        List<Timetable> list = service.getDepartmentTimetablesScoped(DEPT_OWN.toString(), TENANT.toString(), hodContext());
        assertNotNull(list);
    }

    @Test
    public void hodMissingAssignment_deny() {
        service.setHodDepartmentScopeClient(failingClient("ACD_TIMETABLE_HOD_SCOPE_MISSING"));
        try {
            service.bindHodDepartmentScope(hodContext());
            fail("Expected missing assignment deny");
        } catch (TimetableForbiddenException ex) {
            assertTrue(ex.getErrorCode().contains("HOD_SCOPE"));
        }
    }

    @Test
    public void hodInactiveAssignment_deny() {
        service.setHodDepartmentScopeClient(failingClient("CADM04_HOD_SCOPE_INACTIVE"));
        try {
            service.bindHodDepartmentScope(hodContext());
            fail("Expected inactive assignment deny");
        } catch (TimetableForbiddenException ex) {
            assertEquals("CADM04_HOD_SCOPE_INACTIVE", ex.getErrorCode());
        }
    }

    @Test
    public void hodAmbiguousAssignment_deny() {
        service.setHodDepartmentScopeClient(failingClient("CADM04_HOD_SCOPE_AMBIGUOUS"));
        try {
            service.bindHodDepartmentScope(hodContext());
            fail("Expected ambiguous assignment deny");
        } catch (TimetableForbiddenException ex) {
            assertEquals("CADM04_HOD_SCOPE_AMBIGUOUS", ex.getErrorCode());
        }
    }

    @Test
    public void clientManipulatesDepartmentId_deny() {
        try {
            service.createDraft(draftReq(DEPT_OTHER), TENANT.toString(), HOD_USER.toString(), hodContext());
            fail("Expected client department manipulation deny");
        } catch (TimetableForbiddenException ex) {
            assertEquals("ACD_TIMETABLE_HOD_DEPARTMENT_DENIED", ex.getErrorCode());
        }
    }

    @Test
    public void nonHodRolesUnaffectedByDepartmentGate() {
        UserSecurityContext principal = new UserSecurityContext(
                UUID.randomUUID(), TENANT, COLLEGE, null, "PRINCIPAL", false);
        // bind is no-op for non-HOD
        assertSame(principal, service.bindHodDepartmentScope(principal));
        Timetable created = service.createDraft(draftReq(DEPT_OTHER), TENANT.toString(), principal.getUserId().toString(), principal);
        assertEquals(DEPT_OTHER.toString(), created.getDepartmentId());
    }

    @Test
    public void crossCollegeMissingCollegeContext_deny() {
        UserSecurityContext noCollege = new UserSecurityContext(HOD_USER, TENANT, null, null, "HOD", false);
        try {
            service.bindHodDepartmentScope(noCollege);
            fail("Expected deny without college context");
        } catch (TimetableForbiddenException ex) {
            assertTrue(ex.getErrorCode().contains("HOD_SCOPE"));
        }
    }
}
