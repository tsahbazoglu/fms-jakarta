package tr.org.tspb.web.api.v1;

import static org.junit.Assert.*;

import org.junit.Test;
import tr.org.tspb.service.EmailNotificationService;
import tr.org.tspb.web.api.ApiException;
import tr.org.tspb.web.api.v1.dto.EmailPreviewRequest;
import tr.org.tspb.web.api.v1.dto.EmailSendRequest;
import tr.org.tspb.web.context.ApiUserContext;
import tr.org.tspb.web.service.FormMetadataService;

public class EmailNotificationResourceTest {

    @Test
    public void rejectsUnauthenticatedCalls() {
        EmailNotificationResource resource = new EmailNotificationResource(
                new ApiUserContext(), new FormMetadataService(), new EmailNotificationService(), null);

        try {
            resource.listEmailTypes("projA", "form1");
            fail("Expected 401 ApiException");
        } catch (ApiException ex) {
            assertEquals(401, ex.getStatus());
        }

        try {
            resource.previewEmail("projA", "form1", new EmailPreviewRequest());
            fail("Expected 401 ApiException");
        } catch (ApiException ex) {
            assertEquals(401, ex.getStatus());
        }

        try {
            resource.sendEmail("projA", "form1", new EmailSendRequest("a@b.com", "s", "c"));
            fail("Expected 401 ApiException");
        } catch (ApiException ex) {
            assertEquals(401, ex.getStatus());
        }
    }
}
