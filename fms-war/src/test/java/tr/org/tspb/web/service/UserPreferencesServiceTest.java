package tr.org.tspb.web.service;

import static org.junit.Assert.*;

import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;
import org.bson.Document;
import org.junit.Before;
import org.junit.Test;
import tr.org.tspb.util.tools.MongoDbUtilIntr;
import tr.org.tspb.web.api.ApiException;
import tr.org.tspb.web.api.v1.dto.UserPreferencesDto;

public class UserPreferencesServiceTest {

    private Map<String, Document> store;
    private UserPreferencesService service;

    @Before
    public void setUp() {
        store = new HashMap<>();
        MongoDbUtilIntr fakeMongo = (MongoDbUtilIntr) Proxy.newProxyInstance(
                MongoDbUtilIntr.class.getClassLoader(),
                new Class<?>[]{MongoDbUtilIntr.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "findOne" -> store.get("current");
                    case "updateMany" -> {
                        Document record = (Document) args[3];
                        store.put("current", new Document(record));
                        yield null;
                    }
                    default -> null;
                });
        service = new UserPreferencesService(fakeMongo);
    }

    @Test
    public void returnsDefaultsWhenNoDocumentExists() {
        UserPreferencesDto prefs = service.getPreferences("alice");
        assertEquals("saga", prefs.getTheme());
        assertEquals("web-layout", prefs.getLayout());
        assertEquals("normal", prefs.getFontSize());
        assertEquals("14px", prefs.getFontSizePx());
        assertEquals("tr", prefs.getLanguage());
    }

    @Test
    public void mergesPartialUpdateAndPersistsToMongo() {
        UserPreferencesDto patch = new UserPreferencesDto();
        patch.setTheme("aura-dark-emerald");
        patch.setFontSize("large");

        UserPreferencesDto updated = service.updatePreferences("alice", patch);

        assertEquals("aura-dark-emerald", updated.getTheme());
        assertEquals("web-layout", updated.getLayout());
        assertEquals("large", updated.getFontSize());
        assertEquals("15px", updated.getFontSizePx());
        assertEquals("tr", updated.getLanguage());

        UserPreferencesDto reloaded = service.getPreferences("alice");
        assertEquals("aura-dark-emerald", reloaded.getTheme());
        assertEquals("large", reloaded.getFontSize());
    }

    @Test
    public void rejectsInvalidThemeOrLanguage() {
        UserPreferencesDto badTheme = new UserPreferencesDto();
        badTheme.setTheme("non-existent-theme");
        try {
            service.updatePreferences("alice", badTheme);
            fail("Expected 400 ApiException");
        } catch (ApiException ex) {
            assertEquals(400, ex.getStatus());
            assertEquals("invalid_theme", ex.getErrorCode());
        }

        UserPreferencesDto badLang = new UserPreferencesDto();
        badLang.setLanguage("xx");
        try {
            service.updatePreferences("alice", badLang);
            fail("Expected 400 ApiException");
        } catch (ApiException ex) {
            assertEquals(400, ex.getStatus());
            assertEquals("invalid_language", ex.getErrorCode());
        }
    }

    @Test
    public void mapsFontSizesToPx() {
        assertEquals("13px", service.resolveFontSizePx("small"));
        assertEquals("14px", service.resolveFontSizePx("normal"));
        assertEquals("15px", service.resolveFontSizePx("large"));
        assertEquals("16px", service.resolveFontSizePx("xlarge"));
        assertEquals("14px", service.resolveFontSizePx(null));
    }
}
