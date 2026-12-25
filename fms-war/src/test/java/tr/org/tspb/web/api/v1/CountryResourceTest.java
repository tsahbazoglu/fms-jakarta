package tr.org.tspb.web.api.v1;

import static org.junit.Assert.*;

import java.util.List;
import org.junit.Before;
import org.junit.Test;
import tr.org.tspb.web.api.ApiException;
import tr.org.tspb.web.model.Country;
import tr.org.tspb.web.service.CountryService;

public class CountryResourceTest {

    private CountryService service;
    private CountryResource resource;

    @Before
    public void setUp() {
        service = new CountryService();
        resource = new CountryResource(service);
    }

    @Test
    public void listsCountriesAndReturnsDefault() {
        List<Country> countries = resource.listCountries();
        assertFalse(countries.isEmpty());
        assertEquals("+994", resource.getDefaultCountry().getCode());
    }

    @Test
    public void findsCountryByCodeWithOrWithoutPlus() {
        assertEquals("Turkey", resource.getByCode("+90").getName());
        assertEquals("Turkey", resource.getByCode("90").getName());
    }

    @Test
    public void findsCountryByE164LongestPrefix() {
        Country match = resource.lookupByE164("+994501234567");
        assertEquals("Azerbaijan", match.getName());
    }

    @Test
    public void throwsNotFoundForUnknownCode() {
        try {
            resource.getByCode("+999999");
            fail("Expected ApiException 404");
        } catch (ApiException ex) {
            assertEquals(404, ex.getStatus());
            assertEquals("country_not_found", ex.getErrorCode());
        }
    }

    @Test
    public void throwsBadRequestWhenE164IsBlank() {
        try {
            resource.lookupByE164("  ");
            fail("Expected ApiException 400");
        } catch (ApiException ex) {
            assertEquals(400, ex.getStatus());
            assertEquals("missing_e164", ex.getErrorCode());
        }
    }
}
