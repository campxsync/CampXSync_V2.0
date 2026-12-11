package com.campx.hrm.payroll;

import com.campx.hrm.payroll.engine.PayCalculationEngine;
import com.campx.hrm.payroll.security.Hrm05SecurityContext;
import com.campx.hrm.payroll.security.SecurityMasker;
import com.campx.hrm.payroll.util.ProblemJson;
import org.junit.Assert;
import org.junit.Test;

import java.io.File;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class Hrm05UnitAndSecurityTest {

    @Test
    public void testBigDecimalRoundingAndCtcCalculation() {
        List<PayCalculationEngine.ComponentInput> inputs = Arrays.asList(
                new PayCalculationEngine.ComponentInput("BASIC", "Basic Pay", "EARNING", "FIXED", null, new BigDecimal("50000.335"), "HALF_UP", 2, 1),
                new PayCalculationEngine.ComponentInput("HRA", "House Rent Allowance", "ALLOWANCE", "PCT_OF_BASIC", "BASIC", new BigDecimal("40"), "CEILING", 0, 2),
                new PayCalculationEngine.ComponentInput("SPECIAL", "Special Allowance", "ALLOWANCE", "PCT_OF_GROSS", "GROSS", new BigDecimal("10"), "FLOOR", 0, 3),
                new PayCalculationEngine.ComponentInput("EPF_ER", "Employer PF", "EMPLOYER_CONTRIBUTION", "PCT_OF_BASIC", "BASIC", new BigDecimal("12"), "HALF_EVEN", 2, 4)
        );
        PayCalculationEngine.CalculationResult res = PayCalculationEngine.calculate(inputs);
        Assert.assertEquals(new BigDecimal("50000.34"), res.lines.get(0).monthlyAmount);
        Assert.assertEquals(new BigDecimal("20001.00"), res.lines.get(1).monthlyAmount); // CEILING scale 0
        Assert.assertEquals(new BigDecimal("7000.00"), res.lines.get(2).monthlyAmount);  // FLOOR scale 0 of 70001.34 * 10%
        Assert.assertEquals(new BigDecimal("6000.04"), res.lines.get(3).monthlyAmount);  // HALF_EVEN
        Assert.assertEquals(new BigDecimal("77001.34"), res.grossMonthly);
        Assert.assertEquals(new BigDecimal("83001.38"), res.totalCtcMonthly);
        Assert.assertEquals(new BigDecimal("996016.56"), res.totalCtcAnnual);
    }

    @Test
    public void testFormulaCycleDetectionRejectsCircularDependencies() {
        List<PayCalculationEngine.ComponentInput> cyclic = Arrays.asList(
                new PayCalculationEngine.ComponentInput("BASIC", "Basic", "EARNING", "PCT_OF_GROSS", "GROSS", new BigDecimal("50"), "HALF_UP", 2, 1),
                new PayCalculationEngine.ComponentInput("HRA", "HRA", "ALLOWANCE", "PCT_OF_BASIC", "BASIC", new BigDecimal("40"), "HALF_UP", 2, 2)
        );
        try {
            PayCalculationEngine.validateNoCycles(cyclic);
            Assert.fail("Expected 422 FORMULA_CYCLE_DETECTED");
        } catch (ProblemJson.ApiException ex) {
            Assert.assertEquals(422, ex.getStatus());
            Assert.assertEquals("FORMULA_CYCLE_DETECTED", ex.getCode());
        }
    }

    @Test
    public void testCanonicalSha256DeterministicRegardlessOfKeyOrder() {
        Map<String, Object> m1 = new LinkedHashMap<String, Object>();
        m1.put("employeeId", "emp-1");
        m1.put("grossMonthly", new BigDecimal("75000.00"));
        m1.put("payPeriod", "2026-12");

        Map<String, Object> m2 = new LinkedHashMap<String, Object>();
        m2.put("payPeriod", "2026-12");
        m2.put("employeeId", "emp-1");
        m2.put("grossMonthly", new BigDecimal("75000.00"));

        Assert.assertEquals(PayCalculationEngine.canonicalSha256(m1), PayCalculationEngine.canonicalSha256(m2));
    }

    @Test
    public void testSecurityMaskerZeroLeakAndF4EncryptionRoundTrip() {
        String raw = "Authorization: Bearer eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiIxIn0.abc123 PAN ABCDE1234F UAN 100987654321 grossMonthly=85000.00";
        String masked = SecurityMasker.mask(raw);
        Assert.assertFalse(masked.contains("eyJhbGci"));
        Assert.assertFalse(masked.contains("ABCDE1234F"));
        Assert.assertFalse(masked.contains("100987654321"));
        Assert.assertFalse(masked.contains("85000.00"));

        String enc = SecurityMasker.encryptF4("100987654321");
        Assert.assertTrue(enc.startsWith("kv1:v1:"));
        Assert.assertFalse(enc.contains("100987654321"));
        Assert.assertEquals("100987654321", SecurityMasker.decryptF4(enc));
        Assert.assertEquals("********4321", SecurityMasker.maskIdentifier("100987654321"));
    }

    @Test
    public void testRoleNormalizationAndR04R08Posture() {
        Assert.assertEquals("HR_MANAGER", Hrm05SecurityContext.normalizeRole("R17"));
        Assert.assertEquals("HR_OFFICER", Hrm05SecurityContext.normalizeRole("R18"));
        Assert.assertEquals("PRINCIPAL", Hrm05SecurityContext.normalizeRole("R05"));
        Assert.assertEquals("COLLEGE_ADMIN", Hrm05SecurityContext.normalizeRole("R04"));
        Assert.assertEquals("HOD", Hrm05SecurityContext.normalizeRole("R08"));
        Assert.assertEquals("SERVICE_CLIENT", Hrm05SecurityContext.normalizeRole("R27"));
        Assert.assertEquals("AUDITOR", Hrm05SecurityContext.normalizeRole("R28"));

        Hrm05SecurityContext r04 = new Hrm05SecurityContext(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), null, "COLLEGE_ADMIN", "c1");
        Hrm05SecurityContext r08 = new Hrm05SecurityContext(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), null, "HOD", "c2");
        Assert.assertTrue(r04.isCollegeAdminOrHod());
        Assert.assertTrue(r08.isCollegeAdminOrHod());
    }

    @Test
    public void testUs060ArchitectureConstraintZeroFin06OrForbiddenStack() throws Exception {
        File srcRoot = new File("src/main/java");
        Assert.assertTrue(srcRoot.exists());
        List<File> javaFiles = new ArrayList<File>();
        collectJavaFiles(srcRoot, javaFiles);
        Assert.assertFalse(javaFiles.isEmpty());
        for (File f : javaFiles) {
            String text = new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8);
            Assert.assertFalse("Spring Boot forbidden in " + f.getName(), text.contains("org.springframework"));
            Assert.assertFalse("Kafka forbidden in " + f.getName(), text.contains("org.apache.kafka"));
            Assert.assertFalse("Redis forbidden in " + f.getName(), text.contains("redis.clients") || text.contains("io.lettuce"));
            Assert.assertFalse("FIN-06 payslip PDF forbidden in " + f.getName(), text.contains("generatePayslipPdf"));
            Assert.assertFalse("FIN-06 bank disbursement forbidden in " + f.getName(), text.contains("generateBankDisbursementFile"));
            Assert.assertFalse("FIN-06 GL journal posting forbidden in " + f.getName(), text.contains("postGlJournalEntry"));
        }
    }

    @Test
    public void testNfr500EmployeeBatchCalculationAndCanonicalHashUnder10Seconds() {
        long startMs = System.currentTimeMillis();
        List<Map<String, Object>> lines = new ArrayList<Map<String, Object>>(500);
        for (int i = 0; i < 500; i++) {
            List<PayCalculationEngine.ComponentInput> inputs = Arrays.asList(
                    new PayCalculationEngine.ComponentInput("BASIC", "Basic", "EARNING", "FIXED", null, new BigDecimal("45000.00").add(new BigDecimal(i * 10)), "HALF_UP", 2, 1),
                    new PayCalculationEngine.ComponentInput("HRA", "HRA", "ALLOWANCE", "PCT_OF_BASIC", "BASIC", new BigDecimal("40"), "HALF_UP", 2, 2),
                    new PayCalculationEngine.ComponentInput("EPF_ER", "Employer PF", "EMPLOYER_CONTRIBUTION", "PCT_OF_BASIC", "BASIC", new BigDecimal("12"), "HALF_UP", 2, 3)
            );
            PayCalculationEngine.CalculationResult r = PayCalculationEngine.calculate(inputs);
            Map<String, Object> line = new LinkedHashMap<String, Object>();
            line.put("employeeId", "emp-" + i);
            line.put("grossMonthly", r.grossMonthly);
            line.put("totalCtcAnnual", r.totalCtcAnnual);
            line.put("lineSha256", PayCalculationEngine.canonicalSha256(line));
            lines.add(line);
        }
        String batchSha = PayCalculationEngine.canonicalSha256(lines);
        long elapsedMs = System.currentTimeMillis() - startMs;
        Assert.assertEquals(64, batchSha.length());
        Assert.assertTrue("500-employee batch digest took " + elapsedMs + "ms (target <= 10000ms)", elapsedMs <= 10000L);
    }

    private static void collectJavaFiles(File dir, List<File> out) {
        File[] files = dir.listFiles();
        if (files == null) return;
        for (File f : files) {
            if (f.isDirectory()) collectJavaFiles(f, out);
            else if (f.getName().endsWith(".java")) out.add(f);
        }
    }
}
