package com.campx.cadm.users;

import com.campx.cadm.users.security.Cadm02ContactMask;
import org.junit.Assert;
import org.junit.Test;

public class Cadm02ContactMaskTest {

    @Test
    public void masksEmailKeepingFirstLocalAndDomain() {
        Assert.assertEquals("j***@college.edu", Cadm02ContactMask.maskEmail("jane.doe@college.edu"));
        Assert.assertEquals("***", Cadm02ContactMask.maskEmail("nodomain"));
        Assert.assertNull(Cadm02ContactMask.maskEmail(null));
    }

    @Test
    public void masksUsername() {
        Assert.assertEquals("a***", Cadm02ContactMask.maskUsername("alice"));
        Assert.assertEquals("*", Cadm02ContactMask.maskUsername("x"));
    }
}
