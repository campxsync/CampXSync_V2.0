package com.campx.academic.curriculum.security;

import com.campx.academic.curriculum.exception.CurriculumSecurityException;
import org.junit.Test;

import java.util.UUID;

import static org.junit.Assert.*;

/**
 * G-AUTH-02: Course-typed operations must not authorize Curriculum Management.
 */
public class GAuth02ResourceTypeTest {

    @Test
    public void curriculumBoundTypeIsCurriculum() {
        assertEquals(ResourceType.CURRICULUM, UserSecurityContext.BOUND_RESOURCE_TYPE);
    }

    @Test
    public void rejectsCourseResourceTypeBeforePermissionLookup() throws Exception {
        UserSecurityContext ctx = new UserSecurityContext(
                UUID.fromString("00000000-0000-0000-0000-000000000001"),
                UUID.fromString("a0000000-0000-0000-0000-000000000001"),
                false,
                "ACADEMIC_ADMIN");
        try {
            ctx.requireCurriculumFamilyPermission(null, "acd03.write", ResourceType.COURSE);
            fail("Expected CurriculumSecurityException for COURSE resource type");
        } catch (CurriculumSecurityException e) {
            assertEquals(403, e.getStatus());
            assertEquals("ACD2_WRONG_RESOURCE_TYPE", e.getErrorCode());
        } catch (NullPointerException npe) {
            fail("Should reject resource type before using Connection");
        }
    }

    @Test
    public void rejectsWrongPermissionFamily() throws Exception {
        UserSecurityContext ctx = new UserSecurityContext(
                UUID.fromString("00000000-0000-0000-0000-000000000001"),
                UUID.fromString("a0000000-0000-0000-0000-000000000001"),
                false,
                "ACADEMIC_ADMIN");
        try {
            ctx.requireCurriculumFamilyPermission(null, "acd09.write", ResourceType.CURRICULUM);
            fail("Expected wrong family");
        } catch (CurriculumSecurityException e) {
            assertEquals("ACD2_WRONG_PERMISSION_FAMILY", e.getErrorCode());
        }
    }

    @Test
    public void fromHeadersFailsClosedWithoutUserId() {
        try {
            UserSecurityContext.fromHeaders(null, "a0000000-0000-0000-0000-000000000001", "ACADEMIC_ADMIN");
            fail("Expected unauthorized");
        } catch (CurriculumSecurityException e) {
            assertEquals(401, e.getStatus());
        }
    }
}
