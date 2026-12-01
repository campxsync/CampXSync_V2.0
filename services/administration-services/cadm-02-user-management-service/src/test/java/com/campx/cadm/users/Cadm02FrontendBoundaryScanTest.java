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

/** CADM-02-US-035 — CADM-02 UI/BFF must not import direct DB drivers. */
public class Cadm02FrontendBoundaryScanTest {

    @Test
    public void collegeUsersFrontendHasNoDirectDbAccess() throws IOException {
        Path frontendSrc = resolveFrontendSrc();
        Path usersApp = frontendSrc.resolve("app/(dashboard)/college/users");
        Path usersApi = frontendSrc.resolve("app/api/college/users");
        Assert.assertTrue("missing users app at " + usersApp, Files.isDirectory(usersApp));
        Assert.assertTrue("missing users api at " + usersApi, Files.isDirectory(usersApi));

        StringBuilder hits = new StringBuilder();
        scan(usersApp, hits);
        scan(usersApi, hits);
        Assert.assertEquals("Direct DB imports in CADM-02 UI/BFF:\n" + hits, 0, hits.length());
    }

    private static Path resolveFrontendSrc() {
        Path cwd = Paths.get("").toAbsolutePath();
        Path[] candidates = new Path[] {
                cwd.resolve("../../../frontend/src").normalize(),
                cwd.resolve("../../../../frontend/src").normalize(),
                cwd.resolve("frontend/src").normalize(),
                cwd.getParent() != null && cwd.getParent().getParent() != null
                        ? cwd.getParent().getParent().getParent().resolve("frontend/src").normalize()
                        : cwd.resolve("frontend/src")
        };
        for (Path p : candidates) {
            if (Files.isDirectory(p.resolve("app/api/college/users"))) {
                return p;
            }
        }
        return candidates[0];
    }

    private static void scan(Path dir, StringBuilder hits) throws IOException {
        try (Stream<Path> walk = Files.walk(dir)) {
            walk.filter(p -> {
                String n = p.getFileName().toString();
                return n.endsWith(".ts") || n.endsWith(".tsx");
            }).forEach(p -> {
                try {
                    String src = new String(Files.readAllBytes(p), StandardCharsets.UTF_8).toLowerCase(Locale.ROOT);
                    if (src.contains("@/lib/db")
                            || src.contains("from 'pg'")
                            || src.contains("from \"pg\"")
                            || src.contains("createpool(")) {
                        hits.append(p).append('\n');
                    }
                } catch (IOException e) {
                    throw new RuntimeException(e);
                }
            });
        }
    }
}
