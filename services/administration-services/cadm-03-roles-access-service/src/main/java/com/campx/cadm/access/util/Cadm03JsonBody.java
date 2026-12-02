package com.campx.cadm.access.util;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Minimal JSON object parser for CADM-03 POST bodies (no external deps). */
public final class Cadm03JsonBody {

    private static final Pattern STRING_FIELD = Pattern.compile(
            "\"([a-zA-Z0-9_]+)\"\\s*:\\s*\"([^\"\\\\]*(\\\\.[^\"\\\\]*)*)\"");

    private Cadm03JsonBody() {
    }

    public static Map<String, String> parseStrings(byte[] bytes) {
        Map<String, String> out = new LinkedHashMap<String, String>();
        if (bytes == null || bytes.length == 0) return out;
        String raw = new String(bytes, java.nio.charset.StandardCharsets.UTF_8).trim();
        if (raw.isEmpty()) return out;
        Matcher m = STRING_FIELD.matcher(raw);
        while (m.find()) {
            out.put(m.group(1), unescape(m.group(2)));
        }
        return out;
    }

    public static Boolean parseBoolean(byte[] bytes, String key) {
        if (bytes == null) return null;
        String raw = new String(bytes, java.nio.charset.StandardCharsets.UTF_8);
        Pattern p = Pattern.compile("\"" + Pattern.quote(key) + "\"\\s*:\\s*(true|false)", Pattern.CASE_INSENSITIVE);
        Matcher m = p.matcher(raw);
        if (!m.find()) return null;
        return Boolean.valueOf("true".equalsIgnoreCase(m.group(1)));
    }

    /** Parses a JSON string array of role codes, e.g. {@code ["R10","R33"]}. */
    public static List<String> parseStringArray(byte[] bytes, String key) {
        List<String> out = new ArrayList<String>();
        if (bytes == null || bytes.length == 0) return out;
        String raw = new String(bytes, java.nio.charset.StandardCharsets.UTF_8);
        Pattern block = Pattern.compile(
                "\"" + Pattern.quote(key) + "\"\\s*:\\s*\\[([^\\]]*)\\]",
                Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
        Matcher m = block.matcher(raw);
        if (!m.find()) return out;
        Matcher strings = STRING_FIELD.matcher('[' + m.group(1) + ']');
        while (strings.find()) {
            out.add(unescape(strings.group(2)));
        }
        if (out.isEmpty()) {
            String inner = m.group(1).trim();
            if (!inner.isEmpty()) {
                for (String part : inner.split(",")) {
                    String t = part.trim().replaceAll("^\"|\"$", "");
                    if (!t.isEmpty()) out.add(t);
                }
            }
        }
        return out;
    }

    public static UUID parseUuid(Map<String, String> fields, String key) {
        String v = fields.get(key);
        if (v == null || v.trim().isEmpty()) return null;
        try {
            return UUID.fromString(v.trim());
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    private static String unescape(String s) {
        return s.replace("\\\"", "\"").replace("\\\\", "\\");
    }
}