package com.campx.cadm.profile;

import com.campx.cadm.profile.service.VersionCheck;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * CADM-01-US-009 version check (service-level).
 * Plain language: stale save must refuse; concurrent saves — exactly one wins.
 */
public class VersionCheckTest {

    @Test
    public void matchingVersionAccepted() {
        VersionCheck.Result r = VersionCheck.check(Integer.valueOf(3), Integer.valueOf(3));
        assertTrue(r.accepted);
        assertEquals("OK", r.code);
    }

    @Test
    public void staleVersionRefused() {
        VersionCheck.Result r = VersionCheck.check(Integer.valueOf(2), Integer.valueOf(5));
        assertFalse(r.accepted);
        assertEquals("CADM01_VERSION_CONFLICT", r.code);
        assertEquals(5, r.winnerVersion);
    }

    @Test
    public void missingExpectedRefused() {
        VersionCheck.Result r = VersionCheck.check(null, Integer.valueOf(1));
        assertFalse(r.accepted);
        assertEquals("CADM01_VERSION_REQUIRED", r.code);
    }

    @Test
    public void concurrentSavesExactlyOneWins() {
        int[] result = VersionCheck.concurrentWinners(7, 7, 7);
        assertEquals("exactly one winner", 1, result[0]);
        assertEquals(8, result[1]);
    }
}
