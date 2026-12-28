package tr.org.tspb.web.service;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.ws.rs.DefaultValue;
import jakarta.ws.rs.HeaderParam;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.QueryParam;
import java.lang.reflect.Method;
import java.lang.reflect.Parameter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import tr.org.tspb.util.tools.ApiPathPrinter;

/**
 * Generates an OpenAPI 3.0.3 specification document directly from the registered
 * JAX-RS {@code /api/v1/*} resources so React/TypeScript clients, Swagger UI, and
 * contract tests always stay synchronized with the backend.
 */
@ApplicationScoped
public class OpenApiService {

    private static final String V1_PACKAGE = "tr.org.tspb.web.api.v1.";
    private static final Pattern PATH_PARAM_PATTERN = Pattern.compile("\\{([^}]+)}");

    public Map<String, Object> generateSpec(String serverUrl) {
        Map<String, Object> spec = new LinkedHashMap<>();
        spec.put("openapi", "3.0.3");

        Map<String, Object> info = new LinkedHashMap<>();
        info.put("title", "FMS REST API");
        info.put("version", "1.7.0-beta");
        info.put("description", "Unified headless REST API for FMS (shared with JSF managed bean bridges).");
        spec.put("info", info);

        List<Map<String, Object>> servers = new ArrayList<>();
        Map<String, Object> server = new LinkedHashMap<>();
        server.put("url", (serverUrl != null && !serverUrl.isBlank()) ? serverUrl : "/");
        servers.add(server);
        spec.put("servers", servers);

        spec.put("security", Collections.singletonList(
                Collections.singletonMap("bearerAuth", Collections.emptyList())));

        Map<String, Object> paths = new LinkedHashMap<>();
        List<ApiPathPrinter.EndpointInfo> endpoints = ApiPathPrinter.scanEndpoints("/");
        for (ApiPathPrinter.EndpointInfo ep : endpoints) {
            if (!ep.getFullUri().startsWith("/api/v1/")) {
                continue;
            }
            @SuppressWarnings("unchecked")
            Map<String, Object> pathItem = (Map<String, Object>) paths.computeIfAbsent(
                    ep.getFullUri(), k -> new LinkedHashMap<String, Object>());
            pathItem.put(ep.getHttpMethod().toLowerCase(Locale.ROOT), buildOperation(ep));
        }
        spec.put("paths", paths);
        spec.put("components", buildComponents());
        return spec;
    }

    private Map<String, Object> buildOperation(ApiPathPrinter.EndpointInfo ep) {
        Map<String, Object> op = new LinkedHashMap<>();
        String[] handlerParts = ep.getHandler().split("#");
        String resourceSimpleName = handlerParts[0];
        String methodName = handlerParts.length > 1 ? handlerParts[1] : "";

        op.put("operationId", resourceSimpleName + "_" + methodName);
        op.put("tags", Collections.singletonList(resolveTag(resourceSimpleName)));
        op.put("summary", ep.getHttpMethod() + " " + ep.getFullUri());

        if ("/api/v1/health".equals(ep.getFullUri()) || "/api/v1/openapi.json".equals(ep.getFullUri())) {
            op.put("security", Collections.emptyList());
        }

        Method javaMethod = findHandlerMethod(resourceSimpleName, methodName);
        List<Map<String, Object>> parameters = extractParameters(ep.getFullUri(), javaMethod);
        if (!parameters.isEmpty()) {
            op.put("parameters", parameters);
        }

        if (isBodyMethod(ep.getHttpMethod()) && ep.getConsumes() != null && !"-".equals(ep.getConsumes())) {
            Map<String, Object> content = new LinkedHashMap<>();
            for (String mediaType : ep.getConsumes().split(",")) {
                String trimmed = mediaType.trim();
                if (!trimmed.isEmpty()) {
                    Map<String, Object> mediaObj = new LinkedHashMap<>();
                    mediaObj.put("schema", Collections.singletonMap("type", "object"));
                    content.put(trimmed, mediaObj);
                }
            }
            if (!content.isEmpty()) {
                Map<String, Object> reqBody = new LinkedHashMap<>();
                reqBody.put("required", true);
                reqBody.put("content", content);
                op.put("requestBody", reqBody);
            }
        }

        op.put("responses", buildResponses(ep));
        return op;
    }

    private List<Map<String, Object>> extractParameters(String fullUri, Method javaMethod) {
        Map<String, Map<String, Object>> paramsByKey = new LinkedHashMap<>();

        Matcher matcher = PATH_PARAM_PATTERN.matcher(fullUri);
        while (matcher.find()) {
            String name = matcher.group(1);
            Map<String, Object> param = new LinkedHashMap<>();
            param.put("name", name);
            param.put("in", "path");
            param.put("required", true);
            param.put("schema", Collections.singletonMap("type", "string"));
            paramsByKey.put("path:" + name, param);
        }

        if (javaMethod != null) {
            for (Parameter p : javaMethod.getParameters()) {
                PathParam pathParam = p.getAnnotation(PathParam.class);
                QueryParam queryParam = p.getAnnotation(QueryParam.class);
                HeaderParam headerParam = p.getAnnotation(HeaderParam.class);
                DefaultValue defaultVal = p.getAnnotation(DefaultValue.class);

                if (pathParam != null) {
                    paramsByKey.put("path:" + pathParam.value(),
                            buildParam(pathParam.value(), "path", true, p.getType(), defaultVal));
                } else if (queryParam != null) {
                    paramsByKey.put("query:" + queryParam.value(),
                            buildParam(queryParam.value(), "query", false, p.getType(), defaultVal));
                } else if (headerParam != null) {
                    paramsByKey.put("header:" + headerParam.value(),
                            buildParam(headerParam.value(), "header", false, p.getType(), defaultVal));
                }
            }
        }
        return new ArrayList<>(paramsByKey.values());
    }

    private Map<String, Object> buildParam(String name, String in, boolean required,
                                           Class<?> javaType, DefaultValue defaultValue) {
        Map<String, Object> param = new LinkedHashMap<>();
        param.put("name", name);
        param.put("in", in);
        param.put("required", required);
        Map<String, Object> schema = new LinkedHashMap<>();
        schema.put("type", toOpenApiType(javaType));
        if (defaultValue != null) {
            schema.put("default", defaultValue.value());
        }
        param.put("schema", schema);
        return param;
    }

    private Map<String, Object> buildResponses(ApiPathPrinter.EndpointInfo ep) {
        Map<String, Object> responses = new LinkedHashMap<>();

        Map<String, Object> ok = new LinkedHashMap<>();
        ok.put("description", "Successful response");
        if (ep.getProduces() != null && !"-".equals(ep.getProduces())) {
            Map<String, Object> content = new LinkedHashMap<>();
            for (String mediaType : ep.getProduces().split(",")) {
                String trimmed = mediaType.trim();
                if (!trimmed.isEmpty()) {
                    String schemaType = trimmed.contains("json") ? "object" : "string";
                    Map<String, Object> schema = new LinkedHashMap<>();
                    schema.put("type", schemaType);
                    if (!trimmed.contains("json")) {
                        schema.put("format", "binary");
                    }
                    content.put(trimmed, Collections.singletonMap("schema", schema));
                }
            }
            if (!content.isEmpty()) {
                ok.put("content", content);
            }
        }
        responses.put("200", ok);
        responses.put("400", errorResponseRef("Invalid request parameters"));
        responses.put("401", errorResponseRef("Authentication required"));
        responses.put("403", errorResponseRef("Insufficient permissions"));
        responses.put("404", errorResponseRef("Resource not found"));
        responses.put("500", errorResponseRef("Internal server error"));
        return responses;
    }

    private Map<String, Object> errorResponseRef(String description) {
        Map<String, Object> resp = new LinkedHashMap<>();
        resp.put("description", description);
        Map<String, Object> schema = Collections.singletonMap("$ref", "#/components/schemas/ApiErrorResponse");
        resp.put("content", Collections.singletonMap("application/json", Collections.singletonMap("schema", schema)));
        return resp;
    }

    private Map<String, Object> buildComponents() {
        Map<String, Object> components = new LinkedHashMap<>();

        Map<String, Object> bearerAuth = new LinkedHashMap<>();
        bearerAuth.put("type", "http");
        bearerAuth.put("scheme", "bearer");
        bearerAuth.put("bearerFormat", "JWT");
        components.put("securitySchemes", Collections.singletonMap("bearerAuth", bearerAuth));

        Map<String, Object> errorProps = new LinkedHashMap<>();
        errorProps.put("status", Collections.singletonMap("type", "integer"));
        errorProps.put("error", Collections.singletonMap("type", "string"));
        errorProps.put("message", Collections.singletonMap("type", "string"));
        errorProps.put("path", Collections.singletonMap("type", "string"));
        errorProps.put("timestamp", Collections.singletonMap("type", "string"));

        Map<String, Object> errorSchema = new LinkedHashMap<>();
        errorSchema.put("type", "object");
        errorSchema.put("properties", errorProps);
        components.put("schemas", Collections.singletonMap("ApiErrorResponse", errorSchema));

        return components;
    }

    private Method findHandlerMethod(String resourceSimpleName, String methodName) {
        if (resourceSimpleName == null || methodName == null || methodName.isBlank()) {
            return null;
        }
        try {
            Class<?> clazz = Class.forName(V1_PACKAGE + resourceSimpleName);
            for (Method m : clazz.getDeclaredMethods()) {
                if (m.getName().equals(methodName)) {
                    return m;
                }
            }
        } catch (ClassNotFoundException ignored) {
            // Non-v1 resource
        }
        return null;
    }

    private static String resolveTag(String resourceSimpleName) {
        if (resourceSimpleName == null) {
            return "General";
        }
        return resourceSimpleName.endsWith("Resource")
                ? resourceSimpleName.substring(0, resourceSimpleName.length() - "Resource".length())
                : resourceSimpleName;
    }

    private static boolean isBodyMethod(String httpMethod) {
        return "POST".equalsIgnoreCase(httpMethod)
                || "PUT".equalsIgnoreCase(httpMethod)
                || "PATCH".equalsIgnoreCase(httpMethod);
    }

    private static String toOpenApiType(Class<?> type) {
        if (type == int.class || type == Integer.class || type == long.class || type == Long.class) {
            return "integer";
        }
        if (type == double.class || type == Double.class || type == float.class || type == Float.class) {
            return "number";
        }
        if (type == boolean.class || type == Boolean.class) {
            return "boolean";
        }
        return "string";
    }
}
