package com.campx.cadm.directory.util;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class Cadm04JsonBody {

    private static final Pattern STRING_FIELD = Pattern.compile(
            "\"([a-zA-Z0-9_]+)\"\\s*:\\s*\"([^\"\\\\]*(\\\\.[^\"\\\\]*)*)\"");

    private Cadm04JsonBody() {
    }

    public static Map<String, String> parseStrings(byte[] bytes) {
        Map<String, String> out = new LinkedHashMap<String, String>();
        if (bytes == null || bytes.length == 0) return out;
        String raw = new String(bytes, StandardCharsets.UTF_8).trim();
        if (raw.isEmpty()) return out;
        Matcher m = STRING_FIELD.matcher(raw);
        while (m.find()) {
            out.put(m.group(1), unescape(m.group(2)));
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
