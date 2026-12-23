package dev.zidane.analyzer;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

public final class Main {
    public static void main(String[] args) {
        try {
            if (args.length != 3) throw usage();
            switch (args[0]) {
                case "compare" -> {
                    var diff = Analyzer.compare(Dependency.read(Path.of(args[1])),
                            Dependency.read(Path.of(args[2])));
                    System.out.printf("Unique dependencies: %d -> %d%n", diff.before(), diff.after());
                    section("Added", diff.added());
                    section("Removed", diff.removed());
                    section("Version changed", diff.changed());
                }
                case "path" -> {
                    String key = args[2];
                    if (!key.matches("[^:\\s]+(:[^:\\s]+){1,3}")) throw usage();
                    if (key.indexOf(':') == key.lastIndexOf(':')) key += ":jar";
                    var route = Analyzer.path(Dependency.read(Path.of(args[1])), key);
                    if (route.isEmpty()) {
                        System.err.println("Dependency not found: " + key);
                        System.exit(1);
                    }
                    System.out.println(route.size() == 2 ? "Direct" : "Transitive");
                    System.out.println(String.join(System.lineSeparator() + "  -> ", route));
                }
                default -> throw usage();
            }
        } catch (IOException | IllegalArgumentException e) {
            System.err.println(e.getMessage());
            System.exit(2);
        }
    }

    private static void section(String title, List<String> lines) {
        System.out.printf("%n%s (%d)%n", title, lines.size());
        lines.forEach(line -> System.out.println("  " + line));
    }

    private static IllegalArgumentException usage() {
        return new IllegalArgumentException("""
                Usage:
                  java -jar target/analyzer.jar compare BEFORE.json AFTER.json
                  java -jar target/analyzer.jar path TREE.json groupId:artifactId[:type[:classifier]]""");
    }
}
