package dev.zidane.analyzer;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class CliIT {
    private String run(int expectedExit, String... args) throws IOException, InterruptedException {
        String java = ProcessHandle.current().info().command().orElseThrow();
        var command = new ArrayList<>(List.of(java, "-jar", "target/analyzer.jar"));
        command.addAll(List.of(args));
        var process = new ProcessBuilder(command).redirectErrorStream(true).start();
        String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        assertEquals(expectedExit, process.waitFor(), output);
        return output;
    }

    @Test void comparesRuntimeAndFullExports() throws Exception {
        String report = run(0, "compare", "target/runtime.json", "target/full.json");
        assertTrue(report.contains("org.junit.jupiter:junit-jupiter:jar "), report);
        assertTrue(report.contains("org.junit.jupiter:junit-jupiter-api:jar "), report);
        assertTrue(report.contains("Removed (0)"), report);
        assertTrue(report.contains("Version changed (0)"), report);
        assertFalse(report.contains("jackson"), report);
    }

    @Test void tracesJacksonInRuntimeExport() throws Exception {
        var lines = run(0, "path", "target/runtime.json", "com.fasterxml.jackson.core:jackson-core")
                .lines().toList();
        assertEquals(4, lines.size());
        assertEquals("Transitive", lines.getFirst());
        assertTrue(lines.get(1).startsWith("dev.zidane:maven-dependency-analyzer:jar:"));
        assertTrue(lines.get(2).startsWith("  -> com.fasterxml.jackson.core:jackson-databind:jar:"));
        assertTrue(lines.get(3).startsWith("  -> com.fasterxml.jackson.core:jackson-core:jar:"));
    }

    @Test void findsDirectDependencyOnlyInFullExport() throws Exception {
        String junit = "org.junit.jupiter:junit-jupiter:jar";
        assertTrue(run(0, "path", "target/full.json", junit).startsWith("Direct"));
        assertTrue(run(1, "path", "target/runtime.json", junit).contains("Dependency not found"));
    }

    @Test void reportsInvalidArgumentsAndFiles() throws Exception {
        assertTrue(run(2, "compare").contains("Usage"));
        assertTrue(run(2, "path", "target/full.json", "g::jar").contains("Usage"));
        assertTrue(run(2, "compare", "pom.xml", "target/full.json").contains("pom.xml"));
    }
}
