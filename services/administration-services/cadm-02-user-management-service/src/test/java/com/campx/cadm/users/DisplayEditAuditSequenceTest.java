package com.campx.cadm.users;

import com.campx.cadm.users.audit.DisplayEditAuditSequence;
import org.junit.Assert;
import org.junit.Test;

public class DisplayEditAuditSequenceTest {

    @Test
    public void fieldNamesAreDisplayOnlyAndExcludeSecrets() {
        String names = DisplayEditAuditSequence.FIELD_NAMES.toLowerCase();
        Assert.assertTrue(names.contains("fullname"));
        Assert.assertTrue(names.contains("username"));
        Assert.assertFalse(names.contains("password"));
        Assert.assertFalse(names.contains("token"));
        Assert.assertFalse(names.contains("email"));
        Assert.assertFalse(names.contains("accountcategory"));
    }
}
