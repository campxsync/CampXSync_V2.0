package com.campx.cadm.users.security;

/**
 * US-019 DEFAULT contact mask for limited-view actors (R08).
 * Recorded DEFAULT (Step 0 mask TBC): keep first local char + domain; obscure the rest.
 */
public final class Cadm02ContactMask {
    private Cadm02ContactMask() {
    }

    public static String maskEmail(String email) {
        if (email == null || email.trim().isEmpty()) {
            return null;
        }
        String e = email.trim();
        int at = e.indexOf('@');
        if (at <= 0 || at == e.length() - 1) {
            return "***";
        }
        String local = e.substring(0, at);
        String domain = e.substring(at + 1);
        char first = local.charAt(0);
        return first + "***@" + domain;
    }

    public static String maskUsername(String username) {
        if (username == null || username.trim().isEmpty()) {
            return null;
        }
        String u = username.trim();
        if (u.length() == 1) {
            return "*";
        }
        return u.charAt(0) + "***";
    }
}
