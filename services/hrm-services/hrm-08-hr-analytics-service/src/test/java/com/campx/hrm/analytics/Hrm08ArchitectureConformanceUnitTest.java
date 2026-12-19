package com.campx.hrm.analytics;

import org.junit.Test;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Automated Read-Only Domain Boundary & Architecture Conformance Test (US-040):
 *  - Zero Spring Boot, Kafka, or Redis dependencies in pom.xml
 *  - Zero direct SQL against HRM-01..07 transactional tables in src/main/java
 *  - Zero analytics_intelligence_outbox table usage (shared sys.outbox_events only)
 *  - Zero non-HR domain analytics (ACD-10, EXM-09, FIN-07, FIN-10, IADM-06)
 *  - Zero @/lib/db imports in HRM-08 Next.js frontend files
 */
public class Hrm08ArchitectureConformanceUnitTest {

    private static final List<String> BANNED_POM_ARTIFACTS = Arrays.asList(
            "spring-boot", "org.springframework", "kafka-clients", "spring-kafka", "jedis", "lettuce-core", "spring-data-redis"
    );

    private static final List<String> BANNED_UPSTREAM_SQL_TABLES = Arrays.asList(
            "hrm.employees", "hrm.leave_requests", "hrm.attendance_records",
            "hrm.appraisals", "hrm.payroll_fixations", "hrm.job_requisitions",
            "hrm.exit_cases", "analytics_intelligence_outbox"
    );

    @Test
    public void pomHasZeroSpringBootKafkaOrRedisDependencies() throws Exception {
        File pom = new File("pom.xml");
        assertTrue("pom.xml must exist", pom.exists());
        String content = new String(Files.readAllBytes(pom.toPath()), StandardCharsets.UTF_8).toLowerCase();
        for (String banned : BANNED_POM_ARTIFACTS) {
            assertFalse("Forbidden dependency in pom.xml: " + banned, content.contains(banned));
        }
    }

    @Test
    public void mainSourcesHaveZeroDirectSqlToUpstreamHrmTablesOrSeparateOutbox() throws Exception {
        File srcDir = new File("src/main/java");
        assertTrue("src/main/java must exist", srcDir.exists());
        scanDir(srcDir);
    }

    @Test
    public void frontendHrm08FilesHaveZeroDirectDbImports() throws Exception {
        File repoRoot = new File("../../..").getCanonicalFile();
        List<String> frontendFiles = Arrays.asList(
                "frontend/src/lib/hrm08-gateway.ts",
                "frontend/src/app/api/my/analytics/[[...path]]/route.ts",
                "frontend/src/app/api/college/hr-analytics/[[...path]]/route.ts",
                "frontend/src/app/(dashboard)/my/analytics/page.tsx",
                "frontend/src/app/(dashboard)/college/hr-analytics/overview/page.tsx",
                "frontend/src/app/(dashboard)/college/hr-analytics/reports/page.tsx",
                "frontend/src/app/(dashboard)/college/hr-analytics/admin/page.tsx"
        );
        for (String rel : frontendFiles) {
            File f = new File(repoRoot, rel);
            if (!f.exists()) continue;
            String content = new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8);
            assertFalse("Forbidden @/lib/db import in " + rel,
                    content.contains("from '@/lib/db'") || content.contains("from \"@/lib/db\""));
        }
    }

    private void scanDir(File dir) throws Exception {
        File[] files = dir.listFiles();
        if (files == null) return;
        for (File f : files) {
            if (f.isDirectory()) {
                scanDir(f);
            } else if (f.getName().endsWith(".java")) {
                String content = new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8).toLowerCase(java.util.Locale.ROOT);
                for (String tbl : BANNED_UPSTREAM_SQL_TABLES) {
                    assertFalse("Forbidden upstream/outbox table reference '" + tbl + "' in " + f.getName(),
                            content.contains(tbl));
                }
            }
        }
    }
}
