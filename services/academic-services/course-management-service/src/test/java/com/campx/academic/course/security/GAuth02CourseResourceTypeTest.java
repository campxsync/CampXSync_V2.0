package com.campx.academic.course.security;

import com.campx.academic.course.exception.CourseSecurityException;
import org.junit.Test;

import java.util.UUID;

import static org.junit.Assert.*;

/** G-AUTH-02 Wave B: Curriculum resource type must not authorize Course Management. */
public class GAuth02CourseResourceTypeTest {

    @Test
    public void rejectsCurriculumResourceType() throws Exception {
        UserSecurityContext ctx = new UserSecurityContext(
                UUID.fromString("00000000-0000-0000-0000-000000000001"),
                UUID.fromString("a0000000-0000-0000-0000-000000000001"),
                false,
                "ACADEMIC_ADMIN");
        try {
            ctx.requireCourseFamilyPermission(null, "acd03.write", AcdResourceType.CURRICULUM);
            fail("Expected wrong resource type");
        } catch (CourseSecurityException e) {
            assertEquals(403, e.getStatus());
            assertEquals("ACD_WRONG_RESOURCE_TYPE", e.getErrorCode());
        }
    }
}
