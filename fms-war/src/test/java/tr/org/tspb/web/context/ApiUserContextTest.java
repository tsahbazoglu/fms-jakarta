package tr.org.tspb.web.context;

import static org.junit.Assert.*;

import com.dadhawk.security.oidc.DadhawkOidcFilter;
import com.dadhawk.security.oidc.OidcTokenClaims;
import jakarta.servlet.http.HttpServletRequest;
import java.lang.reflect.Proxy;
import java.security.Principal;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.Test;

public class ApiUserContextTest {

    @Test
    public void resolvesIdentityFromOidcWrappedRequestWithoutCreatingSession() {
        OidcTokenClaims claims = new OidcTokenClaims();
        claims.setPreferredUsername("telman");
        claims.setEmail("telman@example.com");
        claims.setCompanyId("COMP-1");
        claims.setTenant("tspb");
        claims.setRoles(List.of("ADMIN", "USER"));

        AtomicBoolean sessionCreated = new AtomicBoolean(false);
        Principal principal = () -> "telman";

        HttpServletRequest req = (HttpServletRequest) Proxy.newProxyInstance(
                HttpServletRequest.class.getClassLoader(),
                new Class<?>[]{HttpServletRequest.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "getUserPrincipal" -> principal;
                    case "getRemoteUser" -> "telman";
                    case "isUserInRole" -> "ADMIN".equals(args[0]);
                    case "getAttribute" -> DadhawkOidcFilter.SESSION_ATTR_CLAIMS.equals(args[0]) ? claims : null;
                    case "getSession" -> {
                        if (args == null || args.length == 0 || Boolean.TRUE.equals(args[0])) {
                            sessionCreated.set(true);
                        }
                        yield null;
                    }
                    default -> null;
                });

        ApiUserContext ctx = new ApiUserContext(req);

        assertTrue(ctx.isAuthenticated());
        assertEquals("telman", ctx.getUsername());
        assertEquals("telman@example.com", ctx.getEmail());
        assertEquals("COMP-1", ctx.getCompanyId());
        assertEquals("tspb", ctx.getTenant());
        assertTrue(ctx.hasRole("ADMIN"));
        assertTrue(ctx.hasRole("USER"));
        assertFalse(ctx.hasRole("OTHER"));
        assertFalse("Stateless API calls must not force HTTP session creation", sessionCreated.get());
    }

    @Test
    public void handlesUnauthenticatedRequestGracefully() {
        ApiUserContext ctx = new ApiUserContext(null);
        assertFalse(ctx.isAuthenticated());
        assertNull(ctx.getUsername());
        assertTrue(ctx.getRoles().isEmpty());
        assertFalse(ctx.hasRole("ADMIN"));
    }
}
