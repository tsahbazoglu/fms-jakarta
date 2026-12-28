package tr.org.tspb.web.api.v1;

import jakarta.enterprise.context.RequestScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.DefaultValue;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;
import java.util.Map;
import tr.org.tspb.web.api.ApiException;
import tr.org.tspb.web.api.v1.dto.PagedRecordsDto;
import tr.org.tspb.web.context.ApiUserContext;
import tr.org.tspb.web.service.FormDataService;

/**
 * REST API for paginated read access to dynamic FMS form records.
 */
@Path("/v1/forms/{projectKey}/{formKey}/records")
@RequestScoped
@Produces(MediaType.APPLICATION_JSON)
public class FormDataResource {

    @Inject
    private ApiUserContext userContext;

    @Inject
    private FormDataService formDataService;

    public FormDataResource() {
    }

    /** Package-private constructor for unit testing. */
    FormDataResource(ApiUserContext userContext, FormDataService formDataService) {
        this.userContext = userContext;
        this.formDataService = formDataService;
    }

    @GET
    public PagedRecordsDto listRecords(
            @PathParam("projectKey") String projectKey,
            @PathParam("formKey") String formKey,
            @QueryParam("skip") @DefaultValue("0") int skip,
            @QueryParam("limit") @DefaultValue("50") int limit) {
        requireAuthenticated();
        return formDataService.listRecords(projectKey, formKey, userContext.getRoles(), skip, limit);
    }

    @GET
    @Path("/{id}")
    public Map<String, Object> getRecordById(
            @PathParam("projectKey") String projectKey,
            @PathParam("formKey") String formKey,
            @PathParam("id") String id) {
        requireAuthenticated();
        return formDataService.getRecordById(projectKey, formKey, id, userContext.getRoles());
    }

    private void requireAuthenticated() {
        if (userContext == null || !userContext.isAuthenticated()) {
            throw ApiException.unauthorized("Kimlik doğrulama gerekli.");
        }
    }
}
