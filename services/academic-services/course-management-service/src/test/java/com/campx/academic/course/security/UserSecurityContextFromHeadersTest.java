package com.campx.academic.course.security;

import com.campx.academic.course.exception.CourseSecurityException;
import org.junit.Test;

import java.util.UUID;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

public class UserSecurityContextFromHeadersTest {

    @Test(expected = CourseSecurityException.class)
    public void rejectsMissingUserId() {
        UserSecurityContext.fromHeaders(null, UUID.randomUUID().toString());
    }

    @Test(expected = CourseSecurityException.class)
    public void rejectsMissingTenantId() {
        UserSecurityContext.fromHeaders(UUID.randomUUID().toString(), null);
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsInvalidUserUuid() {
        UserSecurityContext.fromHeaders("not-a-uuid", UUID.randomUUID().toString());
    }

    @Test
    public void acceptsExplicitUuidsWithoutDefaultAdminFallback() {
        UUID userId = UUID.randomUUID();
        UUID tenantId = UUID.randomUUID();
        UserSecurityContext ctx = UserSecurityContext.fromHeaders(userId.toString(), tenantId.toString());
        assertEquals(userId, ctx.getUserId());
        assertEquals(tenantId, ctx.getTenantId());
        assertNull(ctx.getUserRole());
    }

    @Test
    public void includesOptionalUserRole() {
        UUID userId = UUID.randomUUID();
        UUID tenantId = UUID.randomUUID();
        UserSecurityContext ctx = UserSecurityContext.fromHeaders(
                userId.toString(), tenantId.toString(), "ACADEMIC_ADMIN");
        assertEquals("ACADEMIC_ADMIN", ctx.getUserRole());
    }
}