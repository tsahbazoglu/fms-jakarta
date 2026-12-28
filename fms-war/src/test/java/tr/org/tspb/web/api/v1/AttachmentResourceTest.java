package tr.org.tspb.web.api.v1;

import static org.junit.Assert.*;

import org.junit.Test;
import tr.org.tspb.service.AttachmentService;
import tr.org.tspb.web.api.ApiException;
import tr.org.tspb.web.context.ApiUserContext;
import tr.org.tspb.web.service.FormMetadataService;

public class AttachmentResourceTest {

    @Test
    public void rejectsUnauthenticatedAndInvalidIdCalls() {
        AttachmentResource resource = new AttachmentResource(
                new ApiUserContext(), new FormMetadataService(), new AttachmentService());
        String validId = "507f1f77bcf86cd799439011";

        try {
            resource.listAttachments("projA", "form1", "bad-id");
            fail("Expected 400 ApiException");
        } catch (ApiException ex) {
            assertEquals(400, ex.getStatus());
        }

        try {
            resource.listAttachments("projA", "form1", validId);
            fail("Expected 401 ApiException");
        } catch (ApiException ex) {
            assertEquals(401, ex.getStatus());
        }

        try {
            resource.deleteAttachment("projA", "form1", validId, validId);
            fail("Expected 401 ApiException");
        } catch (ApiException ex) {
            assertEquals(401, ex.getStatus());
        }
    }
}
