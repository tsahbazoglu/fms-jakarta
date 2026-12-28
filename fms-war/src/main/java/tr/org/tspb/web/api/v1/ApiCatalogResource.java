package tr.org.tspb.web.api.v1;

import jakarta.enterprise.context.RequestScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import tr.org.tspb.util.tools.ApiPathPrinter;
import tr.org.tspb.web.api.ApiException;
import tr.org.tspb.web.context.ApiUserContext;

/**
 * Exposes a live runtime catalog of all registered {@code /api/*} JAX-RS endpoints
 * for Phase 2 contract testing and React client discovery.
 */
@Path("/v1/catalog")
@RequestScoped
@Produces(MediaType.APPLICATION_JSON)
public class ApiCatalogResource {

    @Inject
    private ApiUserContext userContext;

    public ApiCatalogResource() {
    }

    /** Package-private constructor for unit testing. */
    ApiCatalogResource(ApiUserContext userContext) {
        this.userContext = userContext;
    }

    @GET
    public Map<String, Object> listEndpoints() {
        if (userContext == null || !userContext.isAuthenticated()) {
            throw ApiException.unauthorized("Kimlik doğrulama gerekli.");
        }
        List<ApiPathPrinter.EndpointInfo> scanned = ApiPathPrinter.scanEndpoints("/");
        List<Map<String, Object>> items = new ArrayList<>(scanned.size());
        for (ApiPathPrinter.EndpointInfo ep : scanned) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("method", ep.getHttpMethod());
            item.put("path", ep.getFullUri());
            item.put("consumes", ep.getConsumes());
            item.put("produces", ep.getProduces());
            item.put("handler", ep.getHandler());
            items.add(item);
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("applicationPath", ApiPathPrinter.detectApplicationPath());
        body.put("count", items.size());
        body.put("endpoints", items);
        return body;
    }
}
