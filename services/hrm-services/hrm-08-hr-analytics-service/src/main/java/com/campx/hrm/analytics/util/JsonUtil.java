package com.campx.hrm.analytics.util;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Minimal zero-dependency JSON parser/serializer for Java 8 plain JDK HttpServer.
 */
public final class JsonUtil {

    private JsonUtil() {}

    public static String toJson(Object value) {
        StringBuilder sb = new StringBuilder();
        writeValue(sb, value);
        return sb.toString();
    }

    @SuppressWarnings("unchecked")
    private static void writeValue(StringBuilder sb, Object value) {
        if (value == null) {
            sb.append("null");
        } else if (value instanceof String) {
            writeString(sb, (String) value);
        } else if (value instanceof Number || value instanceof Boolean) {
            sb.append(value.toString());
        } else if (value instanceof Map) {
            sb.append('{');
            boolean first = true;
            for (Map.Entry<?, ?> e : ((Map<?, ?>) value).entrySet()) {
                if (!first) sb.append(',');
                first = false;
                writeString(sb, String.valueOf(e.getKey()));
                sb.append(':');
                writeValue(sb, e.getValue());
            }
            sb.append('}');
        } else if (value instanceof Collection) {
            sb.append('[');
            boolean first = true;
            for (Object item : (Collection<?>) value) {
                if (!first) sb.append(',');
                first = false;
                writeValue(sb, item);
            }
            sb.append(']');
        } else {
            writeString(sb, value.toString());
        }
    }

    private static void writeString(StringBuilder sb, String s) {
        sb.append('"');
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '"': sb.append("\\\""); break;
                case '\\': sb.append("\\\\"); break;
                case '\b': sb.append("\\b"); break;
                case '\f': sb.append("\\f"); break;
                case '\n': sb.append("\\n"); break;
                case '\r': sb.append("\\r"); break;
                case '\t': sb.append("\\t"); break;
                default:
                    if (c < 0x20) {
                        sb.append(String.format("\\u%04x", (int) c));
                    } else {
                        sb.append(c);
                    }
            }
        }
        sb.append('"');
    }

    @SuppressWarnings("unchecked")
    public static Map<String, Object> parseObject(String json) {
        if (json == null || json.trim().isEmpty()) {
            return new LinkedHashMap<String, Object>();
        }
        Object parsed = new Parser(json).parse();
        if (parsed instanceof Map) {
            return (Map<String, Object>) parsed;
        }
        throw new IllegalArgumentException("Expected JSON object");
    }

    public static Object parseAny(String json) {
        if (json == null || json.trim().isEmpty()) {
            return null;
        }
        return new Parser(json).parse();
    }

    public static String str(Map<String, Object> map, String key) {
        if (map == null) return null;
        Object v = map.get(key);
        return v == null ? null : String.valueOf(v).trim();
    }

    public static Integer intOrNull(Map<String, Object> map, String key) {
        if (map == null) return null;
        Object v = map.get(key);
        if (v == null) return null;
        if (v instanceof Number) return Integer.valueOf(((Number) v).intValue());
        String s = String.valueOf(v).trim();
        return s.isEmpty() ? null : Integer.valueOf(Integer.parseInt(s));
    }

    public static Boolean boolOrNull(Map<String, Object> map, String key) {
        if (map == null) return null;
        Object v = map.get(key);
        if (v == null) return null;
        if (v instanceof Boolean) return (Boolean) v;
        return Boolean.valueOf(Boolean.parseBoolean(String.valueOf(v).trim()));
    }

    @SuppressWarnings("unchecked")
    public static List<String> stringList(Map<String, Object> map, String key) {
        List<String> out = new ArrayList<String>();
        if (map == null) return out;
        Object v = map.get(key);
        if (v instanceof List) {
            for (Object o : (List<Object>) v) {
                if (o != null && !String.valueOf(o).trim().isEmpty()) {
                    out.add(String.valueOf(o).trim());
                }
            }
        }
        return out;
    }

    private static final class Parser {
        private static final int MAX_NESTING_DEPTH = 32;
        private final String s;
        private int pos;
        private int depth;

        Parser(String s) {
            this.s = s;
        }

        Object parse() {
            skipWs();
            Object v = readValue();
            skipWs();
            if (pos != s.length()) {
                throw new IllegalArgumentException("Unexpected trailing characters in JSON at pos " + pos);
            }
            return v;
        }

        private void skipWs() {
            while (pos < s.length() && Character.isWhitespace(s.charAt(pos))) pos++;
        }

        private Object readValue() {
            skipWs();
            if (pos >= s.length()) throw new IllegalArgumentException("Unexpected end of JSON");
            char c = s.charAt(pos);
            if (c == '{') return readObject();
            if (c == '[') return readArray();
            if (c == '"') return readString();
            if (c == 't') {
                if (pos + 4 > s.length() || !"true".equals(s.substring(pos, pos + 4))) {
                    throw new IllegalArgumentException("Invalid JSON literal");
                }
                pos += 4;
                return Boolean.TRUE;
            }
            if (c == 'f') {
                if (pos + 5 > s.length() || !"false".equals(s.substring(pos, pos + 5))) {
                    throw new IllegalArgumentException("Invalid JSON literal");
                }
                pos += 5;
                return Boolean.FALSE;
            }
            if (c == 'n') {
                if (pos + 4 > s.length() || !"null".equals(s.substring(pos, pos + 4))) {
                    throw new IllegalArgumentException("Invalid JSON literal");
                }
                pos += 4;
                return null;
            }
            return readNumber();
        }

        private Map<String, Object> readObject() {
            if (++depth > MAX_NESTING_DEPTH) {
                throw new IllegalArgumentException("JSON nesting depth exceeds maximum of " + MAX_NESTING_DEPTH);
            }
            try {
                Map<String, Object> m = new LinkedHashMap<String, Object>();
                pos++; // '{'
                skipWs();
                if (pos < s.length() && s.charAt(pos) == '}') { pos++; return m; }
                while (pos < s.length()) {
                    skipWs();
                    String key = readString();
                    skipWs();
                    if (pos >= s.length() || s.charAt(pos) != ':') throw new IllegalArgumentException("Expected ':'");
                    pos++;
                    Object val = readValue();
                    m.put(key, val);
                    skipWs();
                    if (pos < s.length() && s.charAt(pos) == ',') { pos++; continue; }
                    if (pos < s.length() && s.charAt(pos) == '}') { pos++; return m; }
                    throw new IllegalArgumentException("Expected ',' or '}' at pos " + pos);
                }
                throw new IllegalArgumentException("Unterminated JSON object");
            } finally {
                depth--;
            }
        }

        private List<Object> readArray() {
            if (++depth > MAX_NESTING_DEPTH) {
                throw new IllegalArgumentException("JSON nesting depth exceeds maximum of " + MAX_NESTING_DEPTH);
            }
            try {
                List<Object> list = new ArrayList<Object>();
                pos++; // '['
                skipWs();
                if (pos < s.length() && s.charAt(pos) == ']') { pos++; return list; }
                while (pos < s.length()) {
                    list.add(readValue());
                    skipWs();
                    if (pos < s.length() && s.charAt(pos) == ',') { pos++; continue; }
                    if (pos < s.length() && s.charAt(pos) == ']') { pos++; return list; }
                    throw new IllegalArgumentException("Expected ',' or ']' at pos " + pos);
                }
                throw new IllegalArgumentException("Unterminated JSON array");
            } finally {
                depth--;
            }
        }

        private String readString() {
            if (pos >= s.length() || s.charAt(pos) != '"') {
                throw new IllegalArgumentException("Expected '\"' at pos " + pos);
            }
            pos++; // '"'
            StringBuilder sb = new StringBuilder();
            while (pos < s.length()) {
                char c = s.charAt(pos++);
                if (c == '"') return sb.toString();
                if (c == '\\') {
                    if (pos >= s.length()) throw new IllegalArgumentException("Truncated escape sequence");
                    char esc = s.charAt(pos++);
                    switch (esc) {
                        case '"': sb.append('"'); break;
                        case '\\': sb.append('\\'); break;
                        case '/': sb.append('/'); break;
                        case 'b': sb.append('\b'); break;
                        case 'f': sb.append('\f'); break;
                        case 'n': sb.append('\n'); break;
                        case 'r': sb.append('\r'); break;
                        case 't': sb.append('\t'); break;
                        case 'u':
                            if (pos + 4 > s.length()) throw new IllegalArgumentException("Truncated unicode escape");
                            String hex = s.substring(pos, pos + 4);
                            for (int i = 0; i < 4; i++) {
                                if (Character.digit(hex.charAt(i), 16) < 0) {
                                    throw new IllegalArgumentException("Invalid unicode escape: " + hex);
                                }
                            }
                            pos += 4;
                            sb.append((char) Integer.parseInt(hex, 16));
                            break;
                        default: sb.append(esc);
                    }
                } else {
                    sb.append(c);
                }
            }
            throw new IllegalArgumentException("Unterminated string");
        }

        private Number readNumber() {
            int start = pos;
            while (pos < s.length()) {
                char c = s.charAt(pos);
                if ((c >= '0' && c <= '9') || c == '-' || c == '+' || c == '.' || c == 'e' || c == 'E') {
                    pos++;
                } else {
                    break;
                }
            }
            String num = s.substring(start, pos);
            if (num.indexOf('.') >= 0 || num.indexOf('e') >= 0 || num.indexOf('E') >= 0) {
                return new BigDecimal(num);
            }
            long l = Long.parseLong(num);
            if (l >= Integer.MIN_VALUE && l <= Integer.MAX_VALUE) {
                return Integer.valueOf((int) l);
            }
            return Long.valueOf(l);
        }
    }
}
