package tr.org.tspb.web.api.v1;

import static org.junit.Assert.*;

import org.junit.Test;
import tr.org.tspb.service.BulkCopyService;
import tr.org.tspb.web.api.ApiException;
import tr.org.tspb.web.api.v1.dto.BulkCopyRequest;
import tr.org.tspb.web.context.ApiUserContext;
import tr.org.tspb.web.service.FormMetadataService;

public class BulkCopyResourceTest {

    @Test
    public void rejectsUnauthenticatedCalls() {
        BulkCopyResource resource = new BulkCopyResource(
                new ApiUserContext(), new FormMetadataService(), new BulkCopyService());

        try {
            resource.copyPeriodData("projA", "form1", new BulkCopyRequest("202603", "202606"));
            fail("Expected 401 ApiException");
        } catch (ApiException ex) {
            assertEquals(401, ex.getStatus());
        }
    }
}
