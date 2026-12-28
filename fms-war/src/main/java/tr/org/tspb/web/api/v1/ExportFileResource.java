package tr.org.tspb.web.api.v1;

import jakarta.enterprise.context.RequestScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import tr.org.tspb.web.api.ApiException;
import tr.org.tspb.web.api.v1.dto.ExportFileDto;
import tr.org.tspb.web.context.ApiUserContext;
import tr.org.tspb.web.service.ExportFileService;

/**
 * REST API for listing and deleting exported FMS files.
 */
@Path("/v1/exports")
@RequestScoped
@Produces(MediaType.APPLICATION_JSON)
public class ExportFileResource {

    @Inject
    private ApiUserContext userContext;

    @Inject
    private ExportFileService exportFileService;

    public ExportFileResource() {
    }

    /** Package-private constructor for unit testing. */
    ExportFileResource(ApiUserContext userContext, ExportFileService exportFileService) {
        this.userContext = userContext;
        this.exportFileService = exportFileService;
    }

    @GET
    public List<ExportFileDto> listExports() {
        requireAuthenticated();
        return exportFileService.listExportFiles();
    }

    @DELETE
    @Path("/{fileName}")
    public Map<String, Object> deleteExport(@PathParam("fileName") String fileName) {
        requireAuthenticated();
        exportFileService.deleteExportFile(fileName);
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("status", "OK");
        body.put("deletedFile", fileName);
        return body;
    }

    private void requireAuthenticated() {
        if (userContext == null || !userContext.isAuthenticated()) {
            throw ApiException.unauthorized("Kimlik doğrulama gerekli.");
        }
    }
}
