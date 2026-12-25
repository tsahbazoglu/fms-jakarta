package tr.org.tspb.web.api;

import jakarta.ws.rs.WebApplicationException;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.UriInfo;
import jakarta.ws.rs.ext.ExceptionMapper;
import jakarta.ws.rs.ext.Provider;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Global JAX-RS exception mapper that logs full diagnostics server-side
 * and returns a sanitized, user-friendly JSON error response to the client.
 */
@Provider
public class GlobalExceptionMapper implements ExceptionMapper<Throwable> {

    private static final Logger LOGGER = LoggerFactory.getLogger(GlobalExceptionMapper.class);

    private static final String DEFAULT_INTERNAL_MESSAGE = "İşlem sırasında bir hata oluştu.";
    private static final String DEFAULT_BAD_REQUEST_MESSAGE = "Geçersiz istek parametreleri.";

    @Context
    private UriInfo uriInfo;

    @Override
    public Response toResponse(Throwable exception) {
        String path = uriInfo != null ? uriInfo.getPath() : "";
        ApiErrorResponse body = buildError(exception, path);
        return Response.status(body.getStatus())
                .type(MediaType.APPLICATION_JSON_TYPE)
                .entity(body)
                .build();
    }

    /** Package-private for unit testing without requiring a JAX-RS RuntimeDelegate. */
    ApiErrorResponse buildError(Throwable exception, String path) {
        if (exception instanceof ApiException apiEx) {
            if (apiEx.getStatus() >= 500) {
                LOGGER.error("API error [{}] on path [{}]: {}", apiEx.getErrorCode(), path, apiEx.getMessage(), apiEx);
            } else {
                LOGGER.warn("API client error [{}] ({}) on path [{}]: {}",
                        apiEx.getErrorCode(), apiEx.getStatus(), path, apiEx.getMessage());
            }
            return new ApiErrorResponse(apiEx.getStatus(), apiEx.getErrorCode(), apiEx.getMessage(), path);
        }

        if (exception instanceof WebApplicationException webEx) {
            int status = webEx.getResponse() != null
                    ? webEx.getResponse().getStatus()
                    : Response.Status.INTERNAL_SERVER_ERROR.getStatusCode();
            if (status >= 500) {
                LOGGER.error("WebApplicationException ({}) on path [{}]", status, path, webEx);
                return new ApiErrorResponse(status, "internal_error", DEFAULT_INTERNAL_MESSAGE, path);
            }
            LOGGER.warn("WebApplicationException ({}) on path [{}]: {}", status, path, webEx.getMessage());
            String code = status == 404 ? "not_found"
                    : status == 401 ? "unauthorized"
                    : status == 403 ? "forbidden"
                    : status == 405 ? "method_not_allowed"
                    : "bad_request";
            String userMsg = status == 404 ? "İstenen kaynak bulunamadı."
                    : status == 401 ? "Kimlik doğrulama gerekli."
                    : status == 403 ? "Bu işlem için yetkiniz bulunmamaktadır."
                    : DEFAULT_BAD_REQUEST_MESSAGE;
            return new ApiErrorResponse(status, code, userMsg, path);
        }

        if (exception instanceof IllegalArgumentException illegalArg) {
            LOGGER.warn("Invalid argument on path [{}]: {}", path, illegalArg.getMessage());
            return new ApiErrorResponse(
                    Response.Status.BAD_REQUEST.getStatusCode(),
                    "invalid_request",
                    DEFAULT_BAD_REQUEST_MESSAGE,
                    path);
        }

        LOGGER.error("Unhandled exception on path [{}]", path, exception);
        return new ApiErrorResponse(
                Response.Status.INTERNAL_SERVER_ERROR.getStatusCode(),
                "internal_error",
                DEFAULT_INTERNAL_MESSAGE,
                path);
    }
}
