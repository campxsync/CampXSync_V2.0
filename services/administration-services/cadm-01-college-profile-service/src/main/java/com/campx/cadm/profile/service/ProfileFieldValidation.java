package com.campx.cadm.profile.service;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * CADM-01-US-019 profile field validation for website, email and phone.
 *
 * <p><b>DEFAULT</b> rules — legacy college-admin-service had no reusable validators for these
 * contact fields (NOT FOUND). Minimal format checks only; OWNER-OPEN for a stricter catalogue.
 */
public final class ProfileFieldValidation {

    public static final Set<String> DELEGABLE_PROFILE_FIELDS = CollectionsUnmodifiable(
            "website", "email", "phone");

    private static final Pattern EMAIL = Pattern.compile(
            "^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$");
    private static final Pattern WEBSITE = Pattern.compile(
            "^https?://[A-Za-z0-9][A-Za-z0-9.\\-]*(\\.[A-Za-z]{2,})?(:[0-9]+)?(/\\S*)?$",
            Pattern.CASE_INSENSITIVE);

    private ProfileFieldValidation() {
    }

    public static boolean isDelegableProfileField(String field) {
        return field != null && DELEGABLE_PROFILE_FIELDS.contains(field.trim().toLowerCase(Locale.ROOT));
    }

    public static Result validate(String field, String value) {
        if (field == null || field.trim().isEmpty()) {
            return Result.invalid("field", "A profile field name is required.");
        }
        String f = field.trim().toLowerCase(Locale.ROOT);
        if (!DELEGABLE_PROFILE_FIELDS.contains(f)) {
            return Result.invalid(f, "Only website, email and phone may be edited under the first catalogue.");
        }
        String v = value == null ? "" : value.trim();
        if (v.isEmpty()) {
            // Optional fields may be cleared
            return Result.ok(f, "");
        }
        if ("email".equals(f)) {
            if (!EMAIL.matcher(v).matches() || v.length() > 254) {
                return Result.invalid(f, "Enter a valid email address (DEFAULT format check).");
            }
            return Result.ok(f, v);
        }
        if ("website".equals(f)) {
            if (!WEBSITE.matcher(v).matches() || v.length() > 500) {
                return Result.invalid(f, "Website must start with http:// or https:// (DEFAULT format check).");
            }
            return Result.ok(f, v);
        }
        if ("phone".equals(f)) {
            String digits = v.replaceAll("[^0-9]", "");
            if (digits.length() < 7 || digits.length() > 20) {
                return Result.invalid(f, "Phone must contain 7–20 digits (DEFAULT format check).");
            }
            if (!v.matches("^[0-9+()\\-.\\s]+$")) {
                return Result.invalid(f, "Phone may only include digits, spaces, +, -, ., and parentheses.");
            }
            return Result.ok(f, v);
        }
        return Result.invalid(f, "Unsupported field.");
    }

    public static final class Result {
        public final boolean valid;
        public final String field;
        public final String normalizedValue;
        public final String message;

        private Result(boolean valid, String field, String normalizedValue, String message) {
            this.valid = valid;
            this.field = field;
            this.normalizedValue = normalizedValue;
            this.message = message;
        }

        public static Result ok(String field, String value) {
            return new Result(true, field, value, "ok");
        }

        public static Result invalid(String field, String message) {
            return new Result(false, field, null, message);
        }
    }

    private static Set<String> CollectionsUnmodifiable(String... values) {
        return java.util.Collections.unmodifiableSet(new HashSet<String>(Arrays.asList(values)));
    }
}
