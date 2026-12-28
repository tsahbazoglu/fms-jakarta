package tr.org.tspb.web.service;

import static org.junit.Assert.*;

import java.util.Locale;
import java.util.Map;
import org.junit.Test;
import tr.org.tspb.web.api.ApiException;

public class I18nServiceTest {

    private final I18nService service = new I18nService();

    @Test
    public void resolvesLocaleTagsAndAcceptLanguageHeaders() {
        assertEquals(new Locale("tr", "TR"), service.resolveLocale(null));
        assertEquals(new Locale("tr", "TR"), service.resolveLocale("tr"));
        assertEquals(new Locale("en", "US"), service.resolveLocale("en-US,en;q=0.9"));
        assertEquals(new Locale("az", "AZ"), service.resolveLocale("az_AZ"));
        assertEquals(new Locale("ru", "RU"), service.resolveLocale("ru"));
    }

    @Test
    public void loadsLabelsAndMessagesMaps() {
        Map<String, String> trLabels = service.getLabels("tr");
        Map<String, String> enLabels = service.getLabels("en");
        Map<String, String> trMessages = service.getMessages("tr");

        assertFalse(trLabels.isEmpty());
        assertFalse(enLabels.isEmpty());
        assertFalse(trMessages.isEmpty());
        assertNotNull(service.getLabel("no_description", "tr"));
        assertNotNull(service.getLabel("no_description", "en"));
    }

    @Test
    public void throwsNotFoundForUnknownKey() {
        try {
            service.getLabel("definitely_missing_key_xyz", "tr");
            fail("Expected 404 ApiException");
        } catch (ApiException ex) {
            assertEquals(404, ex.getStatus());
            assertEquals("label_not_found", ex.getErrorCode());
        }
    }
}
