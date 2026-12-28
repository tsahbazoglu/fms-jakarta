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
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import tr.org.tspb.service.PivotDataService;
import tr.org.tspb.web.api.ApiException;
import tr.org.tspb.web.api.v1.dto.FormDefinitionDto;
import tr.org.tspb.web.api.v1.dto.FormFieldDto;
import tr.org.tspb.web.api.v1.dto.PivotQueryRequest;
import tr.org.tspb.web.api.v1.dto.PivotSaveRequest;
import tr.org.tspb.web.context.ApiUserContext;
import tr.org.tspb.web.service.FormMetadataService;

/**
 * REST API for querying and batch-saving N-dimensional pivot matrices.
 */
@Path("/v1/forms/{projectKey}/{formKey}/pivot")
@RequestScoped
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public class PivotResource {

    @Inject
    private ApiUserContext userContext;

    @Inject
    private FormMetadataService formMetadataService;

    @Inject
    private PivotDataService pivotDataService;

    public PivotResource() {
    }

    /** Package-private constructor for unit testing. */
    PivotResource(
            ApiUserContext userContext,
            FormMetadataService formMetadataService,
            PivotDataService pivotDataService) {
        this.userContext = userContext;
        this.formMetadataService = formMetadataService;
        this.pivotDataService = pivotDataService;
    }

    @POST
    @Path("/query")
    public Map<String, Object> queryMatrix(
            @PathParam("projectKey") String projectKey,
            @PathParam("formKey") String formKey,
            PivotQueryRequest request) {
        FormDefinitionDto form = resolveAuthorizedForm(projectKey, formKey);

        List<String> xFields = new ArrayList<>();
        List<String> yFields = new ArrayList<>();
        List<String> zFields = new ArrayList<>();
        List<String> measureFields = new ArrayList<>();
        classifyAxes(form, xFields, yFields, zFields, measureFields);

        Map<String, Object> zFilter = request != null ? request.getZFilter() : null;
        return pivotDataService.queryMatrix(
                form.getDb(), form.getTable(), form.getFormKey(),
                xFields, yFields, zFields, measureFields, zFilter);
    }

    @PUT
    @Path("/cells")
    public Map<String, Object> saveCells(
            @PathParam("projectKey") String projectKey,
            @PathParam("formKey") String formKey,
            PivotSaveRequest request) {
        FormDefinitionDto form = resolveAuthorizedForm(projectKey, formKey);
        if (request == null || request.getCells() == null || request.getCells().isEmpty()) {
            throw ApiException.badRequest("empty_cells", "Kaydedilecek hücre verisi boş olamaz.");
        }

        List<String> xFields = new ArrayList<>();
        List<String> yFields = new ArrayList<>();
        List<String> zFields = new ArrayList<>();
        List<String> measureFields = new ArrayList<>();
        classifyAxes(form, xFields, yFields, zFields, measureFields);

        List<String> coords = new ArrayList<>(xFields);
        coords.addAll(yFields);

        int saved = pivotDataService.saveCells(
                form.getDb(), form.getTable(), form.getFormKey(),
                request.getZFilter(), coords, request.getCells(), userContext.getUsername());

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("status", "OK");
        body.put("savedCount", saved);
        return body;
    }

    private void classifyAxes(
            FormDefinitionDto form,
            List<String> xFields,
            List<String> yFields,
            List<String> zFields,
            List<String> measureFields) {
        if (form.getFields() == null) {
            return;
        }
        for (FormFieldDto f : form.getFields()) {
            String axis = f.getNdAxis();
            String ndType = f.getNdType();
            if ("measure".equalsIgnoreCase(ndType)) {
                measureFields.add(f.getKey());
            } else if ("x".equalsIgnoreCase(axis)) {
                xFields.add(f.getKey());
            } else if ("y".equalsIgnoreCase(axis)) {
                yFields.add(f.getKey());
            } else if ("z".equalsIgnoreCase(axis)) {
                zFields.add(f.getKey());
            }
        }
    }

    private FormDefinitionDto resolveAuthorizedForm(String projectKey, String formKey) {
        if (userContext == null || !userContext.isAuthenticated()) {
            throw ApiException.unauthorized("Kimlik doğrulama gerekli.");
        }
        FormDefinitionDto form = formMetadataService.getFormDefinition(projectKey, formKey, userContext.getRoles());
        if (form.getDb() == null || form.getDb().isBlank()
                || form.getTable() == null || form.getTable().isBlank()) {
            throw ApiException.badRequest("form_storage_unconfigured", "Form veri kaynağı tanımlı değil.");
        }
        return form;
    }
}
