package tr.org.tspb.web.api.v1;

import static org.junit.Assert.*;

import org.junit.Test;
import tr.org.tspb.service.PivotDataService;
import tr.org.tspb.web.api.ApiException;
import tr.org.tspb.web.api.v1.dto.PivotQueryRequest;
import tr.org.tspb.web.api.v1.dto.PivotSaveRequest;
import tr.org.tspb.web.context.ApiUserContext;
import tr.org.tspb.web.service.FormMetadataService;

public class PivotResourceTest {

    @Test
    public void rejectsUnauthenticatedCalls() {
        PivotResource resource = new PivotResource(
                new ApiUserContext(), new FormMetadataService(), new PivotDataService());

        try {
            resource.queryMatrix("projA", "pivot1", new PivotQueryRequest());
            fail("Expected 401 ApiException");
        } catch (ApiException ex) {
            assertEquals(401, ex.getStatus());
        }

        try {
            resource.saveCells("projA", "pivot1", new PivotSaveRequest());
            fail("Expected 401 ApiException");
        } catch (ApiException ex) {
            assertEquals(401, ex.getStatus());
        }
    }
}
