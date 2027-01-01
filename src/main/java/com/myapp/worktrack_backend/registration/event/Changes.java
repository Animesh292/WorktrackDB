package com.myapp.worktrack_backend.registration.event;

import tools.jackson.databind.json.JsonMapper;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/** Collects the fields that an edit really changed, as two JSON objects for the activity history. */
public class Changes {
    private static final int MAX_VALUE_LENGTH = 500;
    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final Map<String, String> before = new LinkedHashMap<>();
    private final Map<String, String> full = new LinkedHashMap<>();
    private final Map<String, String> after = new LinkedHashMap<>();

    public Changes add(String field, Object oldValue, Object newValue) {
        if (!Objects.equals(oldValue, newValue)) {
            before.put(field, text(oldValue));
            full.put(field, oldValue == null ? null : oldValue.toString());
            after.put(field, text(newValue));
        }
        return this;
    }

    public boolean isEmpty() {
        return after.isEmpty();
    }

    public String fields() {
        return String.join(", ", after.keySet());
    }

    public String oldValues() {
        return JSON.writeValueAsString(before);
    }

    public String newValues() {
        return JSON.writeValueAsString(after);
    }

    /** The previous values without shortening, or null if none was shortened. */
    public String undoValues() {
        return full.equals(before) ? null : JSON.writeValueAsString(full);
    }

    /** A value as it appears in the history. */
    public static String text(Object value) {
        if (value == null) {
            return null;
        }
        String s = value.toString();
        return s.length() > MAX_VALUE_LENGTH ? s.substring(0, MAX_VALUE_LENGTH) + "..." : s;
    }
}
