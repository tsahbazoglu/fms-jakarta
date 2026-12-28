package tr.org.tspb.web.api.v1;

import static org.junit.Assert.*;

import org.junit.Test;
import tr.org.tspb.web.api.v1.dto.BrandingDto;
import tr.org.tspb.web.service.BrandingService;

public class BrandingResourceTest {

    @Test
    public void returnsBrandingFromService() {
        BrandingResource resource = new BrandingResource(new BrandingService());
        BrandingDto dto = resource.getBranding();
        assertNotNull(dto);
        assertEquals("/images/logo-large.png", dto.getLogoLarge());
    }
}
