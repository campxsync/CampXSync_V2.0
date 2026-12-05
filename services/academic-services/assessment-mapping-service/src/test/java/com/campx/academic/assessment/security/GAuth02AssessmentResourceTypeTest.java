package com.campx.academic.assessment.security;

import com.campx.academic.assessment.exception.AssessmentSecurityException;
import org.junit.Test;

import java.util.UUID;

import static org.junit.Assert.*;

/** G-AUTH-02: Timetable/Calendar resource types must not authorize Assessment Mapping. */
public class GAuth02AssessmentResourceTypeTest {

    @Test
    public void boundTypeIsAssessment() {
        assertEquals(AssessmentResourceType.ASSESSMENT, UserSecurityContext.BOUND_RESOURCE_TYPE);
    }

    @Test
    public void rejectsTimetableResourceType() throws Exception {
        UserSecurityContext ctx = new UserSecurityContext(
                UUID.fromString("00000000-0000-0000-0000-000000000001"),
                UUID.fromString("a0000000-0000-0000-0000-000000000001"),
                false,
                "ACADEMIC_ADMIN");
        try {
            ctx.requireAssessmentFamilyPermission(null, "acd09.write", AssessmentResourceType.TIMETABLE);
            fail("Expected wrong resource type");
        } catch (AssessmentSecurityException e) {
            assertEquals(403, e.getStatusCode());
            assertEquals("ACD9_WRONG_RESOURCE_TYPE", e.getErrorCode());
        }
    }

    @Test
    public void rejectsAcd03Family() throws Exception {
        UserSecurityContext ctx = new UserSecurityContext(
                UUID.fromString("00000000-0000-0000-0000-000000000001"),
                UUID.fromString("a0000000-0000-0000-0000-000000000001"),
                false,
                "ACADEMIC_ADMIN");
        try {
            ctx.requireAssessmentFamilyPermission(null, "acd03.write", AssessmentResourceType.ASSESSMENT);
            fail("Expected wrong family");
        } catch (AssessmentSecurityException e) {
            assertEquals("ACD9_WRONG_PERMISSION_FAMILY", e.getErrorCode());
        }
    }
}
