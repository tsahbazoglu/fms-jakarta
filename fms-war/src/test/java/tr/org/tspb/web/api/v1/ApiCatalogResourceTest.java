package tr.org.tspb.web.api.v1;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.util.List;
import java.util.Map;
import org.junit.Test;
import tr.org.tspb.web.api.ApiException;
import tr.org.tspb.web.context.ApiUserContext;

public class ApiCatalogResourceTest {

    @Test
    public void listEndpoints_rejectsUnauthenticated() {
        ApiCatalogResource resource = new ApiCatalogResource(new ApiUserContext() {
            @Override
            public boolean isAuthenticated() {
                return false;
            }
        });
        try {
            resource.listEndpoints();
            fail("Expected 401");
        } catch (ApiException ex) {
            assertEquals(401, ex.getStatus());
        }
    }

    @Test
    public void listEndpoints_returnsRegisteredEndpoints() {
        ApiCatalogResource resource = new ApiCatalogResource(new ApiUserContext() {
            @Override
            public boolean isAuthenticated() {
                return true;
            }
        });
        Map<String, Object> catalog = resource.listEndpoints();
        assertEquals("/api", catalog.get("applicationPath"));
        List<?> endpoints = (List<?>) catalog.get("endpoints");
        assertTrue("Expected discovered endpoints", endpoints.size() > 50);
    }
}
