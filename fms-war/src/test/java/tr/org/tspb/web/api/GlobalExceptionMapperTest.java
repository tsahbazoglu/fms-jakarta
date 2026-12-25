package tr.org.tspb.web.api;

import static org.junit.Assert.*;

import org.junit.Test;

public class GlobalExceptionMapperTest {

    private final GlobalExceptionMapper mapper = new GlobalExceptionMapper();

    @Test
    public void mapsApiExceptionPreservingStatusAndUserMessage() {
        ApiException ex = ApiException.notFound("country_not_found", "Ülke kodu bulunamadı.");

        ApiErrorResponse body = mapper.buildError(ex, "v1/countries/+999");

        assertNotNull(body);
        assertEquals(404, body.getStatus());
        assertEquals("country_not_found", body.getError());
        assertEquals("Ülke kodu bulunamadı.", body.getMessage());
        assertEquals("v1/countries/+999", body.getPath());
        assertNotNull(body.getTimestamp());
    }

    @Test
    public void hidesInternalDetailsForUnexpectedExceptions() {
        RuntimeException ex = new RuntimeException("SENSITIVE_DB_CONNECTION_STRING_LEAK");

        ApiErrorResponse body = mapper.buildError(ex, "v1/account/password");

        assertNotNull(body);
        assertEquals(500, body.getStatus());
        assertEquals("internal_error", body.getError());
        assertFalse("Internal details must not leak to API responses",
                body.getMessage().contains("SENSITIVE_DB_CONNECTION_STRING_LEAK"));
    }

    @Test
    public void mapsIllegalArgumentExceptionToBadRequest() {
        ApiErrorResponse body = mapper.buildError(new IllegalArgumentException("bad input"), "v1/countries/lookup");

        assertNotNull(body);
        assertEquals(400, body.getStatus());
        assertEquals("invalid_request", body.getError());
    }
}
