package com.campx.academic.timetable.security;

import com.campx.academic.timetable.exception.TimetableForbiddenException;
import org.junit.Test;

import static org.junit.Assert.*;

/**
 * G-AUTH-01 / G-R04-02: Timetable scheduling uses {@code acd09.*}; {@code adm09.*} is rejected.
 */
public class GAuth01TimetablePermissionFamilyTest {

    @Test
    public void adm09WriteIsRejectedAsBypass() {
        try {
            UserSecurityContext.rejectAdm09Bypass("adm09.write");
            fail("Expected TimetableForbiddenException");
        } catch (TimetableForbiddenException ex) {
            assertTrue(ex.getMessage().contains("adm09"));
        }
    }

    @Test
    public void adm09ManageIsRejectedAsBypass() {
        try {
            UserSecurityContext.rejectAdm09Bypass("adm09.manage");
            fail("Expected TimetableForbiddenException");
        } catch (TimetableForbiddenException ex) {
            assertTrue(ex.getMessage().toLowerCase().contains("adm09"));
        }
    }

    @Test
    public void acd09FamilyIsNotRejectedByAdm09Guard() {
        UserSecurityContext.rejectAdm09Bypass("acd09.write");
        UserSecurityContext.rejectAdm09Bypass("acd09.view");
        UserSecurityContext.rejectAdm09Bypass(null);
    }
}
