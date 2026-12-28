package tr.org.tspb.web.api.v1;

import jakarta.enterprise.context.RequestScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import tr.org.tspb.web.api.ApiException;
import tr.org.tspb.web.api.v1.dto.UserPreferencesDto;
import tr.org.tspb.web.api.v1.dto.UserPreferencesOptionsDto;
import tr.org.tspb.web.context.ApiUserContext;
import tr.org.tspb.web.service.UserPreferencesService;

/**
 * REST API for reading and updating the authenticated user's UI preferences.
 */
@Path("/v1/preferences")
@RequestScoped
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public class UserPreferencesResource {

    @Inject
    private ApiUserContext userContext;

    @Inject
    private UserPreferencesService preferencesService;

    public UserPreferencesResource() {
    }

    /** Package-private constructor for unit testing. */
    UserPreferencesResource(ApiUserContext userContext, UserPreferencesService preferencesService) {
        this.userContext = userContext;
        this.preferencesService = preferencesService;
    }

    @GET
    public UserPreferencesDto getPreferences() {
        if (!userContext.isAuthenticated()) {
            throw ApiException.unauthorized("Kimlik doğrulama gerekli.");
        }
        return preferencesService.getPreferences(userContext.getUsername());
    }

    @PUT
    public UserPreferencesDto updatePreferences(UserPreferencesDto request) {
        if (!userContext.isAuthenticated()) {
            throw ApiException.unauthorized("Kimlik doğrulama gerekli.");
        }
        return preferencesService.updatePreferences(userContext.getUsername(), request);
    }

    @GET
    @Path("/options")
    public UserPreferencesOptionsDto getOptions() {
        return preferencesService.getOptions();
    }
}
