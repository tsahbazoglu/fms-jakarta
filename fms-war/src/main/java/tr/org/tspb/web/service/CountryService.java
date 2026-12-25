package tr.org.tspb.web.service;

import jakarta.enterprise.context.ApplicationScoped;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import tr.org.tspb.web.model.Country;

/**
 * Headless, JSF-free service providing country dialing codes and phone masks.
 * Shared by both {@code CountryResource} (REST API) and {@code CountryRegistry} (JSF bridge).
 */
@ApplicationScoped
public class CountryService {

    private static final String DEFAULT_MASK = "(99) 999-99-99";

    private final List<Country> countries;

    public CountryService() {
        this.countries = List.of(
                new Country("Azerbaijan", "+994", "🇦🇿", "(99) 999-99-99"),
                new Country("Turkey", "+90", "🇹🇷", "(599) 999-99-99"),
                new Country("United States", "+1", "🇺🇸", "(999) 999-9999"),
                new Country("United Kingdom", "+44", "🇬🇧", "9999 999999"),
                new Country("Germany", "+49", "🇩🇪", "999 9999999"),
                new Country("France", "+33", "🇫🇷", "9 99 99 99 99"),
                new Country("Russia", "+7", "🇷🇺", "(999) 999-99-99"),
                new Country("Georgia", "+995", "🇬🇪", "(999) 99-99-99")
        );
    }

    public List<Country> getCountries() {
        return Collections.unmodifiableList(countries);
    }

    public String getMask(String code) {
        if (code == null) {
            return DEFAULT_MASK;
        }
        return findByCode(code)
                .map(Country::getMask)
                .orElse(DEFAULT_MASK);
    }

    public Optional<Country> findByCode(String code) {
        if (code == null || code.isBlank()) {
            return Optional.empty();
        }
        String normalized = code.startsWith("+") ? code : "+" + code;
        for (Country c : countries) {
            if (c.getCode().equals(normalized)) {
                return Optional.of(c);
            }
        }
        return Optional.empty();
    }

    /** Longest matching country-code prefix wins. */
    public Optional<Country> findByE164(String number) {
        if (number == null || number.isBlank()) {
            return Optional.empty();
        }
        Country best = null;
        for (Country c : countries) {
            if (number.startsWith(c.getCode())
                    && (best == null || c.getCode().length() > best.getCode().length())) {
                best = c;
            }
        }
        return Optional.ofNullable(best);
    }

    public Country getDefaultCountry() {
        return countries.get(0);
    }
}
