package com.myapp.worktrack_backend.openapi;

import com.fasterxml.jackson.annotation.JsonProperty;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.MethodParameter;
import org.springframework.core.ResolvableType;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.data.domain.Page;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.mvc.method.RequestMappingInfo;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;
import tools.jackson.databind.JsonNode;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

/** openapi.json is written by hand. These tests fail when a route or a field is added, renamed or removed without it. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "spring.datasource.url=jdbc:h2:mem:worktrack_openapi;MODE=MySQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE")
class OpenApiContractTest {
    private static final Set<String> DOCUMENTATION_PAGES = Set.of("/api-docs", "/swagger-ui", "/swagger-ui.html");

    @Autowired @Qualifier("requestMappingHandlerMapping") RequestMappingHandlerMapping mapping;
    @Value("${local.server.port}") int port;

    /** "GET /projects/{projectId}" and its method. */
    private Map<String, HandlerMethod> routes() {
        Map<String, HandlerMethod> routes = new TreeMap<>();
        for (Map.Entry<RequestMappingInfo, HandlerMethod> e : mapping.getHandlerMethods().entrySet()) {
            if (!e.getValue().getBeanType().getName().startsWith("com.myapp")) {
                continue;
            }
            for (String path : e.getKey().getPatternValues()) {
                for (RequestMethod method : e.getKey().getMethodsCondition().getMethods()) {
                    if (!DOCUMENTATION_PAGES.contains(path)) {
                        routes.put(method + " " + (path.startsWith("/") ? path : "/" + path), e.getValue());
                    }
                }
            }
        }
        return routes;
    }

    private static Map<String, JsonNode> documented() {
        Map<String, JsonNode> operations = new TreeMap<>();
        ApiContract.SPEC.get("paths").properties().forEach(path -> path.getValue().properties()
                .forEach(method -> operations.put(method.getKey().toUpperCase() + " " + path.getKey(), method.getValue())));
        return operations;
    }

    @Test
    void everyRouteIsDocumentedAndEveryDocumentedRouteExists() {
        assertEquals(String.join("\n", routes().keySet()), String.join("\n", documented().keySet()));
        var ids = documented().values().stream().map(o -> o.get("operationId").asString()).toList();
        assertEquals(ids.size(), Set.copyOf(ids).size(), "operation ids are unique");
    }

    private static String schemaOf(ResolvableType type) {
        Class<?> c = type.toClass();
        if (Page.class.isAssignableFrom(c)) {
            return "Page" + type.getGeneric(0).toClass().getSimpleName();
        }
        return List.class.isAssignableFrom(c) ? "[" + type.getGeneric(0).toClass().getSimpleName() : c.getSimpleName();
    }

    private static String schemaOf(JsonNode schema) {
        return schema.has("items") ? "[" + schemaOf(schema.get("items")) : schema.path("$ref").asString("").replaceAll(".*/", "");
    }

    @Test
    void bodiesAndPathVariablesAreThoseOfTheControllers() {
        routes().forEach((route, handler) -> {
            JsonNode operation = documented().get(route);
            String requestBody = "";
            Set<String> variables = new TreeSet<>();
            for (MethodParameter p : handler.getMethodParameters()) {
                if (p.hasParameterAnnotation(RequestBody.class)) {
                    requestBody = p.getParameterType().getSimpleName();
                }
                if (p.hasParameterAnnotation(PathVariable.class)) {
                    variables.add(p.getParameter().getName());
                }
            }
            assertEquals(requestBody, schemaOf(operation.path("requestBody").path("content").path("application/json").path("schema")), route);
            assertEquals(variables, operation.path("parameters").valueStream().filter(p -> p.get("in").asString().equals("path"))
                    .map(p -> p.get("name").asString()).collect(Collectors.toCollection(TreeSet::new)), route);

            ResolvableType returned = ResolvableType.forMethodReturnType(handler.getMethod());
            String type = returned.toClass() == ResponseEntity.class ? schemaOf(returned.getGeneric(0)) : schemaOf(returned);
            if (type.contains("DTO")) { // the others return text, a small map or nothing
                JsonNode success = operation.get("responses").properties().stream().filter(r -> r.getKey().startsWith("2")).findFirst().orElseThrow().getValue();
                assertEquals(type, schemaOf(success.path("content").path("application/json").path("schema")), route);
            }
        });
    }

    @Test
    void schemasHaveTheFieldsOfTheirClasses() throws Exception {
        int checked = 0;
        for (Resource file : new PathMatchingResourcePatternResolver().getResources("classpath*:com/myapp/worktrack_backend/registration/dto/**/*.class")) {
            String name = file.getURL().getPath().replaceAll(".*(com/myapp/.*)[.]class$", "$1").replace('/', '.').replace("%24", "$");
            Class<?> type = Class.forName(name);
            JsonNode schema = ApiContract.SPEC.at("/components/schemas/" + type.getSimpleName());
            if (type.getSimpleName().isEmpty() || schema.isMissingNode() || type.isEnum()) {
                continue;
            }
            Set<String> fields = Arrays.stream(type.getDeclaredFields()).filter(f -> !Modifier.isStatic(f.getModifiers()) && !f.isSynthetic())
                    .map(OpenApiContractTest::jsonName).collect(Collectors.toCollection(TreeSet::new));
            assertEquals(fields, new TreeSet<>(schema.get("properties").propertyNames()), name);
            checked++;
        }
        long documented = ApiContract.SPEC.at("/components/schemas").propertyNames().stream().filter(n -> n.endsWith("DTO") && !n.startsWith("Page") || n.equals("Figures")).count();
        assertEquals(documented, checked, "documented schemas without a class");
    }

    private static String jsonName(Field field) {
        JsonProperty renamed = field.getAnnotation(JsonProperty.class);
        return renamed == null || renamed.value().isEmpty() ? field.getName() : renamed.value();
    }

    /** Only the routes marked as public answer without a token. */
    @Test
    void everyOtherRouteNeedsAToken() throws Exception {
        HttpClient http = HttpClient.newHttpClient();
        int open = 0;
        for (Map.Entry<String, JsonNode> e : documented().entrySet()) {
            String[] route = e.getKey().split(" ");
            var request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + route[1].replaceAll("[{]\\w+}", "1")))
                    .header("Content-Type", "application/json").method(route[0], HttpRequest.BodyPublishers.ofString("{}")).build();
            HttpResponse<String> answer = http.send(request, HttpResponse.BodyHandlers.ofString());
            if (e.getValue().has("security")) {
                assertNotEquals(401, answer.statusCode(), e.getKey());
                open++;
            } else {
                assertEquals(401, answer.statusCode(), e.getKey());
                assertTrue(answer.body().contains("UNAUTHENTICATED"), e.getKey());
            }
        }
        assertEquals(5, open);
    }
}
