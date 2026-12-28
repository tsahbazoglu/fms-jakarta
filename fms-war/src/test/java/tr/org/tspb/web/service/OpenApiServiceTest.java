package tr.org.tspb.web.service;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Map;
import org.junit.Test;

public class OpenApiServiceTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Test
    public void generateSpec_producesValidOpenApi303WithBearerAuthAndErrorSchema() throws Exception {
        OpenApiService service = new OpenApiService();
        Map<String, Object> spec = service.generateSpec("http://localhost:8080/fms-web");

        String json = MAPPER.writeValueAsString(spec);
        JsonNode root = MAPPER.readTree(json);

        assertEquals("3.0.3", root.get("openapi").asText());
        assertEquals("FMS REST API", root.get("info").get("title").asText());
        assertEquals("http://localhost:8080/fms-web", root.get("servers").get(0).get("url").asText());

        JsonNode bearer = root.get("components").get("securitySchemes").get("bearerAuth");
        assertNotNull(bearer);
        assertEquals("http", bearer.get("type").asText());
        assertEquals("bearer", bearer.get("scheme").asText());

        JsonNode errorSchema = root.get("components").get("schemas").get("ApiErrorResponse");
        assertNotNull(errorSchema);
        assertTrue(errorSchema.get("properties").has("status"));
        assertTrue(errorSchema.get("properties").has("error"));
        assertTrue(errorSchema.get("properties").has("message"));

        JsonNode paths = root.get("paths");
        assertTrue("Expected at least 40 distinct v1 paths", paths.size() >= 40);
        assertTrue(paths.has("/api/v1/health"));
        assertTrue(paths.has("/api/v1/openapi.json"));
        assertTrue(paths.has("/api/v1/forms/{projectKey}/{formKey}/records"));
        assertTrue(paths.has("/api/v1/admin/users/{uid}"));

        JsonNode recordsGet = paths.get("/api/v1/forms/{projectKey}/{formKey}/records").get("get");
        assertNotNull(recordsGet);
        assertTrue(recordsGet.get("parameters").isArray());
        assertTrue(recordsGet.get("parameters").size() >= 2);
    }
}
