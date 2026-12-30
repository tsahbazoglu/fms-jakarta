package tr.org.tspb.web.api.v1;

import jakarta.enterprise.context.RequestScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import java.util.LinkedHashMap;
import java.util.Map;
import tr.org.tspb.web.api.ApiException;
import tr.org.tspb.web.api.v1.dto.PivotQueryRequest;
import tr.org.tspb.web.api.v1.dto.PivotSaveRequest;
import tr.org.tspb.web.context.ApiUserContext;
import tr.org.tspb.web.service.PivotMatrixService;

/**
 * Thin REST controller delegating N-dimensional pivot matrix queries and saves
 * strictly to {@link PivotMatrixService}.
 */
@Path("/v1/forms/{projectKey}/{formKey}/pivot")
@RequestScoped
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public class PivotResource {

    @Inject
    private ApiUserContext userContext;

    @Inject
    private PivotMatrixService pivotMatrixService;

    public PivotResource() {
    }

    /** Package-private constructor for unit testing. */
    PivotResource(ApiUserContext userContext, PivotMatrixService pivotMatrixService) {
        this.userContext = userContext;
        this.pivotMatrixService = pivotMatrixService;
    }

    @POST
    @Path("/query")
    public Map<String, Object> queryMatrix(
            @PathParam("projectKey") String projectKey,
            @PathParam("formKey") String formKey,
            PivotQueryRequest request) {
        requireAuthenticated();
        Map<String, Object> zFilter = request != null ? request.getZFilter() : null;
        return pivotMatrixService.queryMatrix(
                projectKey, formKey, userContext.getRoles(), resolveMemberLookupKey(), zFilter);
    }

    @PUT
    @Path("/cells")
    public Map<String, Object> saveCells(
            @PathParam("projectKey") String projectKey,
            @PathParam("formKey") String formKey,
            PivotSaveRequest request) {
        requireAuthenticated();
        if (request == null || request.getCells() == null || request.getCells().isEmpty()) {
            throw ApiException.badRequest("empty_cells", "Kaydedilecek hücre verisi boş olamaz.");
        }
        int saved = pivotMatrixService.saveCells(
                projectKey, formKey, userContext.getRoles(), resolveMemberLookupKey(),
                userContext.getUsername(), request.getZFilter(), request.getCells());

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("status", "OK");
        body.put("savedCount", saved);
        return body;
    }

    private String resolveMemberLookupKey() {
        if (userContext.getTenant() != null && !userContext.getTenant().isBlank()) {
            return userContext.getTenant().trim();
        }
        return userContext.getUsername();
    }

    private void requireAuthenticated() {
        if (userContext == null || !userContext.isAuthenticated()) {
            throw ApiException.unauthorized("Kimlik doğrulama gerekli.");
        }
    }
}
