package tr.org.tspb.web.api.v1;

import jakarta.enterprise.context.RequestScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import java.util.List;
import tr.org.tspb.web.api.ApiException;
import tr.org.tspb.web.api.v1.dto.NavigationModuleDto;
import tr.org.tspb.web.context.ApiUserContext;
import tr.org.tspb.web.service.NavigationService;

/**
 * REST API exposing the authenticated user's authorized navigation modules and forms.
 */
@Path("/v1/navigation")
@RequestScoped
@Produces(MediaType.APPLICATION_JSON)
public class NavigationResource {

    @Inject
    private ApiUserContext userContext;

    @Inject
    private NavigationService navigationService;

    public NavigationResource() {
    }

    /** Package-private constructor for unit testing. */
    NavigationResource(ApiUserContext userContext, NavigationService navigationService) {
        this.userContext = userContext;
        this.navigationService = navigationService;
    }

    @GET
    @Path("/modules")
    public List<NavigationModuleDto> listModules() {
        requireAuthenticated();
        return navigationService.getNavigationTree(userContext.getRoles());
    }

    @GET
    @Path("/modules/{moduleKey}")
    public NavigationModuleDto getModule(@PathParam("moduleKey") String moduleKey) {
        requireAuthenticated();
        return navigationService.getModule(moduleKey, userContext.getRoles());
    }

    private void requireAuthenticated() {
        if (userContext == null || !userContext.isAuthenticated()) {
            throw ApiException.unauthorized("Kimlik doğrulama gerekli.");
        }
    }
}
