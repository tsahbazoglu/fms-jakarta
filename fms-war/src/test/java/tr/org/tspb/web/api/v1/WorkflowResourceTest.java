package tr.org.tspb.web.api.v1;

import static org.junit.Assert.*;

import org.junit.Test;
import tr.org.tspb.service.WorkflowService;
import tr.org.tspb.web.api.ApiException;
import tr.org.tspb.web.api.v1.dto.WorkflowTransitionRequest;
import tr.org.tspb.web.context.ApiUserContext;
import tr.org.tspb.web.service.FormMetadataService;

public class WorkflowResourceTest {

    @Test
    public void rejectsUnauthenticatedAndInvalidIdCalls() {
        WorkflowResource resource = new WorkflowResource(
                new ApiUserContext(), new FormMetadataService(), new WorkflowService());
        String validId = "507f1f77bcf86cd799439011";

        try {
            resource.getWorkflowState("projA", "form1", "bad-id");
            fail("Expected 400 ApiException");
        } catch (ApiException ex) {
            assertEquals(400, ex.getStatus());
        }

        try {
            resource.getWorkflowState("projA", "form1", validId);
            fail("Expected 401 ApiException");
        } catch (ApiException ex) {
            assertEquals(401, ex.getStatus());
        }

        try {
            resource.getWorkflowHistory("projA", "form1", validId);
            fail("Expected 401 ApiException");
        } catch (ApiException ex) {
            assertEquals(401, ex.getStatus());
        }

        try {
            resource.transition("projA", "form1", validId, new WorkflowTransitionRequest("APPROVED", "APPROVE", null));
            fail("Expected 401 ApiException");
        } catch (ApiException ex) {
            assertEquals(401, ex.getStatus());
        }
    }
}
