package com.campx.cadm.directory;

import com.campx.cadm.directory.adapter.HodScopeAdapter;
import com.campx.cadm.directory.adapter.HrmSourceAdapter;
import com.campx.cadm.directory.adapter.SourceAdapterException;
import com.campx.cadm.directory.adapter.StudentSourceAdapter;
import com.campx.cadm.directory.security.CollegeScopeGuard;
import org.junit.Test;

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
    public void hodScopeAdapterFailsClosedWhenEmptyOrUnreachable() {
        HodScopeAdapter hod = new HodScopeAdapter("http://127.0.0.1:59998", 300);
        try {
            hod.resolveHodDepartments(scope);
            fail("Expected HOD scope adapter to fail closed");
        } catch (SourceAdapterException ex) {
            assertEquals("CADM04_HOD_SCOPE_UNRESOLVED", ex.getErrorCode());
            assertEquals(403, ex.getHttpStatus());
        }
        assertTrue(HodScopeAdapter.parseDepartmentIds("{\"departmentIds\":[]}").isEmpty());
    }
}
