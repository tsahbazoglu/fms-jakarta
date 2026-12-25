package tr.org.tspb.web.api.v1;

import jakarta.enterprise.context.RequestScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import java.util.LinkedHashMap;
import java.util.Map;
import tr.org.tspb.web.api.ApiException;
import tr.org.tspb.web.api.v1.dto.UpdatePasswordRequest;
import tr.org.tspb.web.context.ApiUserContext;
import tr.org.tspb.web.service.PasswordService;

/**
 * REST API endpoint for updating the authenticated user's password.
 */
@Path("/v1/account/password")
@RequestScoped
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public class PasswordResource {

    @Inject
    private ApiUserContext userContext;

    @Inject
    private PasswordService passwordService;

    public PasswordResource() {
    }

    /** Package-private constructor for unit testing. */
    PasswordResource(ApiUserContext userContext, PasswordService passwordService) {
        this.userContext = userContext;
        this.passwordService = passwordService;
    }

    @PUT
    public Map<String, Object> updatePassword(UpdatePasswordRequest request) {
        if (!userContext.isAuthenticated()) {
            throw ApiException.unauthorized("Kimlik doğrulama gerekli.");
        }
        if (request == null || request.getNewPassword() == null || request.getNewPassword().isBlank()) {
            throw ApiException.badRequest("invalid_password", "Yeni şifre boş olamaz.");
        }

        passwordService.updatePassword(userContext.getUsername(), request.getNewPassword());

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("status", "OK");
        body.put("message", "Şifreniz başarıyla güncellendi.");
        return body;
    }
}
