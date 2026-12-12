package com.campx.hrm.recruitment;

import com.campx.hrm.recruitment.engine.Hrm06StateMachine;
import com.campx.hrm.recruitment.integration.Hrm06DownstreamClient;
import com.campx.hrm.recruitment.security.Hrm06SecurityContext;
import com.campx.hrm.recruitment.security.SecurityMasker;
import com.campx.hrm.recruitment.util.ProblemJson;
import org.junit.Before;
import org.junit.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import static org.junit.Assert.*;

/**
 * Unit, Security, Masking, State Machine, Quorum & Architecture Conformance tests for HRM-06.
 */
public class Hrm06UnitAndSecurityTest {

    private UUID tenantId;
    private UUID userId;

    @Before
    public void setUp() {
        System.setProperty("campx.internal.auth.enabled", "false");
        tenantId = UUID.randomUUID();
        userId = UUID.randomUUID();
    }

    private Hrm06SecurityContext ctx(String role) {
        return new Hrm06SecurityContext(tenantId, userId, null, UUID.randomUUID(), UUID.randomUUID(), null, role, "corr-test");
    }

    @Test
    public void testStateMachineBlocksStageSkippingAndRequiresRejectionReason() {
        Hrm06StateMachine.validateTransition("APPLIED", "SHORTLISTED", ctx("HR_OFFICER"), null);
        try {
            Hrm06StateMachine.validateTransition("APPLIED", "OFFER_EXTENDED", ctx("HR_MANAGER"), null);
            fail("Expected stage skip to throw 422");
        } catch (ProblemJson.ApiException ex) {
            assertEquals(422, ex.getStatus());
            assertEquals("HRM06_INVALID_TRANSITION", ex.getCode());
        }
        try {
            Hrm06StateMachine.validateTransition("APPLIED", "REJECTED", ctx("HR_OFFICER"), "");
            fail("Expected missing rejection reason to throw 422");
        } catch (ProblemJson.ApiException ex) {
            assertEquals(422, ex.getStatus());
            assertEquals("HRM06_REASON_REQUIRED", ex.getCode());
        }
        try {
            Hrm06StateMachine.validateTransition("APPLIED", "SHORTLISTED", ctx("COLLEGE_ADMIN"), null);
            fail("Expected R04 College Admin mutation to throw 403");
        } catch (ProblemJson.ApiException ex) {
            assertEquals(403, ex.getStatus());
        }
    }

    @Test
    public void testQuorumAndMeritGateEnforcesMajorityAndNoHireVeto() {
        Hrm06StateMachine.validateQuorumAndMerit(2, Arrays.asList("HIRE", "STRONG_HIRE"));
        try {
            Hrm06StateMachine.validateQuorumAndMerit(2, Arrays.asList("STRONG_HIRE", "NO_HIRE"));
            fail("Expected NO_HIRE veto to fail");
        } catch (ProblemJson.ApiException ex) {
            assertEquals(422, ex.getStatus());
            assertEquals("QUORUM_OR_RECOMMENDATION_FAILED", ex.getCode());
        }
        try {
            Hrm06StateMachine.validateQuorumAndMerit(3, Collections.singletonList("HIRE"));
            fail("Expected unmet quorum to fail");
        } catch (ProblemJson.ApiException ex) {
            assertEquals(422, ex.getStatus());
        }
    }

    @Test
    public void testRoleBasedApiResponseMaskingR1ToR4() {
        Map<String, Object> offer = new LinkedHashMap<String, Object>();
        offer.put("id", UUID.randomUUID().toString());
        offer.put("proposedCtc", "1200000.00");
        offer.put("consolidatedPay", "950000.00");
        offer.put("acceptanceIp", "10.0.0.5");

        Map<String, Object> r04View = Hrm06StateMachine.maskOfferForRole(offer, ctx("COLLEGE_ADMIN"));
        assertFalse(r04View.containsKey("proposedCtc"));
        assertFalse(r04View.containsKey("consolidatedPay"));

        Map<String, Object> r28View = Hrm06StateMachine.maskOfferForRole(offer, ctx("AUDITOR"));
        assertEquals("[R4_MASKED]", r28View.get("proposedCtc"));
        assertFalse(r28View.containsKey("acceptanceIp"));

        Map<String, Object> r17View = Hrm06StateMachine.maskOfferForRole(offer, ctx("HR_MANAGER"));
        assertEquals("1200000.00", r17View.get("proposedCtc"));
    }

    @Test
    public void testSecurityMaskerZeroLeakAndR4AesGcmRoundtrip() {
        String raw = "Bearer eyJhbGciOiJIUzI1NiJ9.abc.xyz email=john.doe@college.edu phone=9876543210 pan=ABCDE1234F proposedCtc=1500000";
        String masked = SecurityMasker.mask(raw);
        assertFalse(masked.contains("eyJhbGci"));
        assertFalse(masked.contains("john.doe@college.edu"));
        assertFalse(masked.contains("9876543210"));
        assertFalse(masked.contains("ABCDE1234F"));
        assertFalse(masked.contains("1500000"));

        String enc = SecurityMasker.encryptR4("12345678901234");
        assertTrue(enc.startsWith("kv1:v1:"));
        assertEquals("12345678901234", SecurityMasker.decryptR4(enc));
        assertEquals("**********1234", SecurityMasker.maskIdentifier("12345678901234"));
    }

    @Test
    public void testRoleNormalizationRatifiesR40DeniesR30GuestAndMapsHrm01() {
        assertEquals("CANDIDATE", Hrm06SecurityContext.normalizeRole("R40"));
        assertEquals("CANDIDATE", Hrm06SecurityContext.normalizeRole("CANDIDATE"));
        assertEquals("GUEST", Hrm06SecurityContext.normalizeRole("R30"));
        assertEquals("GUEST", Hrm06SecurityContext.normalizeRole("GUEST"));
        assertTrue("R30 must be hard-denied in HRM-06", Hrm06SecurityContext.HARD_DENIED_ROLES.contains("R30"));
        assertTrue("GUEST must be hard-denied in HRM-06", Hrm06SecurityContext.HARD_DENIED_ROLES.contains("GUEST"));
        assertFalse("CANDIDATE (R40) must NOT be hard-denied", Hrm06SecurityContext.HARD_DENIED_ROLES.contains("CANDIDATE"));
        assertEquals("PUBLIC_CAREERS", Hrm06SecurityContext.normalizeRole("PUBLIC_CAREERS"));
        assertEquals("EXTERNAL_PANELIST", Hrm06SecurityContext.normalizeRole("EXTERNAL_PANELIST"));
        assertEquals("PERMANENT", Hrm06DownstreamClient.mapEmploymentTypeForHrm01("REGULAR"));
        assertEquals("CONTRACT", Hrm06DownstreamClient.mapEmploymentTypeForHrm01("CONTRACT"));
    }

    @Test
    public void testArchitectureConstraintUS041ZeroSpringKafkaRedisOrDirectForeignSql() throws Exception {
        String pom = new String(Files.readAllBytes(Paths.get("pom.xml")), StandardCharsets.UTF_8);
        assertFalse("Zero Spring Boot allowed", pom.toLowerCase().contains("spring-boot"));
        assertFalse("Zero Kafka allowed", pom.toLowerCase().contains("kafka"));
        assertFalse("Zero Redis allowed", pom.toLowerCase().contains("jedis") || pom.toLowerCase().contains("lettuce"));

        String svc = new String(Files.readAllBytes(
                Paths.get("src/main/java/com/campx/hrm/recruitment/service/Hrm06DomainService.java")), StandardCharsets.UTF_8);
        assertFalse("Zero direct SQL writes to hrm.employees", svc.contains("INSERT INTO hrm.employees") || svc.contains("UPDATE hrm.employees"));
        assertFalse("Zero direct SQL writes to hrm.salary_fixations", svc.contains("INSERT INTO hrm.salary_fixations"));
        assertFalse("Zero STM-02 student admissions references", svc.contains("stu.applications"));
    }
}
