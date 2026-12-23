package dev.zidane.analyzer;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.StreamReadFeature;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.cfg.CoercionAction;
import com.fasterxml.jackson.databind.cfg.CoercionInputShape;
import com.fasterxml.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

@JsonIgnoreProperties(ignoreUnknown = true)
record Dependency(String groupId, String artifactId, String type, String classifier,
                  String version, List<Dependency> children) {
    private static final ObjectMapper JSON = JsonMapper.builder()
            .enable(StreamReadFeature.STRICT_DUPLICATE_DETECTION)
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
            .withCoercionConfig(String.class, config -> config
                    .setCoercion(CoercionInputShape.Boolean, CoercionAction.Fail)
                    .setCoercion(CoercionInputShape.Integer, CoercionAction.Fail)
                    .setCoercion(CoercionInputShape.Float, CoercionAction.Fail))
            .build();

    Dependency {
        if (blank(groupId) || blank(artifactId) || blank(version)) {
            throw new IllegalArgumentException("Every node needs groupId, artifactId and version");
        }
        type = blank(type) ? "jar" : type;
        classifier = blank(classifier) ? "" : classifier;
        for (String part : List.of(groupId, artifactId, type, classifier, version)) {
            if (part.contains(":") || part.chars().anyMatch(Character::isWhitespace)) {
                throw new IllegalArgumentException("Invalid coordinate component: " + part);
            }
        }
        if (children != null && children.stream().anyMatch(java.util.Objects::isNull)) {
            throw new IllegalArgumentException("Null dependency in children");
        }
        children = children == null ? List.of() : List.copyOf(children);
    }

    private static boolean blank(String value) {
        return value == null || value.isBlank();
    }

    static Dependency read(Path file) throws IOException {
        try {
            var root = JSON.readValue(file.toFile(), Dependency.class);
            if (root == null) throw new IOException("Missing project in " + file);
            return root;
        } catch (JsonProcessingException e) {
            throw new IOException(file + ": " + e.getOriginalMessage(), e);
        }
    }

    String key() {
        return groupId + ":" + artifactId + ":" + type
                + (classifier.isEmpty() ? "" : ":" + classifier);
    }
}
