package tr.org.tspb.web.context;

import com.dadhawk.security.oidc.DadhawkOidcFilter;
import com.dadhawk.security.oidc.OidcTokenClaims;
import jakarta.enterprise.context.RequestScoped;
import jakarta.inject.Inject;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import java.security.Principal;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * JSF-free, request-scoped user identity abstraction shared by both
 * JAX-RS resources and JSF managed beans.
 * <p>
 * Resolves identity from the {@link HttpServletRequest} wrapped by
 * {@link DadhawkOidcFilter} (supporting both stateless Bearer JWT requests
 * and browser session requests without forcing session creation).
 */
@RequestScoped
public class ApiUserContext {

    @Inject
    private HttpServletRequest request;

    public ApiUserContext() {
    }

    /** Package-private constructor for unit testing. */
    ApiUserContext(HttpServletRequest request) {
        this.request = request;
    }

    public boolean isAuthenticated() {
        String username = getUsername();
        return username != null && !username.isBlank();
    }

    public String getUsername() {
        if (request == null) {
            return null;
        }
        Principal principal = request.getUserPrincipal();
        if (principal != null && principal.getName() != null && !principal.getName().isBlank()) {
            return principal.getName();
        }
        String remoteUser = request.getRemoteUser();
        if (remoteUser != null && !remoteUser.isBlank()) {
            return remoteUser;
        }
        OidcTokenClaims claims = getOidcClaims();
        if (claims != null && claims.getUsername() != null && !claims.getUsername().isBlank()) {
            return claims.getUsername();
        }
        HttpSession session = request.getSession(false);
        if (session != null) {
            Object loggedUser = session.getAttribute(DadhawkOidcFilter.LOGGED_USER);
            if (loggedUser instanceof String s && !s.isBlank()) {
                return s;
            }
        }
        return null;
    }

    public String getEmail() {
        OidcTokenClaims claims = getOidcClaims();
        return claims != null ? claims.getEmail() : null;
    }

    public String getCompanyId() {
        OidcTokenClaims claims = getOidcClaims();
        return claims != null ? claims.getCompanyId() : null;
    }

    public String getTenant() {
        OidcTokenClaims claims = getOidcClaims();
        return claims != null ? claims.getTenant() : null;
    }

    public Set<String> getRoles() {
        Set<String> roles = new LinkedHashSet<>();
        OidcTokenClaims claims = getOidcClaims();
        if (claims != null && claims.getAllRolesAndGroups() != null) {
            roles.addAll(claims.getAllRolesAndGroups());
        }
        if (request != null) {
            HttpSession session = request.getSession(false);
            if (session != null) {
                Object attr = session.getAttribute(DadhawkOidcFilter.LOGGED_USER_ROLES);
                if (attr instanceof Collection<?> col) {
                    for (Object item : col) {
                        if (item != null) {
                            roles.add(item.toString());
                        }
                    }
                }
            }
        }
        return Collections.unmodifiableSet(roles);
    }

    public boolean hasRole(String role) {
        if (role == null || role.isBlank()) {
            return false;
        }
        if (request != null && request.isUserInRole(role)) {
            return true;
        }
        return getRoles().contains(role);
    }

    private OidcTokenClaims getOidcClaims() {
        if (request == null) {
            return null;
        }
        Object reqClaims = request.getAttribute(DadhawkOidcFilter.SESSION_ATTR_CLAIMS);
        if (reqClaims instanceof OidcTokenClaims claims) {
            return claims;
        }
        HttpSession session = request.getSession(false);
        if (session != null) {
            Object sessClaims = session.getAttribute(DadhawkOidcFilter.SESSION_ATTR_CLAIMS);
            if (sessClaims instanceof OidcTokenClaims claims) {
                return claims;
            }
        }
        return null;
    }
}
