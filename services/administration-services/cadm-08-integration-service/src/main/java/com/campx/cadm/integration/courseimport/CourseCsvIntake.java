package com.campx.cadm.integration.courseimport;

import com.campx.cadm.integration.security.CsvFormulaSafeHelper;

import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Strict CSV-text intake for ACD-01 course catalogue import (US-056).
 * Does not persist content. Rejects formula-looking values (does not silently rewrite business data).
 */
public final class CourseCsvIntake {

    public static final class IntakeException extends IllegalArgumentException {
        private final String errorCode;

        public IntakeException(String errorCode, String message) {
            super(message);
            this.errorCode = errorCode;
        }

        public String getErrorCode() {
            return errorCode;
        }
    }

    public static final class Result {
        public final List<Map<String, Object>> rows;
        public final int byteLength;
        public final List<String> headers;

        public Result(List<Map<String, Object>> rows, int byteLength, List<String> headers) {
            this.rows = rows;
            this.byteLength = byteLength;
            this.headers = headers;
        }
    }

    private CourseCsvIntake() {
    }

    public static Result parse(String csvText) {
        if (csvText == null || csvText.trim().isEmpty()) {
            throw new IntakeException("CADM08_CSV_EMPTY", "CSV text is required.");
        }
        // Reject UTF-16 / obvious binary
        if (csvText.indexOf('\u0000') >= 0) {
            throw new IntakeException("CADM08_CSV_ENCODING",
                    "CSV encoding is not accepted. Use UTF-8 text only. " + CourseImportContract.MSG_BINARY_DISABLED);
        }
        byte[] utf8 = csvText.getBytes(StandardCharsets.UTF_8);
        if (utf8.length > CourseImportContract.maxBodyBytes()) {
            throw new IntakeException("CADM08_CSV_TOO_LARGE",
                    "CSV exceeds the Course Management contract body limit of "
                            + CourseImportContract.maxBodyBytes() + " bytes.");
        }
        // Round-trip UTF-8 check
        String roundTrip = new String(utf8, StandardCharsets.UTF_8);
        if (!roundTrip.equals(csvText)) {
            throw new IntakeException("CADM08_CSV_ENCODING",
                    "CSV must be valid UTF-8 text. " + CourseImportContract.MSG_BINARY_DISABLED);
        }

        String normalized = csvText.replace("\r\n", "\n").replace('\r', '\n');
        List<String> lines = splitLines(normalized);
        if (lines.isEmpty()) {
            throw new IntakeException("CADM08_CSV_EMPTY", "CSV text is required.");
        }
        List<String> headers = parseLine(lines.get(0));
        if (headers.isEmpty()) {
            throw new IntakeException("CADM08_CSV_HEADER", "CSV header row is missing.");
        }
        Set<String> headerSet = new LinkedHashSet<String>();
        for (String h : headers) {
            String key = h.trim();
            if (key.isEmpty()) {
                throw new IntakeException("CADM08_CSV_HEADER", "CSV header contains an empty column name.");
            }
            if (!headerSet.add(key)) {
                throw new IntakeException("CADM08_CSV_HEADER", "Duplicate CSV column: " + key);
            }
        }
        Set<String> allowed = new LinkedHashSet<String>();
        allowed.addAll(CourseImportContract.REQUIRED_COLUMNS);
        allowed.addAll(CourseImportContract.OPTIONAL_COLUMNS);
        for (String h : headerSet) {
            if (!allowed.contains(h)) {
                throw new IntakeException("CADM08_CSV_UNKNOWN_COLUMN",
                        "Unknown CSV column '" + h + "'. Allowed: " + allowed);
            }
        }
        for (String req : CourseImportContract.REQUIRED_COLUMNS) {
            if (!headerSet.contains(req)) {
                throw new IntakeException("CADM08_CSV_MISSING_COLUMN",
                        "Required CSV column missing: " + req);
            }
        }

        List<Map<String, Object>> rows = new ArrayList<Map<String, Object>>();
        for (int i = 1; i < lines.size(); i++) {
            String line = lines.get(i);
            if (line.trim().isEmpty()) {
                continue;
            }
            List<String> cells = parseLine(line);
            if (cells.size() != headers.size()) {
                throw new IntakeException("CADM08_CSV_MALFORMED",
                        "Row " + i + " has " + cells.size() + " columns; header has " + headers.size() + ".");
            }
            Map<String, Object> row = new LinkedHashMap<String, Object>();
            for (int c = 0; c < headers.size(); c++) {
                String col = headers.get(c).trim();
                String raw = cells.get(c) == null ? "" : cells.get(c).trim();
                if (isTextColumn(col) && looksLikeFormula(raw)) {
                    throw new IntakeException("CADM08_CSV_FORMULA",
                            "Row " + i + " column " + col
                                    + " looks like a spreadsheet formula. Neutralise or remove it before import.");
                }
                if ("totalCredits".equals(col) || "durationYears".equals(col)) {
                    if (raw.isEmpty()) {
                        row.put(col, null);
                    } else {
                        try {
                            if ("durationYears".equals(col)) {
                                row.put(col, Integer.valueOf(Integer.parseInt(raw)));
                            } else {
                                row.put(col, Double.valueOf(Double.parseDouble(raw)));
                            }
                        } catch (NumberFormatException ex) {
                            throw new IntakeException("CADM08_CSV_MALFORMED",
                                    "Row " + i + " column " + col + " is not a number.");
                        }
                    }
                } else {
                    row.put(col, raw);
                }
            }
            rows.add(row);
        }
        if (rows.size() > CourseImportContract.maxRows()) {
            throw new IntakeException("CADM08_CSV_TOO_MANY_ROWS",
                    "CSV has " + rows.size() + " data rows; Course Management contract max is "
                            + CourseImportContract.maxRows() + ".");
        }
        if (rows.isEmpty()) {
            throw new IntakeException("CADM08_CSV_EMPTY", "CSV has a header but no data rows.");
        }
        return new Result(rows, utf8.length, new ArrayList<String>(headerSet));
    }

    private static boolean isTextColumn(String col) {
        return !"totalCredits".equals(col) && !"durationYears".equals(col);
    }

    private static boolean looksLikeFormula(String raw) {
        if (raw == null || raw.isEmpty()) return false;
        char c = raw.charAt(0);
        if (c == '=' || c == '+' || c == '@') {
            return true;
        }
        // Leading '-' is formula-like unless it starts a number (e.g. credits already numeric-parsed).
        if (c == '-' && raw.length() > 1 && !Character.isDigit(raw.charAt(1))) {
            return true;
        }
        // Keep helper referenced so export/import stay aligned.
        return !CsvFormulaSafeHelper.neutralize(raw).equals(raw) && (c == '=' || c == '+' || c == '@');
    }

    private static List<String> splitLines(String text) {
        List<String> out = new ArrayList<String>();
        StringBuilder cur = new StringBuilder();
        boolean inQuotes = false;
        for (int i = 0; i < text.length(); i++) {
            char ch = text.charAt(i);
            if (ch == '"') {
                inQuotes = !inQuotes;
                cur.append(ch);
            } else if (ch == '\n' && !inQuotes) {
                out.add(cur.toString());
                cur.setLength(0);
            } else {
                cur.append(ch);
            }
        }
        if (cur.length() > 0 || text.endsWith("\n")) {
            out.add(cur.toString());
        }
        // Drop trailing empty from final newline
        while (!out.isEmpty() && out.get(out.size() - 1).isEmpty()) {
            out.remove(out.size() - 1);
        }
        return out;
    }

    private static List<String> parseLine(String line) {
        List<String> cells = new ArrayList<String>();
        StringBuilder cur = new StringBuilder();
        boolean inQuotes = false;
        for (int i = 0; i < line.length(); i++) {
            char ch = line.charAt(i);
            if (ch == '"') {
                if (inQuotes && i + 1 < line.length() && line.charAt(i + 1) == '"') {
                    cur.append('"');
                    i++;
                } else {
                    inQuotes = !inQuotes;
                }
            } else if (ch == ',' && !inQuotes) {
                cells.add(cur.toString());
                cur.setLength(0);
            } else {
                cur.append(ch);
            }
        }
        cells.add(cur.toString());
        return cells;
    }
}
