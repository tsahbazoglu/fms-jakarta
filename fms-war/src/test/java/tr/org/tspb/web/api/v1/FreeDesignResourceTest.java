package tr.org.tspb.web.api.v1;

import static org.junit.Assert.*;

import org.junit.Test;
import tr.org.tspb.web.api.ApiException;
import tr.org.tspb.web.context.ApiUserContext;
import tr.org.tspb.web.service.FreeDesignService;

public class FreeDesignResourceTest {

    @Test
    public void rejectsUnauthenticatedCalls() {
        FreeDesignResource resource = new FreeDesignResource(new ApiUserContext(), new FreeDesignService());
        String validId = "507f1f77bcf86cd799439011";

        try {
            resource.listCommonRecords("projFree", "freeForm1", 0, 50);
            fail("Expected 401 ApiException");
        } catch (ApiException ex) {
            assertEquals(401, ex.getStatus());
        }

        try {
            resource.getRecordWithLicenses("projFree", "freeForm1", validId);
            fail("Expected 401 ApiException");
        } catch (ApiException ex) {
            assertEquals(401, ex.getStatus());
        }

        try {
            resource.deleteAttachment("projFree", "freeForm1", validId, validId);
            fail("Expected 401 ApiException");
        } catch (ApiException ex) {
            assertEquals(401, ex.getStatus());
        }
    }
}
