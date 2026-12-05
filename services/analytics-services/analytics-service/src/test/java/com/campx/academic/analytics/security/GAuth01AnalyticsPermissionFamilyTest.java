package com.campx.academic.analytics.security;

import com.campx.academic.analytics.exception.AnalyticsExceptions.AnalyticsForbiddenException;
import com.campx.academic.analytics.exception.AnalyticsExceptions.AnalyticsUnauthorizedException;
import org.junit.Test;

import static org.junit.Assert.*;

/** G-AUTH-01 / G-ID-01: acd10.* family + trusted UUID identity for ACD-10. */
public class GAuth01AnalyticsPermissionFamilyTest {

    @Test
    public void fromHeadersRequiresUuidIdentity() {
        UserSecurityContext ctx = UserSecurityContext.fromHeaders(
                "70a8ffae-b5ad-4c61-a401-16f220893df4",
                "a0000000-0000-0000-0000-000000000001",
                "COLLEGE_ADMIN");
        assertEquals("COLLEGE_ADMIN", ctx.getUserRole());
        assertTrue(ctx.isCollegeAdmin());
    }

    @Test(expected = AnalyticsUnauthorizedException.class)
    public void fromHeadersRejectsNonUuidUser() {
        UserSecurityContext.fromHeaders("admin-1", "a0000000-0000-0000-0000-000000000001", "COLLEGE_ADMIN");
    }

    @Test(expected = AnalyticsUnauthorizedException.class)
    public void fromHeadersRejectsMissingTenant() {
        UserSecurityContext.fromHeaders("70a8ffae-b5ad-4c61-a401-16f220893df4", null, "COLLEGE_ADMIN");
    }

    @Test(expected = AnalyticsForbiddenException.class)
    public void requireAcD10RejectsWrongFamily() throws Exception {
        UserSecurityContext ctx = UserSecurityContext.fromHeaders(
                "70a8ffae-b5ad-4c61-a401-16f220893df4",
                "a0000000-0000-0000-0000-000000000001",
                "COLLEGE_ADMIN");
        ctx.requireAcD10Permission(null, "acd01.view");
    }
}
