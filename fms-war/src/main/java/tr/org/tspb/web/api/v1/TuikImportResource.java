package tr.org.tspb.web.api.v1;

import jakarta.enterprise.context.RequestScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DefaultValue;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;
import java.io.InputStream;
import java.util.List;
import tr.org.tspb.datamodel.custom.TuikData;
import tr.org.tspb.web.api.ApiException;
import tr.org.tspb.web.api.v1.dto.TuikImportRequest;
import tr.org.tspb.web.api.v1.dto.TuikImportResultDto;
import tr.org.tspb.web.context.ApiUserContext;
import tr.org.tspb.web.service.TuikImportService;

/**
 * REST API for {@code imimTuik} batch imports (JSON and raw XLSX).
 */
@Path("/v1/imports/imim-tuik")
@RequestScoped
@Produces(MediaType.APPLICATION_JSON)
public class TuikImportResource {

    public static final String XLSX_MEDIA_TYPE =
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";

    @Inject
    private ApiUserContext userContext;

    @Inject
    private TuikImportService importService;

    public TuikImportResource() {
    }

    /** Package-private constructor for unit testing. */
    TuikImportResource(ApiUserContext userContext, TuikImportService importService) {
        this.userContext = userContext;
        this.importService = importService;
    }

    @POST
    @Consumes(MediaType.APPLICATION_JSON)
    public TuikImportResultDto importJson(TuikImportRequest request) {
        requireAuthenticated();
        if (request == null) {
            throw ApiException.badRequest("missing_body", "İçe aktarma isteği boş olamaz.");
        }
        List<TuikData> records = importService.fromRowDtos(request.getRows());
        return importService.importRecords(
                request.getDb(),
                request.getTable(),
                request.getFormKey(),
                records,
                request.isDryRun());
    }

    @POST
    @Path("/xlsx")
    @Consumes({XLSX_MEDIA_TYPE, MediaType.APPLICATION_OCTET_STREAM})
    public TuikImportResultDto importXlsx(
            InputStream xlsxStream,
            @QueryParam("db") String db,
            @QueryParam("table") String table,
            @QueryParam("formKey") @DefaultValue(TuikImportService.IMIM_TUIK_FORM_KEY) String formKey,
            @QueryParam("dryRun") @DefaultValue("false") boolean dryRun) {
        requireAuthenticated();
        List<TuikData> records = importService.parseXlsx(xlsxStream);
        return importService.importRecords(db, table, formKey, records, dryRun);
    }

    private void requireAuthenticated() {
        if (userContext == null || !userContext.isAuthenticated()) {
            throw ApiException.unauthorized("Kimlik doğrulama gerekli.");
        }
    }
}
