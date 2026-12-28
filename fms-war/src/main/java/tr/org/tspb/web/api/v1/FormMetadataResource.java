package tr.org.tspb.web.api.v1;

import jakarta.enterprise.context.RequestScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import tr.org.tspb.web.api.ApiException;
import tr.org.tspb.web.api.v1.dto.FormDefinitionDto;
import tr.org.tspb.web.context.ApiUserContext;
import tr.org.tspb.web.service.FormMetadataService;

/**
 * REST API exposing dynamic FMS form definitions and field schemas.
 */
@Path("/v1/forms")
@RequestScoped
@Produces(MediaType.APPLICATION_JSON)
public class FormMetadataResource {

    @Inject
    private ApiUserContext userContext;

    @Inject
    private FormMetadataService formMetadataService;

    public FormMetadataResource() {
    }

    /** Package-private constructor for unit testing. */
    FormMetadataResource(ApiUserContext userContext, FormMetadataService formMetadataService) {
        this.userContext = userContext;
        this.formMetadataService = formMetadataService;
    }

    @GET
    @Path("/{projectKey}/{formKey}")
    public FormDefinitionDto getFormDefinition(
            @PathParam("projectKey") String projectKey,
            @PathParam("formKey") String formKey) {
        if (userContext == null || !userContext.isAuthenticated()) {
            throw ApiException.unauthorized("Kimlik doğrulama gerekli.");
        }
        return formMetadataService.getFormDefinition(projectKey, formKey, userContext.getRoles());
    }
}
