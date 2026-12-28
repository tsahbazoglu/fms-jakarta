package tr.org.tspb.web.servlet;

import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.net.URI;

/**
 * OIDC login bridge for the React frontend ({@code fms-react}).
 * <p>
 * Because this servlet is mapped to {@code /react-login} (outside {@code /api/*}),
 * {@code DadhawkOidcFilter} automatically initiates the {@code dadhawk-auth} (8088)
 * OIDC login flow and redirects back here once authenticated with session cookies.
 * This servlet then safely redirects the browser back to the React app origin.
 */
@WebServlet(name = "ReactAuthBridgeServlet", urlPatterns = {"/react-login"})
public class ReactAuthBridgeServlet extends HttpServlet {

    private static final String DEFAULT_REACT_URL = "http://localhost:5173/";

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        String returnTo = req.getParameter("returnTo");
        String target = isSafeReturnTarget(returnTo) ? returnTo.trim() : DEFAULT_REACT_URL;
        resp.sendRedirect(target);
    }

    static boolean isSafeReturnTarget(String url) {
        if (url == null || url.isBlank()) {
            return false;
        }
        String trimmed = url.trim();
        if (trimmed.startsWith("/") && !trimmed.startsWith("//")) {
            return true;
        }
        try {
            URI uri = URI.create(trimmed);
            String scheme = uri.getScheme();
            String host = uri.getHost();
            if (scheme == null || host == null) {
                return false;
            }
            if (!"http".equalsIgnoreCase(scheme) && !"https".equalsIgnoreCase(scheme)) {
                return false;
            }
            return "localhost".equalsIgnoreCase(host) || "127.0.0.1".equals(host);
        } catch (IllegalArgumentException ex) {
            return false;
        }
    }
}
