package tr.org.tspb.web.api.v1;

import jakarta.enterprise.context.RequestScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import java.util.List;
import tr.org.tspb.web.api.v1.dto.SchemaValidationResultDto;
import tr.org.tspb.web.service.FormSchemaValidationService;

/**
 * REST API exposing FMS JSON Schemas and stateless schema validation.
 */
@Path("/v1/schemas")
@RequestScoped
@Produces(MediaType.APPLICATION_JSON)
public class FormSchemaResource {

    @Inject
    private FormSchemaValidationService validationService;

    public FormSchemaResource() {
    }

    /** Package-private constructor for unit testing. */
    FormSchemaResource(FormSchemaValidationService validationService) {
        this.validationService = validationService;
    }

    @GET
    public List<String> listSchemaTypes() {
        return validationService.getSupportedTypes();
    }

    @GET
    @Path("/{type}")
    public String getSchema(@PathParam("type") String type) {
        return validationService.getRawSchema(type);
    }

    @POST
    @Path("/validate/{type}")
    @Consumes(MediaType.APPLICATION_JSON)
    public SchemaValidationResultDto validate(@PathParam("type") String type, String payloadJson) {
        return validationService.validateJson(type, payloadJson);
    }
}
