package tr.org.tspb.web.api.v1;

import static tr.org.tspb.constants.ProjectConstants.*;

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
import tr.org.tspb.util.qualifier.KeepOpenQualifier;
import tr.org.tspb.util.tools.MongoDbUtilIntr;
import tr.org.tspb.web.api.ApiException;
import tr.org.tspb.web.api.v1.dto.FormDefinitionDto;
import tr.org.tspb.web.context.ApiUserContext;
import tr.org.tspb.web.service.FormMetadataService;

/**
 * REST API exposing dynamic dropdown / autocomplete lookup options for any form field.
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

    @Inject
    @KeepOpenQualifier
    private MongoDbUtilIntr mongoDbUtil;

    public FieldLookupResource() {
    }

    /** Package-private constructor for unit testing. */
    FieldLookupResource(
            ApiUserContext userContext,
            FormMetadataService formMetadataService,
            FieldLookupService fieldLookupService,
            MongoDbUtilIntr mongoDbUtil) {
        this.userContext = userContext;
        this.formMetadataService = formMetadataService;
        this.fieldLookupService = fieldLookupService;
        this.mongoDbUtil = mongoDbUtil;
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
        Document fieldDoc = loadFieldDocument(projectKey, form.getFormKey(), fieldKey);
        if (fieldDoc == null) {
            throw ApiException.notFound("field_not_found", "İstenen alan bulunamadı.");
        }
        return fieldLookupService.resolveFieldOptions(fieldDoc, form.getDb(), search, limit);
    }

    private Document loadFieldDocument(String projectKey, String formKey, String fieldKey) {
        if (mongoDbUtil == null || fieldKey == null || fieldKey.isBlank()) {
            return null;
        }
        Document projectDoc = mongoDbUtil.findOne(CONFIG_DB, CFG_TABLE_PROJECT, new Document(FORM_KEY, projectKey));
        if (projectDoc == null || projectDoc.get(CONFIG_COLLECTIONS) == null) {
            return null;
        }
        Document formDoc = mongoDbUtil.findOne(
                CONFIG_DB,
                projectDoc.get(CONFIG_COLLECTIONS).toString(),
                new Document(FORM_KEY, formKey));
        if (formDoc != null && formDoc.get(FORMFIELDS) instanceof Document fieldsDoc) {
            return fieldsDoc.get(fieldKey, Document.class);
        }
        return null;
    }
}
