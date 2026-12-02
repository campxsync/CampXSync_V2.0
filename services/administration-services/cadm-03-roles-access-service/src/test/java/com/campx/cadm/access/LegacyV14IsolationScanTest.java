package com.campx.cadm.access;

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
 * CADM-03 must not call IADM-03 legacy V1.4 grant/assign HTTP routes.
 */
public class LegacyV14IsolationScanTest {

    private static final String[] FORBIDDEN = {
            "/grants/assign",
            "/grants/revoke",
            "/grants/appoint-r03",
            "/catalog-changes",
            "grantgovernanceservice",
            "localhost:8101/api/v1/iadm/03/grants",
            "legacyv14routes"
    };

    @Test
    public void mainSourcesDoNotReferenceV14GrantRoutes() throws IOException {
        Path root = Paths.get("src/main/java");
        Assert.assertTrue("expected " + root.toAbsolutePath(), Files.isDirectory(root));
        StringBuilder hits = new StringBuilder();
        try (Stream<Path> walk = Files.walk(root)) {
            walk.filter(p -> p.toString().endsWith(".java")).forEach(p -> {
                try {
                    String src = new String(Files.readAllBytes(p), StandardCharsets.UTF_8);
                    String lower = src.toLowerCase(Locale.ROOT);
                    for (String needle : FORBIDDEN) {
                        if (lower.contains(needle.toLowerCase(Locale.ROOT))) {
                            hits.append(p).append(" -> ").append(needle).append('\n');
                        }
                    }
                } catch (IOException e) {
                    throw new RuntimeException(e);
                }
            });
        }
        Assert.assertEquals("V1.4 grant route references in CADM-03:\n" + hits, 0, hits.length());
    }
}