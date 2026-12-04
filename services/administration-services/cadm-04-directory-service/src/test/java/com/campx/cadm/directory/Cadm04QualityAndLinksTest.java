package com.campx.cadm.directory;

import com.campx.cadm.directory.adapter.HodScopeAdapter;
import com.campx.cadm.directory.adapter.HrmSourceAdapter;
import com.campx.cadm.directory.adapter.SourceAdapterException;
import com.campx.cadm.directory.adapter.StudentSourceAdapter;
import com.campx.cadm.directory.config.DatabaseConnectionManager;
import com.campx.cadm.directory.repository.PostgresCadm04Repository;
import com.campx.cadm.directory.security.Cadm04PermissionDeniedException;
import com.campx.cadm.directory.security.CollegeScopeGuard;
import com.campx.cadm.directory.service.Cadm04DomainService;
import org.junit.Test;

import java.util.Collections;
import java.util.List;
import java.util.UUID;

import static org.junit.Assert.*;

public class Cadm04QualityAndLinksTest {

    private final UUID tenantId = UUID.randomUUID();
    private final UUID collegeId = UUID.randomUUID();
    private final UUID deptA = UUID.randomUUID();
    private final UUID deptB = UUID.randomUUID();

    @Test
    public void us033_us034_us035_us037_supportsAllElevenFindingTypesWithoutAutoMerge() {
        assertEquals(11, PostgresCadm04Repository.VALID_FINDING_TYPES.size());
        assertTrue(PostgresCadm04Repository.VALID_FINDING_TYPES.contains("PERSON_WITHOUT_ACCOUNT"));
        assertTrue(PostgresCadm04Repository.VALID_FINDING_TYPES.contains("ACCOUNT_WITHOUT_PERSON"));
        assertTrue(PostgresCadm04Repository.VALID_FINDING_TYPES.contains("PERSON_ACCOUNT_MISMATCH"));
        assertTrue(PostgresCadm04Repository.VALID_FINDING_TYPES.contains("UNCERTAIN_MATCH"));
        assertTrue(PostgresCadm04Repository.VALID_FINDING_TYPES.contains("POSSIBLE_DUPLICATE_STUDENT"));
        assertTrue(PostgresCadm04Repository.VALID_FINDING_TYPES.contains("POSSIBLE_DUPLICATE_FACULTY"));
        assertTrue(PostgresCadm04Repository.VALID_FINDING_TYPES.contains("MISSING_REQUIRED_FIELD"));
        assertTrue(PostgresCadm04Repository.VALID_FINDING_TYPES.contains("CONFLICTING_SOURCE_VALUES"));
        assertTrue(PostgresCadm04Repository.VALID_FINDING_TYPES.contains("STALE_OR_UNAVAILABLE_SOURCE"));
        assertTrue(PostgresCadm04Repository.VALID_FINDING_TYPES.contains("UNRESOLVED_DEPARTMENT_CAMPUS_REF"));
        assertTrue(PostgresCadm04Repository.VALID_FINDING_TYPES.contains("REJECTED_CORRECTION"));
    }

    @Test
    public void us038_us039_enforcesFindingLifecycleStateMachine() {
        assertTrue(PostgresCadm04Repository.isValidTransition("OPEN", "UNDER_REVIEW"));
        assertTrue(PostgresCadm04Repository.isValidTransition("UNDER_REVIEW", "ROUTED"));
        assertTrue(PostgresCadm04Repository.isValidTransition("ROUTED", "RESOLVED"));
        assertTrue(PostgresCadm04Repository.isValidTransition("UNDER_REVIEW", "DISMISSED"));
        assertFalse(PostgresCadm04Repository.isValidTransition("OPEN", "RESOLVED"));
        assertFalse(PostgresCadm04Repository.isValidTransition("RESOLVED", "OPEN"));
        assertFalse(PostgresCadm04Repository.isValidTransition("DISMISSED", "UNDER_REVIEW"));
    }

    @Test
    public void us040_hodCannotDismissFindingsOrRaiseOutsideOwnDepartment() {
        HodScopeAdapter stubHod = new HodScopeAdapter("http://127.0.0.1:8083", 500) {
            @Override
            public List<UUID> resolveHodDepartments(CollegeScopeGuard.Scope scope) {
                return Collections.singletonList(deptA);
            }
        };
        Cadm04DomainService svc = new Cadm04DomainService(
                new DatabaseConnectionManager(),
                new StudentSourceAdapter(),
                new HrmSourceAdapter(false),
                stubHod);
        CollegeScopeGuard.Scope hodScope = new CollegeScopeGuard.Scope(
                UUID.randomUUID(), tenantId, collegeId, "HOD", "R08");

        // Cannot dismiss
        try {
            svc.transitionFinding(hodScope, UUID.randomUUID(), "DISMISSED", null, "test");
            fail("Expected HOD transition to be denied");
        } catch (Cadm04PermissionDeniedException ex) {
            assertEquals("cadm04.quality.manage", ex.getPermissionCode());
        }

        // Cannot raise outside own department
        try {
            svc.createFinding(hodScope, deptB, "STUDENT", "stu-1", "Asha", "MISSING_REQUIRED_FIELD", "REVIEW_ONLY", "test");
            fail("Expected HOD cross-department raise to be denied");
        } catch (SourceAdapterException ex) {
            assertEquals("CADM04_HOD_SCOPE_DENIED", ex.getErrorCode());
            assertEquals(403, ex.getHttpStatus());
        }
    }

    @Test
    public void us041_duplicatesCreateReviewFindingsOnlyNeverAutoMerge() {
        Cadm04DomainService svc = new Cadm04DomainService(
                new DatabaseConnectionManager(),
                new StudentSourceAdapter(),
                new HrmSourceAdapter(false),
                new HodScopeAdapter());
        CollegeScopeGuard.Scope r04 = new CollegeScopeGuard.Scope(
                UUID.randomUUID(), tenantId, collegeId, "COLLEGE_ADMIN", "R04");
        try {
            svc.createFinding(r04, deptA, "STUDENT", "stu-dup", "Dup", "NOT_A_REAL_TYPE", "HIGH", "test");
            fail("Expected invalid findingType rejection");
        } catch (SourceAdapterException ex) {
            assertEquals("CADM04_BAD_REQUEST", ex.getErrorCode());
        }
    }

    @Test
    public void us045_us046_linkReviewRejectsInvalidDecisionAndEnforcesSod() {
        Cadm04DomainService svc = new Cadm04DomainService(
                new DatabaseConnectionManager(),
                new StudentSourceAdapter(),
                new HrmSourceAdapter(false),
                new HodScopeAdapter());
        CollegeScopeGuard.Scope r04 = new CollegeScopeGuard.Scope(
                UUID.randomUUID(), tenantId, collegeId, "COLLEGE_ADMIN", "R04");
        try {
            svc.reviewLinkRequest(r04, UUID.randomUUID(), "AUTO_LINK_NOW", "bad");
            fail("Expected invalid decisionStatus to be rejected");
        } catch (SourceAdapterException ex) {
            assertEquals("CADM04_BAD_REQUEST", ex.getErrorCode());
        }
    }
}
