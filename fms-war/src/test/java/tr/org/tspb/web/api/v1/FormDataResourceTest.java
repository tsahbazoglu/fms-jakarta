package tr.org.tspb.web.api.v1;

import static org.junit.Assert.*;

import java.util.Map;
import org.junit.Test;
import tr.org.tspb.web.api.ApiException;
import tr.org.tspb.web.context.ApiUserContext;
import tr.org.tspb.web.service.FormDataService;

public class FormDataResourceTest {

    @Test
    public void rejectsUnauthenticatedCalls() {
        FormDataResource resource = new FormDataResource(new ApiUserContext(), new FormDataService());
        String validId = "507f1f77bcf86cd799439011";

        try {
            resource.listRecords("projA", "form1", 0, 50);
            fail("Expected 401 ApiException");
        } catch (ApiException ex) {
            assertEquals(401, ex.getStatus());
        }

        try {
            resource.getRecordById("projA", "form1", validId);
            fail("Expected 401 ApiException");
        } catch (ApiException ex) {
            assertEquals(401, ex.getStatus());
        }

        try {
            resource.createRecord("projA", "form1", Map.of("amount", 10));
            fail("Expected 401 ApiException");
        } catch (ApiException ex) {
            assertEquals(401, ex.getStatus());
        }

        try {
            resource.updateRecord("projA", "form1", validId, Map.of("amount", 20));
            fail("Expected 401 ApiException");
        } catch (ApiException ex) {
            assertEquals(401, ex.getStatus());
        }

        try {
            resource.deleteRecord("projA", "form1", validId);
            fail("Expected 401 ApiException");
        } catch (ApiException ex) {
            assertEquals(401, ex.getStatus());
        }
    }
}
