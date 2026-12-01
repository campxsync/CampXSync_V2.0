package com.campx.cadm.users;

import com.campx.cadm.users.exception.ProfileVersionConflictException;
import org.junit.Assert;
import org.junit.Test;

public class ProfileVersionConflictTest {

    @Test
    public void conflictCarriesExpectedAndCurrentVersions() {
        ProfileVersionConflictException ex = new ProfileVersionConflictException(3, Integer.valueOf(5));
        Assert.assertEquals(3, ex.getExpectedVersion());
        Assert.assertEquals(Integer.valueOf(5), ex.getCurrentVersion());
        Assert.assertEquals("CADM02_VERSION_CONFLICT", ex.getErrorCode());
    }
}
