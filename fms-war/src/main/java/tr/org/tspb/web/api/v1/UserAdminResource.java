package tr.org.tspb.web.api.v1;

import static tr.org.tspb.constants.ProjectConstants.ARCHITECT_ROLE;

import jakarta.enterprise.context.RequestScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tr.org.tspb.service.LdapUserAdminService;
import tr.org.tspb.service.LdapUserAdminService.LdapAdminException;
import tr.org.tspb.web.api.ApiException;
import tr.org.tspb.web.api.v1.dto.LdapPasswordResetRequest;
import tr.org.tspb.web.api.v1.dto.LdapRolesRequest;
import tr.org.tspb.web.api.v1.dto.LdapUserCreateRequest;
import tr.org.tspb.web.context.ApiUserContext;

/**
 * Role-guarded REST API for LDAP user and role administration.
 * <p>
 * Delegates all directory operations to {@link LdapUserAdminService}.
 * Requires an authenticated caller holding an administrative role
 * ({@code architect}, {@code admin}, {@code fmsadmin}, {@code uysadmin}, or {@code ROLE_ADMIN}).
 */
@Path("/v1/admin/users")
@RequestScoped
@Produces(MediaType.APPLICATION_JSON)
public class UserAdminResource {

    private static final Logger LOGGER = LoggerFactory.getLogger(UserAdminResource.class);

    static final Set<String> ADMIN_ROLES = Set.of(
            ARCHITECT_ROLE, "admin", "fmsadmin", "uysadmin", "ROLE_ADMIN");

    @Inject
    private ApiUserContext userContext;

    @Inject
    private LdapUserAdminService ldapUserAdminService;

    public UserAdminResource() {
    }

    /** Package-private constructor for unit testing. */
    UserAdminResource(ApiUserContext userContext, LdapUserAdminService ldapUserAdminService) {
        this.userContext = userContext;
        this.ldapUserAdminService = ldapUserAdminService;
    }

    @GET
    @Path("/roles")
    public Map<String, Object> listAllRoles() {
        requireAdmin();
        try {
            List<String> roles = ldapUserAdminService.listAllRoles();
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("roles", roles);
            body.put("count", roles.size());
            return body;
        } catch (LdapAdminException ex) {
            throw translateLdapError(ex, "Roller listelenirken bir hata oluştu.");
        }
    }

    @GET
    @Path("/{uid}")
    public Map<String, Object> getUser(@PathParam("uid") String uid) {
        requireAdmin();
        try {
            Map<String, Object> user = ldapUserAdminService.getUser(uid);
            if (user == null) {
                throw ApiException.notFound("user_not_found", "Kullanıcı bulunamadı.");
            }
            return user;
        } catch (IllegalArgumentException ex) {
            throw ApiException.badRequest("invalid_request", ex.getMessage());
        } catch (LdapAdminException ex) {
            throw translateLdapError(ex, "Kullanıcı bilgileri okunurken bir hata oluştu.");
        }
    }

    @POST
    @Consumes(MediaType.APPLICATION_JSON)
    public Map<String, Object> createUser(LdapUserCreateRequest request) {
        requireAdmin();
        if (request == null) {
            throw ApiException.badRequest("invalid_request", "İstek gövdesi boş olamaz.");
        }
        try {
            return ldapUserAdminService.createUser(
                    request.getUid(),
                    request.getFirstName(),
                    request.getLastName(),
                    request.getEmail(),
                    request.getPassword(),
                    request.getRoles());
        } catch (IllegalArgumentException ex) {
            throw ApiException.badRequest("invalid_request", ex.getMessage());
        } catch (LdapAdminException ex) {
            throw translateLdapError(ex, "Kullanıcı oluşturulurken bir hata oluştu.");
        }
    }

    @GET
    @Path("/{uid}/roles")
    public Map<String, Object> getUserRoles(@PathParam("uid") String uid) {
        requireAdmin();
        try {
            List<String> roles = ldapUserAdminService.getUserRoles(uid);
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("uid", uid);
            body.put("roles", roles);
            return body;
        } catch (IllegalArgumentException ex) {
            throw ApiException.badRequest("invalid_request", ex.getMessage());
        } catch (LdapAdminException ex) {
            throw translateLdapError(ex, "Kullanıcı rolleri okunurken bir hata oluştu.");
        }
    }

    @POST
    @Path("/{uid}/roles")
    @Consumes(MediaType.APPLICATION_JSON)
    public Map<String, Object> addUserRoles(@PathParam("uid") String uid, LdapRolesRequest request) {
        requireAdmin();
        if (request == null || request.getRoles() == null || request.getRoles().isEmpty()) {
            throw ApiException.badRequest("invalid_request", "En az bir rol belirtilmelidir.");
        }
        try {
            List<String> updated = ldapUserAdminService.addUserRoles(uid, request.getRoles());
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("uid", uid);
            body.put("roles", updated);
            return body;
        } catch (IllegalArgumentException ex) {
            throw ApiException.badRequest("invalid_request", ex.getMessage());
        } catch (LdapAdminException ex) {
            throw translateLdapError(ex, "Rol atama işlemi sırasında bir hata oluştu.");
        }
    }

    @DELETE
    @Path("/{uid}/roles/{role}")
    public Map<String, Object> removeUserRole(@PathParam("uid") String uid, @PathParam("role") String role) {
        requireAdmin();
        try {
            List<String> updated = ldapUserAdminService.removeUserRoles(uid, Collections.singletonList(role));
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("uid", uid);
            body.put("roles", updated);
            return body;
        } catch (IllegalArgumentException ex) {
            throw ApiException.badRequest("invalid_request", ex.getMessage());
        } catch (LdapAdminException ex) {
            throw translateLdapError(ex, "Rol kaldırma işlemi sırasında bir hata oluştu.");
        }
    }

    @POST
    @Path("/{uid}/reset-password")
    @Consumes(MediaType.APPLICATION_JSON)
    public Map<String, Object> resetPassword(@PathParam("uid") String uid, LdapPasswordResetRequest request) {
        requireAdmin();
        try {
            String newPassword = request != null ? request.getNewPassword() : null;
            boolean generated = ldapUserAdminService.resetUserPassword(uid, newPassword);
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("uid", uid);
            body.put("status", "UPDATED");
            body.put("passwordGenerated", generated);
            return body;
        } catch (IllegalArgumentException ex) {
            throw ApiException.badRequest("invalid_request", ex.getMessage());
        } catch (LdapAdminException ex) {
            throw translateLdapError(ex, "Şifre sıfırlama işlemi sırasında bir hata oluştu.");
        }
    }

    private void requireAdmin() {
        if (userContext == null || !userContext.isAuthenticated()) {
            throw ApiException.unauthorized("Kimlik doğrulama gerekli.");
        }
        boolean isAdmin = false;
        for (String role : ADMIN_ROLES) {
            if (userContext.hasRole(role)) {
                isAdmin = true;
                break;
            }
        }
        if (!isAdmin) {
            throw ApiException.forbidden("Bu işlem için yönetici yetkisi gereklidir.");
        }
    }

    private ApiException translateLdapError(LdapAdminException ex, String fallbackMessage) {
        String code = ex.getCode() != null ? ex.getCode() : "";
        if ("USER_NOT_FOUND".equals(code)) {
            return ApiException.notFound("user_not_found", "Kullanıcı bulunamadı.");
        }
        if ("USER_ALREADY_EXISTS".equals(code)) {
            return new ApiException(Response.Status.CONFLICT, "user_already_exists",
                    "Bu kullanıcı adı zaten kayıtlı.");
        }
        if (code.startsWith("ROLE_NOT_FOUND:")) {
            return ApiException.badRequest("role_not_found", "Belirtilen rol sistemde bulunamadı.");
        }
        LOGGER.error("LDAP administration operation failed: {}", code, ex);
        return ApiException.internalError("ldap_operation_failed", fallbackMessage, ex);
    }
}
