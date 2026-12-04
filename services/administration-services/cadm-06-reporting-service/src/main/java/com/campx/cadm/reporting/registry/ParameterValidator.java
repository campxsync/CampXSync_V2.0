package com.campx.cadm.reporting.registry;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Strict server-side parameter validator (US-016).
 * Rejects unknown, malformed, out-of-range, or SQL/injection-style inputs.
 */
public final class ParameterValidator {

    public static final class ValidationException extends RuntimeException {
        public ValidationException(String message) {
            super(message);
        }
    }

    private ParameterValidator() {
    }

    public static Map<String, Object> validate(ReportDefinition def, Map<String, Object> rawParams) {
        Map<String, Object> input = rawParams == null ? new LinkedHashMap<String, Object>() : rawParams;
        Map<String, Object> validated = new LinkedHashMap<String, Object>();

        for (Map.Entry<String, Object> entry : input.entrySet()) {
            String key = entry.getKey();
            if (key == null || !def.parameters.containsKey(key)) {
                throw new ValidationException("Unknown parameter: " + String.valueOf(key));
            }
            ReportDefinition.ParameterSpec spec = def.parameters.get(key);
            Object val = entry.getValue();
            if (val == null || String.valueOf(val).trim().isEmpty()) {
                continue;
            }
            String str = String.valueOf(val).trim();
            rejectInjectionStyle(key, str);

            if ("INTEGER".equalsIgnoreCase(spec.type)) {
                int parsed;
                try {
                    parsed = Integer.parseInt(str);
                } catch (NumberFormatException e) {
                    throw new ValidationException("Parameter '" + key + "' must be an integer.");
                }
                if (spec.minInt != null && parsed < spec.minInt.intValue()) {
                    throw new ValidationException("Parameter '" + key + "' is below minimum " + spec.minInt + ".");
                }
                if (spec.maxInt != null && parsed > spec.maxInt.intValue()) {
                    throw new ValidationException("Parameter '" + key + "' exceeds maximum " + spec.maxInt + ".");
                }
                validated.put(key, Integer.valueOf(parsed));
            } else if ("UUID".equalsIgnoreCase(spec.type)) {
                try {
                    validated.put(key, UUID.fromString(str).toString());
                } catch (IllegalArgumentException e) {
                    throw new ValidationException("Parameter '" + key + "' must be a valid UUID.");
                }
            } else if ("DATE".equalsIgnoreCase(spec.type)) {
                try {
                    validated.put(key, LocalDate.parse(str).toString());
                } catch (Exception e) {
                    throw new ValidationException("Parameter '" + key + "' must be an ISO date (YYYY-MM-DD).");
                }
            } else {
                if (str.length() > 64) {
                    throw new ValidationException("Parameter '" + key + "' exceeds maximum length 64.");
                }
                validated.put(key, str);
            }
        }

        for (ReportDefinition.ParameterSpec spec : def.parameters.values()) {
            if (spec.required && !validated.containsKey(spec.name)) {
                throw new ValidationException("Required parameter missing: " + spec.name);
            }
        }
        return validated;
    }

    private static void rejectInjectionStyle(String key, String value) {
        String lower = value.toLowerCase();
        if (lower.contains(";") || lower.contains("--") || lower.contains("/*")
                || lower.contains(" union ") || lower.contains(" select ")
                || lower.contains(" drop ") || lower.contains("' or ")) {
            throw new ValidationException("Invalid characters in parameter '" + key + "'.");
        }
    }
}
