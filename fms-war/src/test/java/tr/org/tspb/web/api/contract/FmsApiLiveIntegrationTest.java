package tr.org.tspb.web.api.contract;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import org.junit.Assume;
import org.junit.BeforeClass;
import org.junit.Test;

/**
 * Phase 2 live HTTP integration test suite for a deployed FMS instance.
 * <p>
 * Automatically skipped during offline Maven builds when {@code fms.api.baseUrl}
 * (or env {@code FMS_API_BASE_URL}) is not provided.
 * <p>
 * Example invocation against a running GlassFish/Payara server:
 * <pre>
 * mvn test -pl fms-war -Dtest=FmsApiLiveIntegrationTest \
 *   -Dfms.api.baseUrl=http://localhost:8080/fms-web \
 *   -Dfms.api.token=&lt;OIDC_BEARER_JWT&gt; \
 *   -Dfms.api.adminToken=&lt;ADMIN_OIDC_BEARER_JWT&gt;
 * </pre>
 */
public class FmsApiLiveIntegrationTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final HttpClient HTTP = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5))
            .build();

    private static String baseUrl;
    private static String bearerToken;
    private static String adminToken;
    private static String nonAdminToken;

    @BeforeClass
    public static void resolveConfig() {
        baseUrl = firstNonBlank(System.getProperty("fms.api.baseUrl"), System.getenv("FMS_API_BASE_URL"));
        bearerToken = firstNonBlank(System.getProperty("fms.api.token"), System.getenv("FMS_API_BEARER_TOKEN"));
        adminToken = firstNonBlank(System.getProperty("fms.api.adminToken"), System.getenv("FMS_API_ADMIN_TOKEN"));
        nonAdminToken = firstNonBlank(System.getProperty("fms.api.nonAdminToken"), System.getenv("FMS_API_NON_ADMIN_TOKEN"));

        Assume.assumeTrue("Skipping live HTTP tests (set -Dfms.api.baseUrl or FMS_API_BASE_URL to enable)",
                baseUrl != null);
        if (baseUrl.endsWith("/")) {
            baseUrl = baseUrl.substring(0, baseUrl.length() - 1);
        }
    }

    @Test
    public void healthEndpoint_returns200UpOrClean401BehindOidc() throws Exception {
        HttpResponse<String> resp = get("/api/v1/health", bearerToken);
        if (bearerToken != null) {
            assertEquals(200, resp.statusCode());
            JsonNode json = MAPPER.readTree(resp.body());
            assertEquals("UP", json.get("status").asText());
            assertEquals("v1", json.get("apiVersion").asText());
        } else {
            assertTrue("Expected 200 (public health) or 401 (OIDC-protected), got " + resp.statusCode(),
                    resp.statusCode() == 200 || resp.statusCode() == 401);
            if (resp.statusCode() == 200) {
                JsonNode json = MAPPER.readTree(resp.body());
                assertEquals("UP", json.get("status").asText());
                assertEquals("v1", json.get("apiVersion").asText());
            } else {
                assertFalse("Unauthenticated response must not leak stack trace",
                        resp.body().contains("Exception") || resp.body().contains("\tat "));
            }
        }
    }

    @Test
    public void protectedEndpoints_rejectUnauthenticatedWith401AndNoStackTrace() throws Exception {
        for (String path : new String[]{
                "/api/v1/me",
                "/api/v1/catalog",
                "/api/v1/openapi.json",
                "/api/v1/preferences",
                "/api/v1/navigation/modules",
                "/api/v1/exports",
                "/api/v1/masak/catalog",
                "/api/v1/schemas"
        }) {
            HttpResponse<String> resp = get(path, null);
            assertEquals("Expected 401 for " + path, 401, resp.statusCode());
            assertFalse("Response must not leak stack trace on " + path,
                    resp.body().contains("Exception") || resp.body().contains("\tat "));
        }
    }

    @Test
    public void authenticatedUser_canReadCoreEndpointsAndCatalog() throws Exception {
        Assume.assumeTrue("Skipping authenticated tests (set -Dfms.api.token)", bearerToken != null);

        HttpResponse<String> meResp = get("/api/v1/me", bearerToken);
        assertEquals(200, meResp.statusCode());
        JsonNode me = MAPPER.readTree(meResp.body());
        assertTrue(me.hasNonNull("username"));
        assertTrue(me.has("roles"));

        HttpResponse<String> catalogResp = get("/api/v1/catalog", bearerToken);
        assertEquals(200, catalogResp.statusCode());
        JsonNode catalog = MAPPER.readTree(catalogResp.body());
        assertEquals("/api", catalog.get("applicationPath").asText());
        assertTrue(catalog.get("count").asInt() >= 67);

        HttpResponse<String> openApiResp = get("/api/v1/openapi.json", bearerToken);
        assertEquals(200, openApiResp.statusCode());
        JsonNode openApi = MAPPER.readTree(openApiResp.body());
        assertEquals("3.0.3", openApi.get("openapi").asText());
        assertTrue("Expected OpenAPI paths", openApi.get("paths").size() >= 50);

        for (String path : new String[]{
                "/api/v1/branding",
                "/api/v1/countries",
                "/api/v1/i18n/labels?locale=tr",
                "/api/v1/i18n/locales",
                "/api/v1/preferences",
                "/api/v1/navigation/modules",
                "/api/v1/schemas"
        }) {
            HttpResponse<String> resp = get(path, bearerToken);
            assertEquals("Expected 200 for " + path, 200, resp.statusCode());
            MAPPER.readTree(resp.body()); // must be valid JSON
        }

        HttpResponse<String> badSchema = get("/api/v1/schemas/__nonexistent__", bearerToken);
        assertTrue("Expected 400 or 404 for unknown schema",
                badSchema.statusCode() == 400 || badSchema.statusCode() == 404);
        JsonNode err = MAPPER.readTree(badSchema.body());
        assertTrue(err.has("error"));
        assertTrue(err.has("message"));
        assertFalse(badSchema.body().contains("Exception"));
    }

    private static HttpResponse<String> get(String path, String token) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder()
                .uri(URI.create(baseUrl + path))
                .timeout(Duration.ofSeconds(10))
                .header("Accept", "application/json")
                .GET();
        if (token != null && !token.isBlank()) {
            builder.header("Authorization", "Bearer " + token);
        }
        return HTTP.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }

    private static String firstNonBlank(String a, String b) {
        if (a != null && !a.isBlank()) {
            return a.trim();
        }
        if (b != null && !b.isBlank()) {
            return b.trim();
        }
        return null;
    }
}
