package tr.org.tspb.web.api.v1;

import jakarta.enterprise.context.RequestScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DefaultValue;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;
import java.io.InputStream;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import tr.org.tspb.service.BulkUploadService;
import tr.org.tspb.web.api.ApiException;
import tr.org.tspb.web.api.v1.dto.BulkUploadRequest;
import tr.org.tspb.web.api.v1.dto.BulkUploadResponse;
import tr.org.tspb.web.api.v1.dto.FormDefinitionDto;
import tr.org.tspb.web.context.ApiUserContext;
import tr.org.tspb.web.service.FormMetadataService;

/**
 * REST API for generic bulk upload (JSON and XLSX) into dynamic FMS forms.
 */
@Path("/v1/forms/{projectKey}/{formKey}/bulk-upload")
@RequestScoped
@Produces(MediaType.APPLICATION_JSON)
public class BulkUploadResource {

    public static final String XLSX_MEDIA_TYPE =
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";

    @Inject
    private ApiUserContext userContext;

    @Inject
    private FormMetadataService formMetadataService;

    @Inject
    private BulkUploadService bulkUploadService;

    public BulkUploadResource() {
    }

    /** Package-private constructor for unit testing. */
    BulkUploadResource(
            ApiUserContext userContext,
            FormMetadataService formMetadataService,
            BulkUploadService bulkUploadService) {
        this.userContext = userContext;
        this.formMetadataService = formMetadataService;
        this.bulkUploadService = bulkUploadService;
    }

    @POST
    @Consumes(MediaType.APPLICATION_JSON)
    public BulkUploadResponse uploadJson(
            @PathParam("projectKey") String projectKey,
            @PathParam("formKey") String formKey,
            BulkUploadRequest request) {
        requireAuthenticated();
        if (request == null) {
            throw ApiException.badRequest("missing_body", "Toplu yükleme isteği boş olamaz.");
        }
        FormDefinitionDto form = formMetadataService.getFormDefinition(projectKey, formKey, userContext.getRoles());
        BulkUploadService.MergeMode mode = parseMode(request.getMode());

        try {
            BulkUploadService.BulkUploadResult result = bulkUploadService.executeBulkUpload(
                    form.getDb(),
                    form.getTable(),
                    form.getFormKey(),
                    mode,
                    request.getMatchKeys(),
                    request.getRows(),
                    request.getMergeDefaults(),
                    userContext.getUsername(),
                    request.isDryRun());
            return toResponse(result);
        } catch (BulkUploadService.BulkUploadValidationException ex) {
            throw ApiException.badRequest(ex.getErrorCode(), ex.getMessage());
        }
    }

    @POST
    @Path("/xlsx")
    @Consumes({XLSX_MEDIA_TYPE, MediaType.APPLICATION_OCTET_STREAM})
    public BulkUploadResponse uploadXlsx(
            @PathParam("projectKey") String projectKey,
            @PathParam("formKey") String formKey,
            InputStream xlsxStream,
            @QueryParam("mode") @DefaultValue("UPSERT") String modeStr,
            @QueryParam("matchKeys") String matchKeysCsv,
            @QueryParam("dryRun") @DefaultValue("false") boolean dryRun) {
        requireAuthenticated();
        FormDefinitionDto form = formMetadataService.getFormDefinition(projectKey, formKey, userContext.getRoles());
        BulkUploadService.MergeMode mode = parseMode(modeStr);
        List<String> matchKeys = (matchKeysCsv == null || matchKeysCsv.isBlank())
                ? Collections.emptyList()
                : Arrays.stream(matchKeysCsv.split(",")).map(String::trim).filter(s -> !s.isEmpty()).toList();

        try {
            List<Map<String, Object>> rows = bulkUploadService.parseXlsx(xlsxStream);
            BulkUploadService.BulkUploadResult result = bulkUploadService.executeBulkUpload(
                    form.getDb(),
                    form.getTable(),
                    form.getFormKey(),
                    mode,
                    matchKeys,
                    rows,
                    null,
                    userContext.getUsername(),
                    dryRun);
            return toResponse(result);
        } catch (BulkUploadService.BulkUploadValidationException ex) {
            throw ApiException.badRequest(ex.getErrorCode(), ex.getMessage());
        }
    }

    private BulkUploadResponse toResponse(BulkUploadService.BulkUploadResult result) {
        String status = result.isDryRun() ? "PREVIEW" : "OK";
        return new BulkUploadResponse(status, result.getMode(), result.isDryRun(), result.getProcessedCount(), result.getPreviewRows());
    }

    private BulkUploadService.MergeMode parseMode(String rawMode) {
        if (rawMode == null || rawMode.isBlank()) {
            return BulkUploadService.MergeMode.UPSERT;
        }
        try {
            return BulkUploadService.MergeMode.valueOf(rawMode.trim().toUpperCase());
        } catch (IllegalArgumentException ex) {
            throw ApiException.badRequest("invalid_mode", "Geçersiz birleştirme modu. (INSERT, UPDATE, UPSERT)");
        }
    }

    private void requireAuthenticated() {
        if (userContext == null || !userContext.isAuthenticated()) {
            throw ApiException.unauthorized("Kimlik doğrulama gerekli.");
        }
    }
}
