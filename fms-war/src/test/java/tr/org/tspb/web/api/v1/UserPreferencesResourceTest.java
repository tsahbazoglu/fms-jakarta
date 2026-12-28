package tr.org.tspb.web.api.v1;

import static org.junit.Assert.*;

import org.junit.Test;
import tr.org.tspb.web.api.ApiException;
import tr.org.tspb.web.api.v1.dto.UserPreferencesDto;
import tr.org.tspb.web.api.v1.dto.UserPreferencesOptionsDto;
import tr.org.tspb.web.context.ApiUserContext;
import tr.org.tspb.web.service.UserPreferencesService;

public class UserPreferencesResourceTest {

    @Test
    public void rejectsUnauthenticatedGetAndPut() {
        ApiUserContext anonymous = new ApiUserContext();
        UserPreferencesResource resource = new UserPreferencesResource(anonymous, new UserPreferencesService());

        try {
            resource.getPreferences();
            fail("Expected 401 ApiException");
        } catch (ApiException ex) {
            assertEquals(401, ex.getStatus());
        }

        try {
            resource.updatePreferences(new UserPreferencesDto());
            fail("Expected 401 ApiException");
        } catch (ApiException ex) {
            assertEquals(401, ex.getStatus());
        }
    }

    @Test
    public void exposesAvailablePreferenceOptions() {
        UserPreferencesResource resource = new UserPreferencesResource(new ApiUserContext(), new UserPreferencesService());
        UserPreferencesOptionsDto options = resource.getOptions();

        assertTrue(options.getLanguages().contains("tr"));
        assertTrue(options.getFontSizes().contains("normal"));
        assertTrue(options.getLayouts().contains("web-layout"));
        assertTrue(options.getThemes().contains("aura-dark-emerald"));
    }
}
