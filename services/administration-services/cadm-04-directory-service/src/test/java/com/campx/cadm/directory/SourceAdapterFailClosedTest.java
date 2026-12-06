package com.campx.cadm.directory;

import com.campx.cadm.directory.adapter.HodScopeAdapter;
import com.campx.cadm.directory.adapter.HrmSourceAdapter;
import com.campx.cadm.directory.adapter.SourceAdapterException;
import com.campx.cadm.directory.adapter.StudentSourceAdapter;
import com.campx.cadm.directory.assignment.HodDepartmentAssignment;
import com.campx.cadm.directory.assignment.HodDepartmentAssignmentRepository;
import com.campx.cadm.directory.security.CollegeScopeGuard;
import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.UUID;

import static org.junit.Assert.*;

public class SourceAdapterFailClosedTest {

    private final CollegeScopeGuard.Scope scope = new CollegeScopeGuard.Scope(
            UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), "COLLEGE_ADMIN", "R04");

    @Test
    public void hrmAdapterFailsClosedWhenNotRunning() {
        HrmSourceAdapter hrm = new HrmSourceAdapter(false);
        assertFalse(hrm.isRuntimeAvailable());
        try {
            hrm.searchActiveFacultyRaw(scope, "rao", 25);
            fail("Expected HRM adapter to fail closed");
        } catch (SourceAdapterException ex) {
            assertEquals("CADM04_HRM_UNAVAILABLE", ex.getErrorCode());
            assertEquals(503, ex.getHttpStatus());
        }
    }

    @Test
    public void studentAdapterFailsClosedWhenUnreachable() {
        StudentSourceAdapter stu = new StudentSourceAdapter("http://127.0.0.1:59999", 300);
        try {
            stu.searchActiveStudentsRaw(scope, "asha", null, 25);
            fail("Expected Student adapter to fail closed");
        } catch (SourceAdapterException ex) {
            assertEquals("CADM04_SOURCE_UNAVAILABLE", ex.getErrorCode());
            assertEquals(503, ex.getHttpStatus());
        }
    }

    @Test
    public void hodScopeAdapterFailsClosedWhenMissing() {
        HodDepartmentAssignmentRepository missingRepo = new HodDepartmentAssignmentRepository() {
            @Override
            public HodDepartmentAssignment resolve(UUID tenantId, UUID collegeId, UUID userId) {
                return new HodDepartmentAssignment(tenantId, collegeId, userId,
                        Collections.<UUID>emptyList(), Collections.<UUID>emptyList(),
                        HodDepartmentAssignment.Resolution.MISSING);
            }
        };
        HodScopeAdapter hod = new HodScopeAdapter(missingRepo);
        try {
            hod.resolveHodDepartments(scope);
            fail("Expected HOD scope adapter to fail closed");
        } catch (SourceAdapterException ex) {
            assertTrue(ex.getErrorCode().startsWith("CADM04_HOD_SCOPE_"));
            assertEquals(403, ex.getHttpStatus());
        }
        assertTrue(HodScopeAdapter.parseDepartmentIds("{\"departmentIds\":[]}").isEmpty());
    }

    @Test
    public void hodScopeAdapterFailsClosedWhenAmbiguous() {
        final UUID d1 = UUID.randomUUID();
        final UUID d2 = UUID.randomUUID();
        HodDepartmentAssignmentRepository ambiguousRepo = new HodDepartmentAssignmentRepository() {
            @Override
            public HodDepartmentAssignment resolve(UUID tenantId, UUID collegeId, UUID userId) {
                return new HodDepartmentAssignment(tenantId, collegeId, userId,
                        Arrays.asList(d1, d2), Collections.<UUID>emptyList(),
                        HodDepartmentAssignment.Resolution.AMBIGUOUS);
            }
        };
        HodScopeAdapter hod = new HodScopeAdapter(ambiguousRepo);
        try {
            hod.resolveHodDepartments(scope);
            fail("Expected ambiguous HOD assignment to fail closed");
        } catch (SourceAdapterException ex) {
            assertEquals("CADM04_HOD_SCOPE_AMBIGUOUS", ex.getErrorCode());
            assertEquals(403, ex.getHttpStatus());
        }
    }
}
