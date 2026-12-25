package tr.org.tspb.web.api.v1;

import jakarta.enterprise.context.RequestScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;
import java.util.List;
import tr.org.tspb.web.api.ApiException;
import tr.org.tspb.web.model.Country;
import tr.org.tspb.web.service.CountryService;

/**
 * REST API for country dialing codes and phone input masks.
 */
@Path("/v1/countries")
@RequestScoped
@Produces(MediaType.APPLICATION_JSON)
public class CountryResource {

    @Inject
    private CountryService countryService;

    public CountryResource() {
    }

    /** Package-private constructor for unit testing. */
    CountryResource(CountryService countryService) {
        this.countryService = countryService;
    }

    @GET
    public List<Country> listCountries() {
        return countryService.getCountries();
    }

    @GET
    @Path("/default")
    public Country getDefaultCountry() {
        return countryService.getDefaultCountry();
    }

    @GET
    @Path("/lookup")
    public Country lookupByE164(@QueryParam("e164") String e164) {
        if (e164 == null || e164.isBlank()) {
            throw ApiException.badRequest("missing_e164", "Telefon numarası (e164) zorunludur.");
        }
        return countryService.findByE164(e164)
                .orElseThrow(() -> ApiException.notFound("country_not_found", "Ülke kodu bulunamadı."));
    }

    @GET
    @Path("/{code}")
    public Country getByCode(@PathParam("code") String code) {
        return countryService.findByCode(code)
                .orElseThrow(() -> ApiException.notFound("country_not_found", "Ülke kodu bulunamadı."));
    }
}
