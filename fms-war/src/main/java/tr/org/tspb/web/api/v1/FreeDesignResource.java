package tr.org.tspb.web.api.v1;

import jakarta.enterprise.context.RequestScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.DefaultValue;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;
import java.util.LinkedHashMap;
import java.util.Map;
import tr.org.tspb.web.api.ApiException;
import tr.org.tspb.web.api.v1.dto.FreeFormRecordDto;
import tr.org.tspb.web.api.v1.dto.PagedRecordsDto;
import tr.org.tspb.web.context.ApiUserContext;
import tr.org.tspb.web.service.FreeDesignService;

/**
 * REST API for free-designer records ({@code common} + {@code license}) and attachments.
 */
@Path("/v1/free-forms/{projectKey}/{formKey}/records")
@RequestScoped
@Produces(MediaType.APPLICATION_JSON)
public class FreeDesignResource {

    @Inject
    private ApiUserContext userContext;

    @Inject
    private FreeDesignService freeDesignService;

    public FreeDesignResource() {
    }

    /** Package-private constructor for unit testing. */
    FreeDesignResource(ApiUserContext userContext, FreeDesignService freeDesignService) {
        this.userContext = userContext;
        this.freeDesignService = freeDesignService;
    }

    @GET
    public PagedRecordsDto listCommonRecords(
            @PathParam("projectKey") String projectKey,
            @PathParam("formKey") String formKey,
            @QueryParam("skip") @DefaultValue("0") int skip,
            @QueryParam("limit") @DefaultValue("50") int limit) {
        requireAuthenticated();
        return freeDesignService.listCommonRecords(projectKey, formKey, userContext.getRoles(), skip, limit);
    }

    @GET
    @Path("/current")
    public FreeFormRecordDto getCurrentUserRecord(
            @PathParam("projectKey") String projectKey,
            @PathParam("formKey") String formKey) {
        requireAuthenticated();
        return freeDesignService.getCurrentUserRecord(
                projectKey, formKey, userContext.getRoles(), resolveMemberLookupKey());
    }

    @PUT
    @Path("/current")
    @Consumes(MediaType.APPLICATION_JSON)
    public FreeFormRecordDto saveCurrentUserRecord(
            @PathParam("projectKey") String projectKey,
            @PathParam("formKey") String formKey,
            FreeFormRecordDto payload) {
        requireAuthenticated();
        return freeDesignService.saveCurrentUserRecord(
                projectKey, formKey, userContext.getRoles(), resolveMemberLookupKey(),
                userContext.getUsername(), payload);
    }

    @GET
    @Path("/{id}")
    public FreeFormRecordDto getRecordWithLicenses(
            @PathParam("projectKey") String projectKey,
            @PathParam("formKey") String formKey,
            @PathParam("id") String id) {
        requireAuthenticated();
        return freeDesignService.getRecordWithLicenses(projectKey, formKey, id, userContext.getRoles());
    }

    @DELETE
    @Path("/{id}/attachments/{fileId}")
    public Map<String, Object> deleteAttachment(
            @PathParam("projectKey") String projectKey,
            @PathParam("formKey") String formKey,
            @PathParam("id") String id,
            @PathParam("fileId") String fileId) {
        requireAuthenticated();
        // Verify caller has access to the parent record before deleting attachment
        freeDesignService.getRecordWithLicenses(projectKey, formKey, id, userContext.getRoles());
        freeDesignService.deleteAttachment(fileId);
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("status", "OK");
        body.put("deletedFileId", fileId);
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
