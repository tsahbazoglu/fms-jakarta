package tr.org.tspb.web.api.v1;

import static org.junit.Assert.*;

import java.util.Map;
import org.junit.Test;
import tr.org.tspb.service.MasakRiskService;
import tr.org.tspb.web.api.ApiException;
import tr.org.tspb.web.context.ApiUserContext;

public class MasakResourceTest {

    @Test
    public void exposesPublicCatalogAndProtectsMemberEndpoints() {
        MasakResource resource = new MasakResource(new ApiUserContext(), new MasakRiskService());

        Map<String, Object> catalog = resource.getCatalog();
        assertEquals(27, catalog.get("totalRequired"));
        assertNotNull(catalog.get("risks"));
        assertNotNull(catalog.get("measures"));

        try {
            resource.listMemberRisks();
            fail("Expected 401 ApiException");
        } catch (ApiException ex) {
            assertEquals(401, ex.getStatus());
        }

        try {
            resource.saveRisk("1.1", Map.of("score", 3));
            fail("Expected 401 ApiException");
        } catch (ApiException ex) {
            assertEquals(401, ex.getStatus());
        }
    }
}
