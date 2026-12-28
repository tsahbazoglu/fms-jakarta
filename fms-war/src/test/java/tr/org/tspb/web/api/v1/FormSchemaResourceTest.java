package tr.org.tspb.web.api.v1;

import static org.junit.Assert.*;

import org.junit.Test;
import tr.org.tspb.web.api.v1.dto.SchemaValidationResultDto;
import tr.org.tspb.web.service.FormSchemaValidationService;

public class FormSchemaResourceTest {

    private final FormSchemaResource resource = new FormSchemaResource(new FormSchemaValidationService());

    @Test
    public void listsAndFetchesSchemas() {
        assertEquals(5, resource.listSchemaTypes().size());
        assertTrue(resource.getSchema("field").contains("{"));
    }

    @Test
    public void validatesJsonThroughResource() {
        SchemaValidationResultDto result = resource.validate("form", "{}");
        assertEquals("form", result.getSchemaType());
        assertFalse(result.isValid());
    }
}
