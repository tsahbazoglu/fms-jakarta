package tr.org.tspb.web.service;

import jakarta.enterprise.context.ApplicationScoped;
import java.util.Collections;
import java.util.Enumeration;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.MissingResourceException;
import java.util.ResourceBundle;
import java.util.TreeMap;
import tr.org.tspb.web.api.ApiException;

/**
 * Headless, JSF-free i18n service backed by the web module's {@code labels}
 * and {@code messages} {@link ResourceBundle}s.
 * <p>
 * Shared by both {@code I18nResource} (REST API) and {@code FmsLabels} (JSF bridge).
 */
@ApplicationScoped
public class I18nService {

    public static final String LABELS_BUNDLE = "tr.org.tspb.web.props.labels";
    public static final String MESSAGES_BUNDLE = "tr.org.tspb.web.messages";
    public static final Locale DEFAULT_LOCALE = new Locale("tr", "TR");

    private static final List<String> SUPPORTED_LOCALES = List.of("tr", "en", "ru", "az");

    public List<String> getSupportedLocales() {
        return SUPPORTED_LOCALES;
    }

    /**
     * Resolves a locale tag (e.g. {@code "tr"}, {@code "en-US"}, {@code "az_AZ"},
     * or an HTTP {@code Accept-Language} header) into a {@link Locale},
     * defaulting to {@code tr_TR}.
     */
    public Locale resolveLocale(String langTag) {
        if (langTag == null || langTag.isBlank()) {
            return DEFAULT_LOCALE;
        }
        String primary = langTag.split(",")[0].split(";")[0].trim();
        if (primary.isEmpty()) {
            return DEFAULT_LOCALE;
        }
        String normalized = primary.replace('_', '-');
        String lower = normalized.toLowerCase(Locale.ROOT);
        if (lower.equals("tr") || lower.startsWith("tr-")) {
            return new Locale("tr", "TR");
        }
        if (lower.equals("en") || lower.startsWith("en-")) {
            return new Locale("en", "US");
        }
        if (lower.equals("ru") || lower.startsWith("ru-")) {
            return new Locale("ru", "RU");
        }
        if (lower.equals("az") || lower.startsWith("az-")) {
            return new Locale("az", "AZ");
        }
        return Locale.forLanguageTag(normalized);
    }

    public ResourceBundle getLabelsBundle(String langTag) {
        return loadBundle(LABELS_BUNDLE, resolveLocale(langTag));
    }

    public ResourceBundle getMessagesBundle(String langTag) {
        return loadBundle(MESSAGES_BUNDLE, resolveLocale(langTag));
    }

    public Map<String, String> getLabels(String langTag) {
        return toMap(getLabelsBundle(langTag));
    }

    public Map<String, String> getMessages(String langTag) {
        return toMap(getMessagesBundle(langTag));
    }

    public String getLabel(String key, String langTag) {
        return lookupKey(getLabelsBundle(langTag), key, "label_not_found");
    }

    public String getMessage(String key, String langTag) {
        return lookupKey(getMessagesBundle(langTag), key, "message_not_found");
    }

    private ResourceBundle loadBundle(String baseName, Locale locale) {
        return ResourceBundle.getBundle(
                baseName,
                locale,
                ResourceBundle.Control.getNoFallbackControl(ResourceBundle.Control.FORMAT_PROPERTIES));
    }

    private String lookupKey(ResourceBundle bundle, String key, String errorCode) {
        if (key == null || key.isBlank()) {
            throw ApiException.badRequest("missing_key", "Anahtar zorunludur.");
        }
        try {
            return bundle.getString(key);
        } catch (MissingResourceException ex) {
            throw ApiException.notFound(errorCode, "İstenen çeviri anahtarı bulunamadı.");
        }
    }

    private Map<String, String> toMap(ResourceBundle bundle) {
        Map<String, String> result = new TreeMap<>();
        Enumeration<String> keys = bundle.getKeys();
        while (keys.hasMoreElements()) {
            String key = keys.nextElement();
            result.put(key, bundle.getString(key));
        }
        return Collections.unmodifiableMap(result);
    }
}
