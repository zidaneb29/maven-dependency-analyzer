package dev.zidane.analyzer;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

final class Analyzer {
    record Entry(String version, boolean direct) {
        @Override public String toString() {
            return version + (direct ? " (direct)" : " (transitive)");
        }
    }

    record Diff(int before, int after, List<String> added, List<String> removed,
                List<String> changed) {}

    static Diff compare(Dependency before, Dependency after) {
        var oldIndex = index(before);
        var newIndex = index(after);
        var added = new ArrayList<String>();
        var removed = new ArrayList<String>();
        var changed = new ArrayList<String>();

        newIndex.forEach((key, current) -> {
            var previous = oldIndex.get(key);
            if (previous == null) {
                added.add(key + " " + current);
            } else if (!previous.version().equals(current.version())) {
                changed.add(key + " " + previous + " -> " + current);
            }
        });
        oldIndex.forEach((key, previous) -> {
            if (!newIndex.containsKey(key)) removed.add(key + " " + previous);
        });
        return new Diff(oldIndex.size(), newIndex.size(), added, removed, changed);
    }

    static Map<String, Entry> index(Dependency root) {
        var result = new LinkedHashMap<String, Entry>();
        var queue = new ArrayDeque<>(root.children());
        boolean direct = true;
        while (!queue.isEmpty()) {
            // Process one level at a time so the nearest occurrence wins.
            for (int remaining = queue.size(); remaining > 0; remaining--) {
                var node = queue.remove();
                result.putIfAbsent(node.key(), new Entry(node.version(), direct));
                queue.addAll(node.children());
            }
            direct = false;
        }
        return result;
    }

    private record Step(Dependency node, Step parent) {}

    static List<String> path(Dependency root, String key) {
        var queue = new ArrayDeque<Step>();
        queue.add(new Step(root, null));
        while (!queue.isEmpty()) {
            var step = queue.remove();
            if (step.parent() != null && step.node().key().equals(key)) {
                var route = new ArrayDeque<String>();
                for (var cursor = step; cursor != null; cursor = cursor.parent()) {
                    var node = cursor.node();
                    route.addFirst(node.key() + ":" + node.version());
                }
                return List.copyOf(route);
            }
            for (var child : step.node().children()) queue.add(new Step(child, step));
        }
        return List.of();
    }
}
