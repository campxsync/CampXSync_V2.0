package com.campx.cadm.profile;

import com.campx.cadm.profile.service.ProfileFieldValidation;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * CADM-01-US-019 DEFAULT validation for website, email and phone.
 */
public class ProfileFieldValidationTest {

    @Test
    public void acceptsValidDelegableFields() {
        assertTrue(ProfileFieldValidation.validate("email", "college@demo.edu").valid);
        assertTrue(ProfileFieldValidation.validate("website", "https://demo.campxsync.edu").valid);
        assertTrue(ProfileFieldValidation.validate("phone", "+91 98765 43210").valid);
        assertTrue(ProfileFieldValidation.validate("website", "").valid);
    }

    @Test
    public void rejectsBadFormatsAndNonCatalogue() {
        assertFalse(ProfileFieldValidation.validate("email", "not-an-email").valid);
        assertFalse(ProfileFieldValidation.validate("website", "ftp://x").valid);
        assertFalse(ProfileFieldValidation.validate("website", "demo.edu").valid);
        assertFalse(ProfileFieldValidation.validate("phone", "123").valid);
        assertFalse(ProfileFieldValidation.validate("displayName", "X").valid);
        assertEquals("email", ProfileFieldValidation.validate("EMAIL", "a@b.co").field);
    }

    @Test
    public void catalogueMembership() {
        assertTrue(ProfileFieldValidation.isDelegableProfileField("website"));
        assertFalse(ProfileFieldValidation.isDelegableProfileField("legalName"));
    }
}
