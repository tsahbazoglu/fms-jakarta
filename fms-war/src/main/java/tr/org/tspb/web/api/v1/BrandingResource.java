package tr.org.tspb.web.api.v1;

import jakarta.enterprise.context.RequestScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import tr.org.tspb.web.api.v1.dto.BrandingDto;
import tr.org.tspb.web.service.BrandingService;

/**
 * REST API exposing public application branding (title, logos, copyright, esign mode).
 */
@Path("/v1/branding")
@RequestScoped
@Produces(MediaType.APPLICATION_JSON)
public class BrandingResource {

    @Inject
    private BrandingService brandingService;

    public BrandingResource() {
    }

    /** Package-private constructor for unit testing. */
    BrandingResource(BrandingService brandingService) {
        this.brandingService = brandingService;
    }

    @GET
    public BrandingDto getBranding() {
        return brandingService.getBranding();
    }
}
