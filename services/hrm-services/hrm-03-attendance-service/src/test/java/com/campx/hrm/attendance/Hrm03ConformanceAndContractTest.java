package com.campx.hrm.attendance;

import org.junit.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

import static org.junit.Assert.*;

/**
 * Conformance & contract scan for HRM-03 (US-005, US-008, US-046, US-058, US-059, US-068).
 */
public class Hrm03ConformanceAndContractTest {

    @Test
    public void testPomHasNoKafkaOrRedisAndNoProdRefs() throws Exception {
        String pom = new String(Files.readAllBytes(Paths.get("pom.xml")), StandardCharsets.UTF_8);
        assertFalse("Kafka must remain deferred (US-058)", pom.toLowerCase().contains("kafka"));
        assertFalse("Redis must remain deferred (US-059)", pom.toLowerCase().contains("redis"));
        assertFalse("Spring Boot must not be used", pom.toLowerCase().contains("spring-boot"));
        assertFalse("Forbidden prod ref must never appear", pom.contains("ekspahbsbwdpraaqfqui"));
        assertFalse("Banned legacy ref must never appear", pom.contains("kpwdvvcschankgggitnj"));
    }

    @Test
    public void testOpenApiCoversCoreRoutesAndExcludesStudentAttendance() throws Exception {
        Path openApiPath = Paths.get("openapi.yaml");
        assertTrue("openapi.yaml must exist", Files.exists(openApiPath));
        String yaml = new String(Files.readAllBytes(openApiPath), StandardCharsets.UTF_8);
        assertTrue(yaml.contains("/punches/check-in:"));
        assertTrue(yaml.contains("/punches/check-out:"));
        assertTrue(yaml.contains("/regularizations/{id}/approve:"));
        assertTrue(yaml.contains("/integrations/leave/presence:"));
        assertTrue(yaml.contains("/integrations/payroll/facts:"));
        assertTrue(yaml.contains("/integrations/payroll/acknowledge:"));
        assertTrue(yaml.contains("/integrations/analytics/projections:"));
        assertFalse("Student class attendance (ACD-06) must be excluded (US-046)", yaml.contains("student_id"));
    }
}
