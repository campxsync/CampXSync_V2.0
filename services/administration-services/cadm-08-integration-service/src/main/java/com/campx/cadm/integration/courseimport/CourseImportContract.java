package com.campx.cadm.integration.courseimport;

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * ACD-01 Course Management bulk-import contract constants for CADM-08 first destination.
 * Limits are read from the same configuration keys ACD-01 publishes (not hard-coded forever).
 */
public final class CourseImportContract {

    public static final String INTEGRATION_CODE = "ACD01_COURSE_CATALOGUE_IMPORT";
    public static final String INTEGRATION_TITLE = "College course catalogue import (Course Management)";
    public static final String DESTINATION = "ACD-01";
    public static final String VALIDATE_PATH = "/api/v1/courses/bulk/validate";
    public static final String COMMIT_PATH = "/api/v1/courses/bulk/import";
    public static final String OPENAPI_REF =
            "services/academic-services/course-management-service/openapi.yaml";

    /** Contract CSV / JSON field names (OpenAPI BulkCourseRow). */
    public static final List<String> REQUIRED_COLUMNS = Collections.unmodifiableList(Arrays.asList(
            "courseCode", "courseName", "departmentId", "totalCredits"));
    public static final List<String> OPTIONAL_COLUMNS = Collections.unmodifiableList(Arrays.asList(
            "description", "courseType", "courseCategory", "durationYears"));

    public static final String MSG_BINARY_DISABLED =
            "Binary files, spreadsheets and archives stay disabled while no approved malware scanner exists. "
                    + "Paste or choose CSV text only.";

    private CourseImportContract() {
    }

    public static int maxRows() {
        return parseInt(firstNonBlank(
                System.getProperty("campx.acd01.bulk.maxRows"),
                System.getenv("CAMPX_ACD01_BULK_MAX_ROWS")), 25);
    }

    public static int maxBodyBytes() {
        return parseInt(firstNonBlank(
                System.getProperty("campx.acd01.bulk.maxBodyBytes"),
                System.getenv("CAMPX_ACD01_BULK_MAX_BODY_BYTES")), 65536);
    }

    public static Map<String, Object> catalogueEntry(boolean canStart, String denialReason) {
        Map<String, Object> item = new LinkedHashMap<String, Object>();
        item.put("code", INTEGRATION_CODE);
        item.put("title", INTEGRATION_TITLE);
        item.put("destination", DESTINATION);
        item.put("destinationPlainName", "Course Management (ACD-01)");
        item.put("validatePath", VALIDATE_PATH);
        item.put("commitPath", COMMIT_PATH);
        item.put("maxRows", Integer.valueOf(maxRows()));
        item.put("maxBodyBytes", Integer.valueOf(maxBodyBytes()));
        item.put("requiredColumns", REQUIRED_COLUMNS);
        item.put("optionalColumns", OPTIONAL_COLUMNS);
        item.put("initialState", "DRAFT");
        item.put("partialSuccess", Boolean.TRUE);
        item.put("openapi", OPENAPI_REF);
        item.put("intakeMode", "CSV_TEXT");
        item.put("binaryUploadsEnabled", Boolean.FALSE);
        item.put("binaryDisabledReason", MSG_BINARY_DISABLED);
        item.put("canStart", Boolean.valueOf(canStart));
        if (!canStart && denialReason != null) {
            item.put("startDeniedReason", denialReason);
        }
        return item;
    }

    private static String firstNonBlank(String a, String b) {
        if (a != null && !a.trim().isEmpty()) return a.trim();
        if (b != null && !b.trim().isEmpty()) return b.trim();
        return null;
    }

    private static int parseInt(String raw, int fallback) {
        if (raw == null) return fallback;
        try {
            return Integer.parseInt(raw.trim());
        } catch (NumberFormatException e) {
            return fallback;
        }
    }
}
