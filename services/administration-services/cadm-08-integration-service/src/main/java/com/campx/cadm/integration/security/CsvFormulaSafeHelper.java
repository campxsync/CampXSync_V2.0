package com.campx.cadm.integration.security;

/**
 * Spreadsheet-formula-safe export helper (US-033).
 * Neutralises values that could execute as formulas when opened in spreadsheets.
 */
public final class CsvFormulaSafeHelper {

    private CsvFormulaSafeHelper() {
    }

    public static String neutralize(String value) {
        if (value == null || value.isEmpty()) {
            return value;
        }
        char c = value.charAt(0);
        if (c == '=' || c == '+' || c == '-' || c == '@') {
            return "'" + value;
        }
        return value;
    }
}
