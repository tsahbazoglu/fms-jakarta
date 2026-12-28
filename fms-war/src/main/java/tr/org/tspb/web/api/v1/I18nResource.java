package tr.org.tspb.web.api.v1;

import jakarta.enterprise.context.RequestScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.HeaderParam;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import tr.org.tspb.web.service.I18nService;

/**
 * REST API exposing localized UI labels and messages from the web module's resource bundles.
 */
@Path("/v1/i18n")
@RequestScoped
@Produces(MediaType.APPLICATION_JSON)
public class I18nResource {

    @Inject
    private I18nService i18nService;

    public I18nResource() {
    }

    /** Package-private constructor for unit testing. */
    I18nResource(I18nService i18nService) {
        this.i18nService = i18nService;
    }

    @GET
    @Path("/locales")
    public List<String> getSupportedLocales() {
        return i18nService.getSupportedLocales();
    }

    @GET
    @Path("/labels")
    public Map<String, Object> getLabels(
            @QueryParam("locale") String locale,
            @HeaderParam("Accept-Language") String acceptLanguage) {
        String effective = pickLocale(locale, acceptLanguage);
        Locale resolved = i18nService.resolveLocale(effective);
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("locale", resolved.toLanguageTag());
        body.put("entries", i18nService.getLabels(effective));
        return body;
    }

    @GET
    @Path("/labels/{key}")
    public Map<String, String> getLabel(
            @PathParam("key") String key,
            @QueryParam("locale") String locale,
            @HeaderParam("Accept-Language") String acceptLanguage) {
        String effective = pickLocale(locale, acceptLanguage);
        Map<String, String> body = new LinkedHashMap<>();
        body.put("key", key);
        body.put("value", i18nService.getLabel(key, effective));
        return body;
    }

    @GET
    @Path("/messages")
    public Map<String, Object> getMessages(
            @QueryParam("locale") String locale,
            @HeaderParam("Accept-Language") String acceptLanguage) {
        String effective = pickLocale(locale, acceptLanguage);
        Locale resolved = i18nService.resolveLocale(effective);
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("locale", resolved.toLanguageTag());
        body.put("entries", i18nService.getMessages(effective));
        return body;
    }

    @GET
    @Path("/messages/{key}")
    public Map<String, String> getMessage(
            @PathParam("key") String key,
            @QueryParam("locale") String locale,
            @HeaderParam("Accept-Language") String acceptLanguage) {
        String effective = pickLocale(locale, acceptLanguage);
        Map<String, String> body = new LinkedHashMap<>();
        body.put("key", key);
        body.put("value", i18nService.getMessage(key, effective));
        return body;
    }

    private String pickLocale(String queryLocale, String acceptLanguage) {
        return (queryLocale != null && !queryLocale.isBlank()) ? queryLocale : acceptLanguage;
    }
}
