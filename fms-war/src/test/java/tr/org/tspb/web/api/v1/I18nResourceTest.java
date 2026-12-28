package tr.org.tspb.web.api.v1;

import static org.junit.Assert.*;

import java.util.Map;
import org.junit.Test;
import tr.org.tspb.web.service.I18nService;

public class I18nResourceTest {

    private final I18nResource resource = new I18nResource(new I18nService());

    @Test
    public void returnsSupportedLocales() {
        assertTrue(resource.getSupportedLocales().contains("tr"));
        assertTrue(resource.getSupportedLocales().contains("en"));
    }

    @Test
    @SuppressWarnings("unchecked")
    public void prefersQueryParamOverAcceptLanguageHeader() {
        Map<String, Object> response = resource.getLabels("en", "tr-TR,tr;q=0.9");
        assertEquals("en-US", response.get("locale"));
        Map<String, String> entries = (Map<String, String>) response.get("entries");
        assertFalse(entries.isEmpty());
    }

    @Test
    public void looksUpSingleLabelKey() {
        Map<String, String> result = resource.getLabel("no_description", null, "tr-TR");
        assertEquals("no_description", result.get("key"));
        assertNotNull(result.get("value"));
    }
}
