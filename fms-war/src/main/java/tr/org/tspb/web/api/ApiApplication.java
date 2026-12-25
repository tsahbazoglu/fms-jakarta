package tr.org.tspb.web.api;

import jakarta.ws.rs.ApplicationPath;
import jakarta.ws.rs.core.Application;

/**
 * Jakarta REST (JAX-RS) bootstrap for the web module.
 * All REST endpoints are mounted under {@code /api/*}.
 */
@ApplicationPath("/api")
public class ApiApplication extends Application {
}
