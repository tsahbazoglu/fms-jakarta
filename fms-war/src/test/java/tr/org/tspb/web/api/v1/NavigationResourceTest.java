package tr.org.tspb.web.api.v1;

import static org.junit.Assert.*;

import org.junit.Test;
import tr.org.tspb.web.api.ApiException;
import tr.org.tspb.web.context.ApiUserContext;
import tr.org.tspb.web.service.NavigationService;

public class NavigationResourceTest {

    @Test
    public void rejectsUnauthenticatedRequests() {
        NavigationResource resource = new NavigationResource(new ApiUserContext(), new NavigationService());

        try {
            resource.listModules();
            fail("Expected 401 ApiException");
        } catch (ApiException ex) {
            assertEquals(401, ex.getStatus());
        }

        try {
            resource.getModule("any");
            fail("Expected 401 ApiException");
        } catch (ApiException ex) {
            assertEquals(401, ex.getStatus());
        }
    }
}
