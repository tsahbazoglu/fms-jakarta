package tr.org.tspb.web.session.mb;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.inject.Named;
import java.util.List;
import tr.org.tspb.web.model.Country;
import tr.org.tspb.web.service.CountryService;

/**
 * Thin JSF bridge bean delegating to {@link CountryService}.
 * Preserves EL bindings ({@code #{countryRegistry}}) and component lookups
 * while keeping business logic in the shared headless service layer.
 */
@Named
@ApplicationScoped
public class CountryRegistry {

    @Inject
    private CountryService countryService;

    public List<Country> getCountries() {
        return countryService.getCountries();
    }

    public String getMask(String code) {
        return countryService.getMask(code);
    }

    public Country findByCode(String code) {
        return countryService.findByCode(code).orElse(null);
    }

    /** Longest matching country-code prefix wins. */
    public Country findByE164(String number) {
        return countryService.findByE164(number).orElse(null);
    }

    public Country getDefaultCountry() {
        return countryService.getDefaultCountry();
    }
}
