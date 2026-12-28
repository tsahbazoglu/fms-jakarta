package tr.org.tspb.web.api;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.ws.rs.core.Response;
import org.junit.Test;

/**
 * Phase 2 error-contract tests ensuring all API errors serialize to the standard
 * {@link ApiErrorResponse} JSON schema without leaking stack traces or internal details.
 */
public class ApiErrorEnvelopeContractTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private final GlobalExceptionMapper mapper = new GlobalExceptionMapper();

    @Test
    public void apiExceptions_serializeCleanEnvelopeForAllStatusCodes() throws Exception {
        assertEnvelope(ApiException.badRequest("invalid_request", "Geçersiz veri."), 400, "invalid_request");
        assertEnvelope(ApiException.unauthorized("Kimlik doğrulama gerekli."), 401, "unauthorized");
        assertEnvelope(ApiException.forbidden("Yetkiniz yok."), 403, "forbidden");
        assertEnvelope(ApiException.notFound("record_not_found", "Kayıt bulunamadı."), 404, "record_not_found");
        assertEnvelope(new ApiException(Response.Status.CONFLICT, "duplicate", "Kayıt zaten mevcut."), 409, "duplicate");
        assertEnvelope(ApiException.internalError("db_error", "İşlem sırasında bir hata oluştu.",
                new RuntimeException("mongodb://admin:secret@10.0.0.5:27017")), 500, "db_error");
    }

    @Test
    public void unexpectedRuntimeException_neverLeaksInternalMessageOrStackTrace() throws Exception {
        RuntimeException sensitive = new RuntimeException(
                "LDAP bind failed for cn=admin,dc=tspb,dc=org,dc=tr with secret=TopSecret123");

        ApiErrorResponse error = mapper.buildError(sensitive, "/v1/admin/users");
        String json = MAPPER.writeValueAsString(error);
        JsonNode root = MAPPER.readTree(json);

        assertEquals(500, root.get("status").asInt());
        assertEquals("internal_error", root.get("error").asText());
        assertEquals("/v1/admin/users", root.get("path").asText());
        assertNotNull(root.get("timestamp").asText());
        assertFalse("Internal LDAP detail leaked into JSON", json.contains("TopSecret123"));
        assertFalse("Internal DN leaked into JSON", json.contains("cn=admin"));
        assertFalse("Exception class name leaked into JSON", json.contains("RuntimeException"));
    }

    @Test
    public void illegalArgumentException_mapsTo400WithoutLeakingInternalDetails() throws Exception {
        IllegalArgumentException sensitive = new IllegalArgumentException("SQL syntax error near SELECT * FROM users");
        ApiErrorResponse error = mapper.buildError(sensitive, "/v1/forms/p/f/records");
        String json = MAPPER.writeValueAsString(error);
        JsonNode root = MAPPER.readTree(json);

        assertEquals(400, root.get("status").asInt());
        assertEquals("invalid_request", root.get("error").asText());
        assertFalse("Raw IllegalArgumentException message leaked", json.contains("SELECT * FROM"));
    }

    private void assertEnvelope(ApiException ex, int expectedStatus, String expectedError) throws Exception {
        ApiErrorResponse resp = mapper.buildError(ex, "/v1/test");
        String json = MAPPER.writeValueAsString(resp);
        JsonNode root = MAPPER.readTree(json);

        assertEquals(expectedStatus, root.get("status").asInt());
        assertEquals(expectedError, root.get("error").asText());
        assertTrue(root.hasNonNull("message"));
        assertEquals("/v1/test", root.get("path").asText());
        assertTrue(root.hasNonNull("timestamp"));
        assertFalse("Must not leak secret credentials", json.contains("secret@10.0.0.5"));
    }
}
