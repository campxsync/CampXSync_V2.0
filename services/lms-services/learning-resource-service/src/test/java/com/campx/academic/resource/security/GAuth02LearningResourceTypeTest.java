package com.campx.academic.resource.security;

import com.campx.academic.resource.exception.ResourceSecurityException;
import org.junit.Test;

import java.util.UUID;

import static org.junit.Assert.*;

/** G-AUTH-02 / G-LR-01: only LEARNING_RESOURCE + lms07.* family for this service. */
public class GAuth02LearningResourceTypeTest {

    @Test
    public void boundTypeIsLearningResource() {
        assertEquals(LearningResourceType.LEARNING_RESOURCE, UserSecurityContext.BOUND_RESOURCE_TYPE);
    }

    @Test
    public void rejectsAcd08PermissionFamily() throws Exception {
        UserSecurityContext ctx = new UserSecurityContext(
                UUID.fromString("00000000-0000-0000-0000-000000000001"),
                UUID.fromString("a0000000-0000-0000-0000-000000000001"),
                false,
                "ACADEMIC_ADMIN");
        try {
            ctx.requireLms07Permission(null, "acd08.write", LearningResourceType.LEARNING_RESOURCE);
            fail("Expected wrong permission family");
        } catch (ResourceSecurityException e) {
            assertEquals(403, e.getStatusCode());
            assertEquals("ACD_RESOURCE_WRONG_PERMISSION_FAMILY", e.getErrorCode());
        }
    }

    @Test
    public void rejectsWrongResourceTypeWhenEnumExtendedLater() throws Exception {
        UserSecurityContext ctx = new UserSecurityContext(
                UUID.fromString("00000000-0000-0000-0000-000000000001"),
                UUID.fromString("a0000000-0000-0000-0000-000000000001"),
                false,
                "ACADEMIC_ADMIN");
        try {
            ctx.requireLms07Permission(null, "lms07.write", null);
            fail("Expected wrong resource type");
        } catch (ResourceSecurityException e) {
            assertEquals("ACD_RESOURCE_WRONG_RESOURCE_TYPE", e.getErrorCode());
        }
    }
}