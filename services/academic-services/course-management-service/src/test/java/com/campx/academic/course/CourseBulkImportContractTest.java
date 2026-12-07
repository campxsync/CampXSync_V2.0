package com.campx.academic.course;

import com.campx.academic.course.exception.CourseException;
import com.campx.academic.course.model.CourseModels.Course;
import com.campx.academic.course.model.CourseModels.IdempotencyRecord;
import com.campx.academic.course.service.CourseDomainService;
import org.junit.Before;
import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.Assert.*;

/**
 * ACD-01 bulk validate/commit contract unit tests (in-memory path).
 * Live PostgreSQL proofs are recorded separately under docs/reports evidence.
 */
public class CourseBulkImportContractTest {

    private CourseDomainService domainService;

    @Before
    public void setUp() {
        System.clearProperty("campx.persistence.mode");
        domainService = new CourseDomainService();
    }

    private Course row(String code, String name, String dept, double credits) {
        Course c = new Course();
        c.setCourseCode(code);
        c.setCourseName(name);
        c.setDepartmentId(dept);
        c.setTotalCredits(credits);
        return c;
    }

    @Test
    public void validateDoesNotPersistRows() {
        long before = domainService.countCoursesForTenant(null);
        Map<String, Object> result = domainService.bulkValidateCourses(null, Arrays.asList(
                row("VAL001", "Validate Only", "DEP_CS", 3.0),
                row(null, "Missing Code", "DEP_CS", 3.0)
        ));
        assertEquals(2, result.get("totalSubmitted"));
        assertEquals(1, result.get("successCount"));
        assertEquals(1, result.get("failedCount"));
        List<?> rows = (List<?>) result.get("rows");
        assertEquals("VALID", ((Map<?, ?>) rows.get(0)).get("status"));
        assertEquals("INVALID", ((Map<?, ?>) rows.get(1)).get("status"));
        assertEquals(before, domainService.countCoursesForTenant(null));
    }

    @Test
    public void commitCreatesDraftAndRejectsDuplicates() {
        Course first = row("DUP100", "First", "DEP_CS", 4.0);
        Map<String, Object> firstImport = domainService.bulkImportCourses(Arrays.asList(first));
        assertEquals(1, firstImport.get("successCount"));
        List<?> createdRows = (List<?>) firstImport.get("rows");
        String courseId = String.valueOf(((Map<?, ?>) createdRows.get(0)).get("courseId"));
        assertEquals("DRAFT", domainService.getCourse(courseId).getStatus());

        Map<String, Object> second = domainService.bulkImportCourses(Arrays.asList(
                row("DUP100", "Again", "DEP_CS", 4.0),
                row("DUP101", "New", "DEP_CS", 3.0)
        ));
        assertEquals(1, second.get("successCount"));
        assertEquals(1, second.get("failedCount"));
        List<?> rows = (List<?>) second.get("rows");
        assertEquals("DUPLICATE", ((Map<?, ?>) rows.get(0)).get("status"));
        assertEquals("COURSE_CODE_CONFLICT", ((Map<?, ?>) rows.get(0)).get("errorCode"));
        assertEquals("CREATED", ((Map<?, ?>) rows.get(1)).get("status"));
    }

    @Test
    public void idempotencyReplayAndConflict() {
        String tenant = UUID.randomUUID().toString();
        String key = "bulk-key-1";
        String bodyA = "[{\"courseCode\":\"IDM1\"}]";
        String bodyB = "[{\"courseCode\":\"IDM2\"}]";
        String hashA = CourseDomainService.computeBodyHash(bodyA);
        String hashB = CourseDomainService.computeBodyHash(bodyB);

        domainService.recordBulkIdempotency(tenant, CourseDomainService.OP_IMPORT_COURSES, key, hashA, 200,
                "{\"totalSubmitted\":1,\"successCount\":1,\"failedCount\":0,\"idempotencyReplayed\":false,\"rows\":[]}");

        IdempotencyRecord replay = domainService.checkBulkIdempotency(
                tenant, CourseDomainService.OP_IMPORT_COURSES, key, hashA);
        assertNotNull(replay);
        assertEquals(200, replay.getStatusCode());

        try {
            domainService.checkBulkIdempotency(tenant, CourseDomainService.OP_IMPORT_COURSES, key, hashB);
            fail("Expected IDEMPOTENCY_KEY_CONFLICT");
        } catch (CourseException e) {
            assertEquals(409, e.getStatus());
            assertEquals("IDEMPOTENCY_KEY_CONFLICT", e.getErrorCode());
        }
    }

    @Test
    public void overLimitDefaultsArePositiveAgentDefaults() {
        assertTrue(CourseDomainService.getBulkMaxRows() > 0);
        assertTrue(CourseDomainService.getBulkMaxBodyBytes() > 0);
    }

    @Test
    public void zeroBasedRowIndexOnMixedBatch() {
        List<Course> batch = new ArrayList<Course>();
        batch.add(row("IDX0", "Zero", "DEP_CS", 2.0));
        batch.add(row(null, "Bad", "DEP_CS", 2.0));
        batch.add(row("IDX2", "Two", "DEP_CS", 2.0));
        Map<String, Object> result = domainService.bulkValidateCourses(null, batch);
        List<?> rows = (List<?>) result.get("rows");
        assertEquals(0, ((Map<?, ?>) rows.get(0)).get("rowIndex"));
        assertEquals(1, ((Map<?, ?>) rows.get(1)).get("rowIndex"));
        assertEquals(2, ((Map<?, ?>) rows.get(2)).get("rowIndex"));
    }
}
