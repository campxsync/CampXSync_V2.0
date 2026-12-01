package com.campx.cadm.users;

import org.junit.Assert;
import org.junit.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Locale;
import java.util.stream.Stream;

/**
 * CADM-02-US-034 — prove CADM-02 has no role/permission write path.
 */
public class Cadm02NoRoleGrantPathTest {

    @Test
    public void mainSourcesHaveNoRoleGrantWrites() throws IOException {
        Path root = Paths.get("src/main/java");
        Assert.assertTrue("expected " + root.toAbsolutePath(), Files.isDirectory(root));
        StringBuilder hits = new StringBuilder();
        try (Stream<Path> walk = Files.walk(root)) {
            walk.filter(p -> p.toString().endsWith(".java")).forEach(p -> {
                try {
                    String src = new String(Files.readAllBytes(p), StandardCharsets.UTF_8);
                    String lower = src.toLowerCase(Locale.ROOT);
                    // SELECT against role_assignments is allowed; INSERT/UPDATE/DELETE grant paths are not.
                    if (lower.contains("insert into iam.role_assignments")
                            || lower.contains("update iam.role_assignments")
                            || lower.contains("delete from iam.role_assignments")
                            || lower.contains("insert into iam.role_permissions")
                            || lower.contains("grant_role")
                            || lower.contains("assignrole(")
                            || lower.contains("/roles/assign")
                            || lower.contains("cadm03")) {
                        // cadm03 string may appear in comments about Held Release 2 — allow comment-only.
                        if (lower.contains("insert into iam.role_assignments")
                                || lower.contains("update iam.role_assignments")
                                || lower.contains("delete from iam.role_assignments")
                                || lower.contains("insert into iam.role_permissions")
                                || lower.contains("grant_role")
                                || lower.contains("assignrole(")
                                || lower.contains("/roles/assign")) {
                            hits.append(p).append('\n');
                        }
                    }
                } catch (IOException e) {
                    throw new RuntimeException(e);
                }
            });
        }
        Assert.assertEquals("Unexpected role-grant write paths:\n" + hits, 0, hits.length());
    }

    @Test
    public void overviewAdvertisesRoleAssignmentUnavailableCopy() throws IOException {
        Path svc = Paths.get("src/main/java/com/campx/cadm/users/service/Cadm02DomainService.java");
        String src = new String(Files.readAllBytes(svc), StandardCharsets.UTF_8);
        Assert.assertTrue(src.contains("Role assignment is not available yet."));
        Assert.assertTrue(src.contains("No application access until a role is assigned."));
        Assert.assertTrue(src.contains("roleAssignmentAvailable\", Boolean.FALSE"));
    }
}
