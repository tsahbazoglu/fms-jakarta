package tr.org.tspb.web.api.v1;

import jakarta.enterprise.context.RequestScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import java.util.Collections;
import tr.org.tspb.service.BulkCopyService;
import tr.org.tspb.web.api.ApiException;
import tr.org.tspb.web.api.v1.dto.BulkCopyRequest;
import tr.org.tspb.web.api.v1.dto.BulkCopyResponse;
import tr.org.tspb.web.api.v1.dto.FormDefinitionDto;
import tr.org.tspb.web.context.ApiUserContext;
import tr.org.tspb.web.service.FormMetadataService;

/**
 * REST API for period-to-period bulk copy of dynamic form records.
 */
@Path("/v1/forms/{projectKey}/{formKey}/bulk-copy")
@RequestScoped
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public class BulkCopyResource {

    @Inject
    private ApiUserContext userContext;

    @Inject
    private FormMetadataService formMetadataService;

    @Inject
    private BulkCopyService bulkCopyService;

    public BulkCopyResource() {
    }

    /** Package-private constructor for unit testing. */
    BulkCopyResource(
            ApiUserContext userContext,
            FormMetadataService formMetadataService,
            BulkCopyService bulkCopyService) {
        this.userContext = userContext;
        this.formMetadataService = formMetadataService;
        this.bulkCopyService = bulkCopyService;
    }

    @POST
    public BulkCopyResponse copyPeriodData(
            @PathParam("projectKey") String projectKey,
            @PathParam("formKey") String formKey,
            BulkCopyRequest request) {
        if (userContext == null || !userContext.isAuthenticated()) {
            throw ApiException.unauthorized("Kimlik doğrulama gerekli.");
        }
        if (request == null) {
            throw ApiException.badRequest("missing_body", "Kopyalama isteği boş olamaz.");
        }

        FormDefinitionDto form = formMetadataService.getFormDefinition(projectKey, formKey, userContext.getRoles());

        try {
            BulkCopyService.BulkCopyResult result = bulkCopyService.copyCollectionPeriodData(
                    form.getDb(),
                    form.getTable(),
                    request.getPeriodDb(),
                    request.getPeriodCollection(),
                    request.getLoginFkField(),
                    Collections.emptyList(),
                    request.getSourcePeriod(),
                    request.getTargetPeriod());

            String status = result.isEmptySource() ? "EMPTY" : "OK";
            String message = result.isEmptySource()
                    ? "Kaynak dönemde kopyalanacak veri bulunamadı."
                    : result.getCopiedCount() + " adet kayıt başarıyla kopyalandı.";

            return new BulkCopyResponse(
                    status,
                    form.getProjectKey(),
                    form.getFormKey(),
                    result.getTargetCollection(),
                    result.getSourcePeriod(),
                    result.getTargetPeriod(),
                    result.getCopiedCount(),
                    result.getSkippedCount(),
                    message);
        } catch (BulkCopyService.BulkCopyValidationException ex) {
            throw ApiException.badRequest(ex.getErrorCode(), ex.getMessage());
        }
    }
}
