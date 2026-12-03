package com.campx.cadm.directory;

import com.campx.cadm.directory.adapter.HodScopeAdapter;
import com.campx.cadm.directory.adapter.HrmSourceAdapter;
import com.campx.cadm.directory.adapter.StudentSourceAdapter;
import com.campx.cadm.directory.config.DatabaseConnectionManager;
import com.campx.cadm.directory.repository.PostgresCadm04Repository;
import com.campx.cadm.directory.security.Cadm04PermissionDeniedException;
import com.campx.cadm.directory.security.CollegeScopeGuard;
import com.campx.cadm.directory.service.Cadm04DomainService;
import org.junit.Test;

import java.util.UUID;

import static org.junit.Assert.*;

public class Cadm04QualityAndLinksTest {

    @Test
    public void enforcesFindingLifecycleStateMachine() {
        assertTrue(PostgresCadm04Repository.isValidTransition("OPEN", "UNDER_REVIEW"));
        assertTrue(PostgresCadm04Repository.isValidTransition("UNDER_REVIEW", "ROUTED"));
        assertTrue(PostgresCadm04Repository.isValidTransition("ROUTED", "RESOLVED"));
        assertTrue(PostgresCadm04Repository.isValidTransition("UNDER_REVIEW", "DISMISSED"));
        assertFalse(PostgresCadm04Repository.isValidTransition("OPEN", "RESOLVED"));
        assertFalse(PostgresCadm04Repository.isValidTransition("RESOLVED", "OPEN"));
        assertFalse(PostgresCadm04Repository.isValidTransition("DISMISSED", "UNDER_REVIEW"));
    }

    @Test
    public void hodCannotDismissOrTransitionFindings() {
        Cadm04DomainService svc = new Cadm04DomainService(
                new DatabaseConnectionManager(),
                new StudentSourceAdapter(),
                new HrmSourceAdapter(false),
                new HodScopeAdapter());
        CollegeScopeGuard.Scope hodScope = new CollegeScopeGuard.Scope(
                UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), "HOD", "R08");
        try {
            svc.transitionFinding(hodScope, UUID.randomUUID(), "DISMISSED", null, "test");
            fail("Expected HOD transition to be denied");
        } catch (Cadm04PermissionDeniedException ex) {
            assertEquals("cadm04.quality.manage", ex.getPermissionCode());
        }
    }
}
