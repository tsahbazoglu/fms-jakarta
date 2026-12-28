package tr.org.tspb.web.api.v1;

import static org.junit.Assert.*;

import org.junit.Test;
import tr.org.tspb.service.BulkUploadService;
import tr.org.tspb.web.api.ApiException;
import tr.org.tspb.web.api.v1.dto.BulkUploadRequest;
import tr.org.tspb.web.context.ApiUserContext;
import tr.org.tspb.web.service.FormMetadataService;

public class BulkUploadResourceTest {

    @Test
    public void rejectsUnauthenticatedCalls() {
        BulkUploadResource resource = new BulkUploadResource(
                new ApiUserContext(), new FormMetadataService(), new BulkUploadService());

        try {
            resource.uploadJson("projA", "form1", new BulkUploadRequest());
            fail("Expected 401 ApiException");
        } catch (ApiException ex) {
            assertEquals(401, ex.getStatus());
        }

        try {
            resource.uploadXlsx("projA", "form1", null, "UPSERT", "code", true);
            fail("Expected 401 ApiException");
        } catch (ApiException ex) {
            assertEquals(401, ex.getStatus());
        }
    }
}
