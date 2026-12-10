package com.quizmaster.ai.gemini;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Builders for Gemini's responseSchema (OpenAPI-style subset). Gemini then
 * returns JSON that matches it, so answers can be read without guessing.
 */
public final class Schema {
    private Schema() {}

    public static Map<String, Object> str(String description) {
        return withDesc(Map.of("type", "STRING"), description);
    }

    public static Map<String, Object> enumOf(String description, String... values) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("type", "STRING");
        m.put("enum", List.of(values));
        return withDesc(m, description);
    }

    public static Map<String, Object> integer(String description) {
        return withDesc(Map.of("type", "INTEGER"), description);
    }

    public static Map<String, Object> number(String description) {
        return withDesc(Map.of("type", "NUMBER"), description);
    }

    public static Map<String, Object> bool(String description) {
        return withDesc(Map.of("type", "BOOLEAN"), description);
    }

    public static Map<String, Object> array(Map<String, Object> items, String description) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("type", "ARRAY");
        m.put("items", items);
        return withDesc(m, description);
    }

    /** props in order; every listed key is required. */
    public static Map<String, Object> object(Map<String, Object> props, String... required) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("type", "OBJECT");
        m.put("properties", props);
        m.put("required", List.of(required));
        m.put("propertyOrdering", List.copyOf(props.keySet()));
        return m;
    }

    /** Ordered map helper: props("a", schemaA, "b", schemaB, ...). */
    public static Map<String, Object> props(Object... kv) {
        Map<String, Object> m = new LinkedHashMap<>();
        for (int i = 0; i + 1 < kv.length; i += 2) {
            m.put((String) kv[i], kv[i + 1]);
        }
        return m;
    }

    private static Map<String, Object> withDesc(Map<String, Object> base, String description) {
        Map<String, Object> m = new LinkedHashMap<>(base);
        if (description != null && !description.isBlank()) m.put("description", description);
        return m;
    }
}
