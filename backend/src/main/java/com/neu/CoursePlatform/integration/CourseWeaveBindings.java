package com.neu.CoursePlatform.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Loads the local CourseWeave-to-camp binding file once at startup.
 * Missing, malformed or conflicting configuration only disables the integration.
 */
@Component
public class CourseWeaveBindings {
    private static final Logger log = LoggerFactory.getLogger(CourseWeaveBindings.class);
    private static final long MAX_FILE_BYTES = 2L * 1024 * 1024;

    public record Key(long userId, long classId, long courseId) {}

    public record Binding(long userId, long classId, long courseId, String studentNo, String courseCode) {}

    private final Map<Key, Binding> bindings;
    private final boolean available;
    private final String unavailableReason;

    public CourseWeaveBindings(CourseWeaveIntegrationProperties properties, ObjectMapper objectMapper) {
        Map<Key, Binding> loaded = Map.of();
        boolean ok = false;
        String reason = null;
        if (!properties.isEnabled()) {
            reason = "integration disabled";
        } else {
            try {
                loaded = load(properties.getBindingsFile(), objectMapper);
                ok = true;
            } catch (BindingConfigException ex) {
                reason = ex.getMessage();
            } catch (RuntimeException ex) {
                reason = "bindings file invalid";
            }
        }
        this.bindings = Collections.unmodifiableMap(loaded);
        this.available = ok;
        this.unavailableReason = reason;
        if (!ok && properties.isEnabled()) {
            log.warn("CourseWeave integration bindings unavailable: {}", reason);
        }
    }

    public boolean isAvailable() {
        return available;
    }

    /** Loads and validates a binding file. Exposed for focused unit tests. */
    static Map<Key, Binding> load(String file, ObjectMapper objectMapper) {
        if (file == null || file.isBlank()) {
            throw new BindingConfigException("bindings file missing");
        }
        Path path;
        try {
            path = Path.of(file.trim());
        } catch (RuntimeException ex) {
            throw new BindingConfigException("bindings file path invalid");
        }
        if (!path.isAbsolute()) {
            throw new BindingConfigException("bindings file must use an absolute path");
        }
        if (!Files.isRegularFile(path) || !Files.isReadable(path)) {
            throw new BindingConfigException("bindings file not readable");
        }
        JsonNode root;
        try {
            if (Files.size(path) > MAX_FILE_BYTES) {
                throw new BindingConfigException("bindings file too large");
            }
            root = objectMapper.readTree(Files.readAllBytes(path));
        } catch (IOException ex) {
            throw new BindingConfigException("bindings file cannot be parsed");
        }
        if (root == null || !root.isObject()) {
            throw new BindingConfigException("bindings root must be an object");
        }
        JsonNode list = root.get("bindings");
        if (list == null || !list.isArray()) {
            throw new BindingConfigException("bindings array missing");
        }
        Map<Key, Binding> result = new LinkedHashMap<>();
        Map<String, Long> studentOwners = new HashMap<>();
        for (JsonNode item : list) {
            if (!item.isObject()) {
                throw new BindingConfigException("binding entry must be an object");
            }
            long userId = positiveLong(item, "userId");
            long classId = positiveLong(item, "classId");
            long courseId = positiveLong(item, "courseId");
            String studentNo = requiredText(item, "studentNo");
            String courseCode = requiredText(item, "courseCode");
            Key key = new Key(userId, classId, courseId);
            if (result.containsKey(key)) {
                throw new BindingConfigException("duplicate binding key");
            }
            Long owner = studentOwners.putIfAbsent(studentNo, userId);
            if (owner != null && owner != userId) {
                throw new BindingConfigException("different users share one studentNo");
            }
            result.put(key, new Binding(userId, classId, courseId, studentNo, courseCode));
        }
        return result;
    }

    private static long positiveLong(JsonNode item, String field) {
        JsonNode value = item.get(field);
        if (value == null || !value.isIntegralNumber() || !value.canConvertToLong() || value.longValue() <= 0) {
            throw new BindingConfigException("binding field " + field + " must be a positive integer");
        }
        return value.longValue();
    }

    private static String requiredText(JsonNode item, String field) {
        JsonNode value = item.get(field);
        if (value == null || !value.isTextual()) {
            throw new BindingConfigException("binding field " + field + " must be a string");
        }
        String text = value.asText().trim();
        if (text.isEmpty()) {
            throw new BindingConfigException("binding field " + field + " must not be blank");
        }
        return text;
    }

    public Optional<Binding> find(long userId, long classId, long courseId) {
        if (!available) return Optional.empty();
        return Optional.ofNullable(bindings.get(new Key(userId, classId, courseId)));
    }

    public String unavailableReason() {
        return unavailableReason;
    }

    private static final class BindingConfigException extends RuntimeException {
        private BindingConfigException(String message) {
            super(message);
        }
    }
}
