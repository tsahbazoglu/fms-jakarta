package tr.org.tspb.web.api.v1;

import jakarta.enterprise.context.RequestScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.UriInfo;
import java.util.Map;
import tr.org.tspb.web.service.OpenApiService;

/**
 * Exposes the live OpenAPI 3.0.3 JSON specification for all {@code /api/v1/*} endpoints.
 * Consumed by Swagger UI, Postman/Insomnia, and Phase 3 React/TypeScript client generators.
 */
@Path("/v1/openapi.json")
@RequestScoped
@Produces(MediaType.APPLICATION_JSON)
public class OpenApiResource {

    @Inject
    private OpenApiService openApiService;

    @Context
    private UriInfo uriInfo;

    public OpenApiResource() {
    }

    /** Package-private constructor for unit testing. */
    OpenApiResource(OpenApiService openApiService) {
        this.openApiService = openApiService;
    }

    @GET
    public Map<String, Object> getOpenApiSpec() {
        String serverUrl = "/";
        if (uriInfo != null && uriInfo.getBaseUri() != null) {
            String base = uriInfo.getBaseUri().toString();
            int apiIdx = base.indexOf("/api");
            serverUrl = apiIdx > 0 ? base.substring(0, apiIdx) : base;
        }
        return openApiService.generateSpec(serverUrl);
    }
}
