package tr.org.tspb.web.service;

import static org.junit.Assert.*;

import java.util.List;
import org.junit.Test;
import tr.org.tspb.web.api.ApiException;
import tr.org.tspb.web.api.v1.dto.SchemaValidationResultDto;

public class FormSchemaValidationServiceTest {

    private final FormSchemaValidationService service = new FormSchemaValidationService();

    @Test
    public void loadsAllFiveSchemas() {
        List<String> types = service.getSupportedTypes();
        assertEquals(5, types.size());
        assertTrue(types.contains("form"));
        assertTrue(types.contains("named-queries"));
        assertTrue(types.contains("field"));
        assertTrue(types.contains("field-items"));
        assertTrue(types.contains("field-ajax"));

        for (String type : types) {
            String raw = service.getRawSchema(type);
            assertNotNull(raw);
            assertTrue(raw.startsWith("{"));
        }
    }

    @Test
    public void returnsValidationErrorsForInvalidFormPayload() {
        SchemaValidationResultDto result = service.validateJson("form", "{\"unexpected\": 123}");
        assertEquals("form", result.getSchemaType());
        assertFalse(result.isValid());
        assertFalse(result.getErrors().isEmpty());
    }

    @Test
    public void rejectsMalformedJsonWithBadRequest() {
        try {
            service.validateJson("form", "{broken-json");
            fail("Expected 400 ApiException");
        } catch (ApiException ex) {
            assertEquals(400, ex.getStatus());
            assertEquals("invalid_json", ex.getErrorCode());
        }
    }

    @Test
    public void rejectsUnknownSchemaTypeWithNotFound() {
        try {
            service.getRawSchema("does-not-exist");
            fail("Expected 404 ApiException");
        } catch (ApiException ex) {
            assertEquals(404, ex.getStatus());
            assertEquals("schema_not_found", ex.getErrorCode());
        }
    }
}
