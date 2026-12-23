package dev.zidane.analyzer;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class AnalyzerTest {
    @Test void comparesExports() throws IOException {
        var diff = Analyzer.compare(Dependency.read(Path.of("samples/before.json")),
                Dependency.read(Path.of("samples/after.json")));
        assertEquals(5, diff.before());
        assertEquals(6, diff.after());
        assertEquals(List.of("junit:junit:jar 4.13.2 (direct)",
                "org.hamcrest:hamcrest-core:jar 1.3 (transitive)"), diff.added());
        assertEquals(List.of("commons-io:commons-io:jar 2.15.1 (direct)"), diff.removed());
        assertEquals(List.of(
                "org.apache.httpcomponents:httpclient:jar 4.5.13 (direct) -> 4.5.14 (direct)",
                "org.apache.httpcomponents:httpcore:jar 4.4.13 (transitive) -> 4.4.16 (transitive)"),
                diff.changed());
    }

    private Dependency node(String name, Dependency... children) {
        return new Dependency("g", name, null, null, "1", List.of(children));
    }

    @Test void directOccurrenceWinsAndCountsOnce() {
        var root = node("app", node("a", node("b")), node("b"));
        var index = Analyzer.index(root);
        assertEquals(2, index.size());
        assertTrue(index.get("g:b:jar").direct());
        assertEquals(List.of("g:app:jar:1", "g:b:jar:1"), Analyzer.path(root, "g:b:jar"));
    }

    @Test void findsShortestTransitiveRoute() {
        var root = node("app", node("a", node("b", node("c"))), node("d", node("c")));
        assertEquals(List.of("g:app:jar:1", "g:d:jar:1", "g:c:jar:1"),
                Analyzer.path(root, "g:c:jar"));
    }

    @Test void separatesTypesAndClassifiers() {
        var root = node("app", node("a"), new Dependency("g","a","jar","tests","1",null),
                new Dependency("g","a","war","","1",null));
        assertEquals(List.of("g:a:jar", "g:a:jar:tests", "g:a:war"),
                List.copyOf(Analyzer.index(root).keySet()));
    }

    @Test void excludesProjectAndHandlesEmptyTrees() {
        assertEquals(new Analyzer.Diff(0, 0, List.of(), List.of(), List.of()),
                Analyzer.compare(node("app"), node("other")));
        assertTrue(Analyzer.path(node("app"), "g:app:jar").isEmpty());
    }

    @Test void comparesVersionAcrossDirectnessChange() {
        var before = node("app", node("a", node("b")));
        var after = node("app", node("a"), new Dependency("g", "b", "jar", "", "2", null));
        assertEquals(List.of("g:b:jar 1 (transitive) -> 2 (direct)"),
                Analyzer.compare(before, after).changed());
        var promoted = node("app", node("a"), node("b"));
        assertEquals(new Analyzer.Diff(2, 2, List.of(), List.of(), List.of()),
                Analyzer.compare(before, promoted));
    }

    @Test void keepsFirstEqualLengthPathAndVisitsRepeatedSubtrees() {
        var root = node("app", node("a", node("c")), node("b", node("c", node("d"))));
        assertEquals(List.of("g:app:jar:1", "g:a:jar:1", "g:c:jar:1"),
                Analyzer.path(root, "g:c:jar"));
        assertEquals(4, Analyzer.index(root).size());
        assertEquals(4, Analyzer.path(root, "g:d:jar").size());
    }

    @Test void classifierChangeIsRemovalAndAddition() {
        var tests = new Dependency("g", "a", "jar", "tests", "1", null);
        var diff = Analyzer.compare(node("app", node("a")), node("app", tests));
        assertEquals(List.of("g:a:jar:tests 1 (direct)"), diff.added());
        assertEquals(List.of("g:a:jar 1 (direct)"), diff.removed());
        assertTrue(diff.changed().isEmpty());
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "null", "[]", "{", "null {}",
            "{\"groupId\":true,\"artifactId\":\"a\",\"version\":\"1\"}",
            "{\"groupId\":\"g\",\"artifactId\":42,\"version\":\"1\"}",
            "{\"groupId\":\"g\",\"artifactId\":\"a\",\"version\":1.2}",
            "{\"groupId\":\"g\",\"artifactId\":\"a\",\"version\":\"1\",\"children\":[null]}",
            "{\"groupId\":\"g\",\"artifactId\":\"a\",\"version\":\"1\",\"version\":\"2\"}",
            "{\"groupId\":\"g:x\",\"artifactId\":\"a\",\"version\":\"1\"}"})
    void rejectsInvalidTrees(String json, @TempDir Path dir) throws IOException {
        var file = Files.writeString(dir.resolve("bad.json"), json);
        var error = assertThrows(IOException.class, () -> Dependency.read(file));
        assertTrue(error.getMessage().contains("bad.json"));
    }
}
