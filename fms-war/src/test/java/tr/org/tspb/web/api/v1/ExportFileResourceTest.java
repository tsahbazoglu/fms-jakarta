package tr.org.tspb.web.api.v1;

import static org.junit.Assert.*;

import org.junit.Test;
import tr.org.tspb.web.api.ApiException;
import tr.org.tspb.web.context.ApiUserContext;
import tr.org.tspb.web.service.ExportFileService;

public class ExportFileResourceTest {

    @Test
    public void rejectsUnauthenticatedCalls() {
        ExportFileResource resource = new ExportFileResource(new ApiUserContext(), new ExportFileService());

        try {
            resource.listExports();
            fail("Expected 401 ApiException");
        } catch (ApiException ex) {
            assertEquals(401, ex.getStatus());
        }

        try {
            resource.deleteExport("report.xlsx");
            fail("Expected 401 ApiException");
        } catch (ApiException ex) {
            assertEquals(401, ex.getStatus());
        }
    }
}
