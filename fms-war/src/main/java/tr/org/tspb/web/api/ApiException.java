package tr.org.tspb.web.api;

import jakarta.ws.rs.core.Response;

/**
 * Domain/service exception carrying an HTTP status code, machine-readable error code,
 * and a user-friendly message safe to return to API clients or JSF dialogs.
 */
public class ApiException extends RuntimeException {

    private final int status;
    private final String errorCode;

    public ApiException(Response.Status status, String errorCode, String userMessage) {
        super(userMessage);
        this.status = status.getStatusCode();
        this.errorCode = errorCode;
    }

    public ApiException(Response.Status status, String errorCode, String userMessage, Throwable cause) {
        super(userMessage, cause);
        this.status = status.getStatusCode();
        this.errorCode = errorCode;
    }

    public int getStatus() {
        return status;
    }

    public String getErrorCode() {
        return errorCode;
    }

    public static ApiException badRequest(String errorCode, String userMessage) {
        return new ApiException(Response.Status.BAD_REQUEST, errorCode, userMessage);
    }

    public static ApiException unauthorized(String userMessage) {
        return new ApiException(Response.Status.UNAUTHORIZED, "unauthorized", userMessage);
    }

    public static ApiException forbidden(String userMessage) {
        return new ApiException(Response.Status.FORBIDDEN, "forbidden", userMessage);
    }

    public static ApiException notFound(String errorCode, String userMessage) {
        return new ApiException(Response.Status.NOT_FOUND, errorCode, userMessage);
    }

    public static ApiException internalError(String errorCode, String userMessage, Throwable cause) {
        return new ApiException(Response.Status.INTERNAL_SERVER_ERROR, errorCode, userMessage, cause);
    }
}
