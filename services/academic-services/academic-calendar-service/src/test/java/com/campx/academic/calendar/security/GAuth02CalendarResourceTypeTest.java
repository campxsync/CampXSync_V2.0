package com.campx.academic.calendar.security;

import com.campx.academic.calendar.exception.CalendarSecurityException;
import org.junit.Test;

import java.util.UUID;

import static org.junit.Assert.*;

/** G-AUTH-02: acd01 vs acd09 permission families must not cross-authorize calendar operations. */
public class GAuth02CalendarResourceTypeTest {

    private final UserSecurityContext ctx = new UserSecurityContext(
            UUID.fromString("00000000-0000-0000-0000-000000000001"),
            UUID.fromString("a0000000-0000-0000-0000-000000000001"),
            false,
            "ACADEMIC_ADMIN");

    @Test
    public void calendarResourceRejectsAcd09Family() throws Exception {
        try {
            ctx.requireAcD01Permission(null, "acd09.write", CalendarResourceType.CALENDAR);
            fail("Expected wrong permission family");
        } catch (CalendarSecurityException e) {
            assertEquals(403, e.getStatusCode());
            assertEquals("ACD7_WRONG_PERMISSION_FAMILY", e.getErrorCode());
        }
    }

    @Test
    public void termResourceRejectsAcd01Family() throws Exception {
        try {
            ctx.requireAcD09Permission(null, "acd01.write", CalendarResourceType.TERM);
            fail("Expected wrong permission family");
        } catch (CalendarSecurityException e) {
            assertEquals("ACD7_WRONG_PERMISSION_FAMILY", e.getErrorCode());
        }
    }

    @Test
    public void calendarPermissionRejectsCourseResourceType() throws Exception {
        try {
            ctx.requireAcD01Permission(null, "acd01.write", CalendarResourceType.COURSE);
            fail("Expected wrong resource type");
        } catch (CalendarSecurityException e) {
            assertEquals("ACD7_WRONG_RESOURCE_TYPE", e.getErrorCode());
        }
    }

    @Test
    public void termPermissionRejectsCalendarResourceType() throws Exception {
        try {
            ctx.requireAcD09Permission(null, "acd09.write", CalendarResourceType.CALENDAR);
            fail("Expected wrong resource type");
        } catch (CalendarSecurityException e) {
            assertEquals("ACD7_WRONG_RESOURCE_TYPE", e.getErrorCode());
        }
    }
}