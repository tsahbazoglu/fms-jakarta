package tr.org.tspb.web.api.v1;

import static org.junit.Assert.*;

import org.junit.Test;
import tr.org.tspb.web.api.ApiException;
import tr.org.tspb.web.api.v1.dto.TuikImportRequest;
import tr.org.tspb.web.context.ApiUserContext;
import tr.org.tspb.web.service.TuikImportService;

public class TuikImportResourceTest {

    @Test
    public void rejectsUnauthenticatedRequests() {
        TuikImportResource resource = new TuikImportResource(new ApiUserContext(), new TuikImportService());

        try {
            resource.importJson(new TuikImportRequest());
            fail("Expected 401 ApiException");
        } catch (ApiException ex) {
            assertEquals(401, ex.getStatus());
        }

        try {
            resource.importXlsx(null, "uysdb", "tuik", "imimTuik", true);
            fail("Expected 401 ApiException");
        } catch (ApiException ex) {
            assertEquals(401, ex.getStatus());
        }
    }
}
