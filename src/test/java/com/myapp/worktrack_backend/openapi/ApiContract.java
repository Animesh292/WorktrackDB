package com.myapp.worktrack_backend.openapi;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.io.InputStream;
import java.util.Map;
import java.util.TreeSet;

import static org.junit.jupiter.api.Assertions.*;

/** Compares real answers with openapi.json, so that the description cannot drift away from the application. */
public final class ApiContract {
    public static final JsonNode SPEC = load();

    private ApiContract() {
    }

    private static JsonNode load() {
        try (InputStream in = ApiContract.class.getResourceAsStream("/static/openapi.json")) {
            return JsonMapper.builder().build().readTree(in);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    static JsonNode resolve(JsonNode node) {
        return node.has("$ref") ? SPEC.at(node.get("$ref").asString().substring(1)) : node;
    }

    /** The documented operation for a real path. Fixed segments win over variables, as in Spring. Null if there is none. */
    private static JsonNode operation(String method, String path) {
        String[] real = path.split("[?]")[0].split("/", -1);
        JsonNode best = null;
        int variables = Integer.MAX_VALUE;
        for (Map.Entry<String, JsonNode> e : SPEC.get("paths").properties()) {
            String[] documented = e.getKey().split("/", -1);
            boolean matches = documented.length == real.length;
            int count = 0;
            for (int i = 0; matches && i < real.length; i++) {
                boolean variable = documented[i].startsWith("{");
                matches = variable || documented[i].equals(real[i]);
                count += variable ? 1 : 0;
            }
            if (matches && count < variables && e.getValue().has(method.toLowerCase())) {
                best = e.getValue().get(method.toLowerCase());
                variables = count;
            }
        }
        return best;
    }

    /** Status, field names, types and enum values of one real answer. Requests to undocumented routes are not judged. */
    public static void check(String method, String path, int status, JsonNode body) {
        JsonNode operation = operation(method, path);
        if (operation == null || status == 405 || status == 415 || status == 500) { // errors that any route can have
            return;
        }
        String where = method + " " + path + " " + status;
        JsonNode response = operation.get("responses").get(String.valueOf(status));
        assertNotNull(response, where + " is not documented: " + body);
        JsonNode json = resolve(response).path("content").path("application/json");
        if (!json.isMissingNode()) {
            check(where, json.get("schema"), body);
        }
    }

    private static void check(String where, JsonNode unresolved, JsonNode value) {
        JsonNode schema = resolve(unresolved);
        assertFalse(schema.isMissingNode(), where + ": " + unresolved);
        if (value.isNull()) {
            return; // every response field may be null
        }
        switch (schema.path("type").asString()) {
            case "object" -> {
                assertTrue(value.isObject(), where + ": object expected, got " + value);
                if (schema.has("properties")) {
                    assertEquals(new TreeSet<>(schema.get("properties").propertyNames()), new TreeSet<>(value.propertyNames()), where);
                    value.properties().forEach(e -> check(where + "." + e.getKey(), schema.get("properties").get(e.getKey()), e.getValue()));
                } else {
                    value.properties().forEach(e -> check(where + "." + e.getKey(), schema.get("additionalProperties"), e.getValue()));
                }
            }
            case "array" -> {
                assertTrue(value.isArray(), where + ": list expected, got " + value);
                value.forEach(element -> check(where + "[]", schema.get("items"), element));
            }
            case "string" -> {
                assertTrue(value.isString(), where + ": text expected, got " + value);
                if (schema.has("enum")) {
                    assertTrue(schema.get("enum").valueStream().anyMatch(value::equals), where + ": undocumented value " + value);
                }
            }
            case "integer" -> assertTrue(value.isIntegralNumber(), where + ": whole number expected, got " + value);
            case "number" -> assertTrue(value.isNumber(), where + ": number expected, got " + value);
            case "boolean" -> assertTrue(value.isBoolean(), where + ": true or false expected, got " + value);
            default -> fail(where + ": schema without type " + schema);
        }
    }
}
