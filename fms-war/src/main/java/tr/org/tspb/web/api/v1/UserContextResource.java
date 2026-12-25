package tr.org.tspb.web.api.v1;

import jakarta.enterprise.context.RequestScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import java.util.LinkedHashMap;
import java.util.Map;
import tr.org.tspb.web.api.ApiException;
import tr.org.tspb.web.context.ApiUserContext;

/**
 * Exposes the authenticated caller's resolved OIDC identity and roles.
 */
@Path("/v1/me")
@RequestScoped
@Produces(MediaType.APPLICATION_JSON)
public class UserContextResource {

    @Inject
    private ApiUserContext userContext;

    @GET
    public Map<String, Object> getCurrentUser() {
        if (!userContext.isAuthenticated()) {
            throw ApiException.unauthorized("Kimlik doğrulama gerekli.");
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("username", userContext.getUsername());
        body.put("email", userContext.getEmail());
        body.put("companyId", userContext.getCompanyId());
        body.put("tenant", userContext.getTenant());
        body.put("roles", userContext.getRoles());
        return body;
    }
}
