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
import java.util.List;
import java.util.Map;
import org.bson.types.ObjectId;
import tr.org.tspb.service.RecordVersionService;
import tr.org.tspb.web.api.ApiException;
import tr.org.tspb.web.api.v1.dto.FormDefinitionDto;
import tr.org.tspb.web.context.ApiUserContext;
import tr.org.tspb.web.service.FormMetadataService;

/**
 * REST API exposing archived version history snapshots for dynamic form records.
 */
@Path("/v1/forms/{projectKey}/{formKey}/records/{id}/versions")
@RequestScoped
@Produces(MediaType.APPLICATION_JSON)
public class RecordVersionResource {

    @Inject
    private ApiUserContext userContext;

    @Inject
    private FormMetadataService formMetadataService;

    @Inject
    private RecordVersionService recordVersionService;

    public RecordVersionResource() {
    }

    /** Package-private constructor for unit testing. */
    RecordVersionResource(
            ApiUserContext userContext,
            FormMetadataService formMetadataService,
            RecordVersionService recordVersionService) {
        this.userContext = userContext;
        this.formMetadataService = formMetadataService;
        this.recordVersionService = recordVersionService;
    }

    @GET
    public List<Map<String, Object>> listVersions(
            @PathParam("projectKey") String projectKey,
            @PathParam("formKey") String formKey,
            @PathParam("id") String recordId,
            @QueryParam("limit") @DefaultValue("50") int limit) {
        if (recordId == null || !ObjectId.isValid(recordId.trim())) {
            throw ApiException.badRequest("invalid_record_id", "Geçersiz kayıt kimliği.");
        }
        if (userContext == null || !userContext.isAuthenticated()) {
            throw ApiException.unauthorized("Kimlik doğrulama gerekli.");
        }
        FormDefinitionDto form = formMetadataService.getFormDefinition(projectKey, formKey, userContext.getRoles());
        return recordVersionService.listVersions(
                form.getDb(),
                form.getVersionCollection(),
                new ObjectId(recordId.trim()),
                limit);
    }
}
