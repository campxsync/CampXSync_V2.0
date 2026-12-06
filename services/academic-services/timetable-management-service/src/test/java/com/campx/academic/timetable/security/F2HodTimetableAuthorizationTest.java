package com.campx.academic.timetable.security;

import com.campx.academic.timetable.exception.TimetableForbiddenException;
import com.campx.academic.timetable.model.CreateTimetableSlotRequest;
import com.campx.academic.timetable.model.TimetableEntryEntity;
import com.campx.academic.timetable.model.TimetableEntity;
import com.campx.academic.timetable.model.TimetableVersionEntity;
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
import java.util.concurrent.atomic.AtomicReference;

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
    private static final UUID TERM = UUID.fromString("a0000000-0000-4000-8000-0000000000a1");
    private static final UUID BATCH = UUID.fromString("a0000000-0000-4000-8000-0000000000a2");
    private static final UUID SUBJECT_OWN = UUID.fromString("a0000000-0000-4000-8000-0000000000a3");
    private static final UUID SUBJECT_OTHER = UUID.fromString("a0000000-0000-4000-8000-0000000000a4");

    private InMemoryTimetableRepository repository;
    private TimetableDomainService service;

    @Before
    public void setUp() {
        repository = new InMemoryTimetableRepository();
        repository.putSubjectDepartment(SUBJECT_OWN, DEPT_OWN);
        repository.putSubjectDepartment(SUBJECT_OTHER, DEPT_OTHER);
        service = new TimetableDomainService(repository);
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

    @Test
    public void crossCollegeWrongCollegeAssignment_deny() {
        final UUID otherCollege = UUID.fromString("a0000000-0000-4000-8000-000000000099");
        service.setHodDepartmentScopeClient(new HodDepartmentScopeClient() {
            @Override
            public UUID requireAuthorizedDepartment(UUID tenantId, UUID collegeId, UUID userId, String role) {
                if (!COLLEGE.equals(collegeId)) {
                    throw new HodDepartmentScopeException(
                            "CADM04_HOD_SCOPE_MISSING", "No assignment in this college");
                }
                return DEPT_OWN;
            }
        });
        UserSecurityContext foreignCollegeHod = new UserSecurityContext(
                HOD_USER, TENANT, otherCollege, null, "HOD", false);
        try {
            service.bindHodDepartmentScope(foreignCollegeHod);
            fail("Expected deny for HOD college context without CADM-04 assignment");
        } catch (TimetableForbiddenException ex) {
            assertEquals("CADM04_HOD_SCOPE_MISSING", ex.getErrorCode());
            assertEquals(403, ex.getHttpStatus());
        }
    }

    @Test
    public void crossTenantContext_cannotReuseOwnDepartmentBinding() {
        final UUID foreignTenant = UUID.fromString("a0000000-0000-4000-8000-0000000000ee");
        service.setHodDepartmentScopeClient(new HodDepartmentScopeClient() {
            @Override
            public UUID requireAuthorizedDepartment(UUID tenantId, UUID collegeId, UUID userId, String role) {
                if (!TENANT.equals(tenantId)) {
                    throw new HodDepartmentScopeException(
                            "CADM04_HOD_SCOPE_MISSING", "No assignment in this tenant");
                }
                return DEPT_OWN;
            }
        });
        UserSecurityContext foreignTenantHod = new UserSecurityContext(
                HOD_USER, foreignTenant, COLLEGE, null, "HOD", false);
        try {
            service.createDraft(draftReq(DEPT_OWN), foreignTenant.toString(), HOD_USER.toString(), foreignTenantHod);
            fail("Expected cross-tenant HOD create to fail closed");
        } catch (TimetableForbiddenException ex) {
            assertEquals("CADM04_HOD_SCOPE_MISSING", ex.getErrorCode());
            assertEquals(403, ex.getHttpStatus());
        }
    }

    @Test
    public void hodCreatesRelationalSlotOwnSubject_pass() {
        UUID versionId = seedVersionAsAdmin();
        CreateTimetableSlotRequest req = slotReq(versionId, SUBJECT_OWN);
        TimetableEntryEntity created = service.createSlotRelational(hodContext(), req);
        assertNotNull(created.getId());
        assertEquals(SUBJECT_OWN, created.getSubjectId());
    }

    @Test
    public void hodCreatesRelationalSlotOtherSubject_deny403Not500() {
        UUID versionId = seedVersionAsAdmin();
        CreateTimetableSlotRequest req = slotReq(versionId, SUBJECT_OTHER);
        try {
            service.createSlotRelational(hodContext(), req);
            fail("Expected department-scope deny for other-department subject");
        } catch (TimetableForbiddenException ex) {
            assertEquals("ACD_TIMETABLE_HOD_DEPARTMENT_DENIED", ex.getErrorCode());
            assertEquals(403, ex.getHttpStatus());
        }
    }

    @Test
    public void hodCreatesRelationalSlotUnknownSubject_failClosed403() {
        UUID versionId = seedVersionAsAdmin();
        CreateTimetableSlotRequest req = slotReq(versionId, UUID.randomUUID());
        try {
            service.createSlotRelational(hodContext(), req);
            fail("Expected fail-closed deny for unknown subject");
        } catch (TimetableForbiddenException ex) {
            assertEquals("ACD_TIMETABLE_HOD_DEPARTMENT_DENIED", ex.getErrorCode());
            assertEquals(403, ex.getHttpStatus());
        }
    }

    @Test
    public void hodEditsAndDeletesOwnRelationalSlot_pass() {
        UUID versionId = seedVersionAsAdmin();
        TimetableEntryEntity created = service.createSlotRelational(hodContext(), slotReq(versionId, SUBJECT_OWN));
        CreateTimetableSlotRequest upd = slotReq(versionId, SUBJECT_OWN);
        upd.setStartTime("11:00:00");
        upd.setEndTime("12:00:00");
        TimetableEntryEntity updated = service.updateSlotRelational(hodContext(), created.getId(), upd);
        assertEquals("11:00", updated.getStartTime().toString());
        assertTrue(service.deleteSlotRelational(hodContext(), created.getId()));
    }

    @Test
    public void hodDeletesOtherDepartmentRelationalSlot_deny() {
        UUID versionId = seedVersionAsAdmin();
        UserSecurityContext admin = new UserSecurityContext(
                UUID.randomUUID(), TENANT, COLLEGE, null, "COLLEGE_ADMIN", false);
        // Admin path has no department gate; seed other-dept subject entry directly via unbound context
        // after registering subject, create under a temporary HOD bound to OTHER then attempt delete as OWN HOD.
        service.setHodDepartmentScopeClient(fixedDeptClient(DEPT_OTHER));
        TimetableEntryEntity otherSlot = service.createSlotRelational(
                new UserSecurityContext(HOD_USER, TENANT, COLLEGE, null, "HOD", false),
                slotReq(versionId, SUBJECT_OTHER));
        service.setHodDepartmentScopeClient(fixedDeptClient(DEPT_OWN));
        try {
            service.deleteSlotRelational(hodContext(), otherSlot.getId());
            fail("Expected deny deleting other-department slot");
        } catch (TimetableForbiddenException ex) {
            assertEquals("ACD_TIMETABLE_HOD_DEPARTMENT_DENIED", ex.getErrorCode());
        }
        assertNotNull(admin);
    }

    @Test
    public void mappingChangeAffectsSubsequentAuthorization() {
        final AtomicReference<UUID> bound = new AtomicReference<UUID>(DEPT_OWN);
        service.setHodDepartmentScopeClient(new HodDepartmentScopeClient() {
            @Override
            public UUID requireAuthorizedDepartment(UUID tenantId, UUID collegeId, UUID userId, String role) {
                return bound.get();
            }
        });
        UUID versionId = seedVersionAsAdmin();
        service.createSlotRelational(hodContext(), slotReq(versionId, SUBJECT_OWN));
        bound.set(DEPT_OTHER);
        try {
            service.createSlotRelational(hodContext(), slotReq(versionId, SUBJECT_OWN));
            fail("Expected deny after mapping changed away from own subject department");
        } catch (TimetableForbiddenException ex) {
            assertEquals("ACD_TIMETABLE_HOD_DEPARTMENT_DENIED", ex.getErrorCode());
        }
        service.createSlotRelational(hodContext(), slotReq(versionId, SUBJECT_OTHER));
    }

    private UUID seedVersionAsAdmin() {
        UserSecurityContext admin = new UserSecurityContext(
                UUID.randomUUID(), TENANT, COLLEGE, null, "COLLEGE_ADMIN", false);
        TimetableEntity tt = service.createTimetableRelational(admin,
                new TimetableEntity(TENANT, COLLEGE, TERM, BATCH, "F2 HOD TT", "DRAFT"));
        TimetableVersionEntity ver = service.createVersionRelational(admin,
                new TimetableVersionEntity(TENANT, tt.getId(), 1, "DRAFT", "v1"));
        return ver.getId();
    }

    private CreateTimetableSlotRequest slotReq(UUID versionId, UUID subjectId) {
        return new CreateTimetableSlotRequest(
                versionId, UUID.randomUUID(), subjectId, UUID.randomUUID(), null,
                2, "09:00:00", "10:00:00", "LECTURE");
    }
}
