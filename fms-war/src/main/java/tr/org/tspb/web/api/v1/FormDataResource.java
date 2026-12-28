package tr.org.tspb.web.api.v1;

import jakarta.enterprise.context.RequestScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.DefaultValue;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import java.util.LinkedHashMap;
import java.util.Map;
import tr.org.tspb.web.api.ApiException;
import tr.org.tspb.web.api.v1.dto.PagedRecordsDto;
import tr.org.tspb.web.context.ApiUserContext;
import tr.org.tspb.web.service.FormDataService;

/**
 * REST API for full CRUD access to dynamic FMS form records.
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
        return formDataService.listRecords(
                projectKey, formKey, userContext.getRoles(), resolveMemberLookupKey(), skip, limit);
    }

    @GET
    @Path("/{id}")
    public Map<String, Object> getRecordById(
            @PathParam("projectKey") String projectKey,
            @PathParam("formKey") String formKey,
            @PathParam("id") String id) {
        requireAuthenticated();
        return formDataService.getRecordById(
                projectKey, formKey, id, userContext.getRoles(), resolveMemberLookupKey());
    }

    @POST
    @Consumes(MediaType.APPLICATION_JSON)
    public Response createRecord(
            @PathParam("projectKey") String projectKey,
            @PathParam("formKey") String formKey,
            Map<String, Object> payload) {
        requireAuthenticated();
        Map<String, Object> created = formDataService.createRecord(
                projectKey, formKey, payload, userContext.getUsername(), resolveMemberLookupKey(), userContext.getRoles());
        return Response.status(Response.Status.CREATED).entity(created).build();
    }

    @PUT
    @Path("/{id}")
    @Consumes(MediaType.APPLICATION_JSON)
    public Map<String, Object> updateRecord(
            @PathParam("projectKey") String projectKey,
            @PathParam("formKey") String formKey,
            @PathParam("id") String id,
            Map<String, Object> payload) {
        requireAuthenticated();
        return formDataService.updateRecord(
                projectKey, formKey, id, payload, userContext.getUsername(), resolveMemberLookupKey(), userContext.getRoles());
    }

    @DELETE
    @Path("/{id}")
    public Map<String, Object> deleteRecord(
            @PathParam("projectKey") String projectKey,
            @PathParam("formKey") String formKey,
            @PathParam("id") String id) {
        requireAuthenticated();
        formDataService.deleteRecord(projectKey, formKey, id, userContext.getRoles(), resolveMemberLookupKey());
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("status", "OK");
        body.put("deletedId", id);
        return body;
    }

    private String resolveMemberLookupKey() {
        if (userContext.getTenant() != null && !userContext.getTenant().isBlank()) {
            return userContext.getTenant().trim();
        }
        if (userContext.getCompanyId() != null && !userContext.getCompanyId().isBlank()) {
            return userContext.getCompanyId().trim();
        }
        return userContext.getUsername();
    }

    private void requireAuthenticated() {
        if (userContext == null || !userContext.isAuthenticated()) {
            throw ApiException.unauthorized("Kimlik doğrulama gerekli.");
        }
    }
}
