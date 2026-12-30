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
import org.bson.Document;
import tr.org.tspb.service.FieldLookupService;
import tr.org.tspb.web.api.ApiException;
import tr.org.tspb.web.api.v1.dto.FormDefinitionDto;
import tr.org.tspb.web.context.ApiUserContext;
import tr.org.tspb.web.service.FormMetadataService;

/**
 * Thin REST controller exposing dynamic dropdown / autocomplete lookup options
 * for any form field by delegating strictly to {@link FormMetadataService} and {@link FieldLookupService}.
 */
@Path("/v1/forms/{projectKey}/{formKey}/fields/{fieldKey}/options")
@RequestScoped
@Produces(MediaType.APPLICATION_JSON)
public class FieldLookupResource {

    @Inject
    private ApiUserContext userContext;

    @Inject
    private FormMetadataService formMetadataService;

    @Inject
    private FieldLookupService fieldLookupService;

    public FieldLookupResource() {
    }

    /** Package-private constructor for unit testing. */
    FieldLookupResource(
            ApiUserContext userContext,
            FormMetadataService formMetadataService,
            FieldLookupService fieldLookupService) {
        this.userContext = userContext;
        this.formMetadataService = formMetadataService;
        this.fieldLookupService = fieldLookupService;
    }

    @GET
    public List<Map<String, Object>> getFieldOptions(
            @PathParam("projectKey") String projectKey,
            @PathParam("formKey") String formKey,
            @PathParam("fieldKey") String fieldKey,
            @QueryParam("search") String search,
            @QueryParam("limit") @DefaultValue("50") int limit) {
        if (userContext == null || !userContext.isAuthenticated()) {
            throw ApiException.unauthorized("Kimlik doğrulama gerekli.");
        }
        FormDefinitionDto form = formMetadataService.getFormDefinition(projectKey, formKey, userContext.getRoles());
        Document fieldsDoc = formMetadataService.getRawFieldsDocument(projectKey, form.getFormKey());
        Document fieldDoc = (fieldsDoc != null && fieldKey != null) ? fieldsDoc.get(fieldKey, Document.class) : null;
        if (fieldDoc == null) {
            throw ApiException.notFound("field_not_found", "İstenen alan bulunamadı.");
        }
        return fieldLookupService.resolveFieldOptions(fieldDoc, form.getDb(), search, limit, userContext.getRoles());
    }
}
