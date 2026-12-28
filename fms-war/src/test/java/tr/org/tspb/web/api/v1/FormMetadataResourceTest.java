package tr.org.tspb.web.api.v1;

import static org.junit.Assert.*;

import org.junit.Test;
import tr.org.tspb.web.api.ApiException;
import tr.org.tspb.web.context.ApiUserContext;
import tr.org.tspb.web.service.FormMetadataService;

public class FormMetadataResourceTest {

    @Test
    public void rejectsUnauthenticatedCalls() {
        FormMetadataResource resource = new FormMetadataResource(new ApiUserContext(), new FormMetadataService());

        try {
            resource.getFormDefinition("projA", "form1");
            fail("Expected 401 ApiException");
        } catch (ApiException ex) {
            assertEquals(401, ex.getStatus());
        }
    }
}
