package tr.org.tspb.web.service;

import com.mongodb.client.model.Filters;
import com.mongodb.client.model.UpdateOptions;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import java.util.List;
import java.util.Optional;
import org.bson.Document;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tr.org.tspb.util.qualifier.KeepOpenQualifier;
import tr.org.tspb.util.tools.MongoDbUtilIntr;
import tr.org.tspb.web.api.ApiException;
import tr.org.tspb.web.api.v1.dto.UserPreferencesDto;
import tr.org.tspb.web.api.v1.dto.UserPreferencesOptionsDto;

/**
 * Headless, stateless service managing per-user UI preferences in MongoDB
 * ({@code uysdb.theme-template}).
 * <p>
 * Shared by both {@code UserPreferencesResource} (REST API) and
 * {@code TemplateThemeHandler} (JSF bridge bean).
 */
@ApplicationScoped
public class UserPreferencesService {

    private static final Logger LOGGER = LoggerFactory.getLogger(UserPreferencesService.class);

    public static final String DB_NAME = "uysdb";
    public static final String COLLECTION_NAME = "theme-template";
    public static final String FIELD_MEMBER_ID = "ldapUID";
    public static final String FIELD_THEME = "theme";
    public static final String FIELD_LAYOUT = "layout";
    public static final String FIELD_FONT_SIZE = "fontSize";
    public static final String FIELD_LANGUAGE = "language";

    public static final String DEFAULT_THEME = "saga";
    public static final String DEFAULT_LAYOUT = "web-layout";
    public static final String DEFAULT_FONT_SIZE = "normal";
    public static final String DEFAULT_LANGUAGE = "tr";

    private static final List<String> LANGUAGES = List.of("tr", "en", "ru", "az");
    private static final List<String> FONT_SIZES = List.of("small", "normal", "large", "xlarge");
    private static final List<String> LAYOUTS = List.of(
            "web-layout",
            "web-layout-no-description",
            "web-layout-no-description-sidebar",
            "mobile-layout"
    );
    private static final List<String> THEMES = List.of(
            "saga-blue", "vela-blue", "arya-blue",
            "aura-dark-emerald", "aura-light-emerald",
            "bootstrap4-blue-dark", "bootstrap4-blue-light",
            "bootstrap4-purple-dark", "bootstrap4-purple-light",
            "luna-amber", "luna-blue", "luna-green", "luna-pink",
            "material-compact-deeppurple-dark", "material-compact-deeppurple-light",
            "material-compact-indigo-dark", "material-compact-indigo-light",
            "material-deeppurple-dark", "material-deeppurple-light",
            "material-indigo-dark", "material-indigo-light",
            "mytheme", "nova-colored", "nova-dark", "nova-light"
    );

    @Inject
    @KeepOpenQualifier
    private MongoDbUtilIntr mongoDbUtil;

    public UserPreferencesService() {
    }

    /** Package-private constructor for unit testing. */
    UserPreferencesService(MongoDbUtilIntr mongoDbUtil) {
        this.mongoDbUtil = mongoDbUtil;
    }

    public UserPreferencesDto getDefaults() {
        return new UserPreferencesDto(
                DEFAULT_THEME,
                DEFAULT_LAYOUT,
                DEFAULT_FONT_SIZE,
                resolveFontSizePx(DEFAULT_FONT_SIZE),
                DEFAULT_LANGUAGE);
    }

    public UserPreferencesDto getPreferences(String username) {
        UserPreferencesDto prefs = getDefaults();
        if (username == null || username.isBlank() || mongoDbUtil == null) {
            return prefs;
        }
        try {
            Document doc = mongoDbUtil.findOne(DB_NAME, COLLECTION_NAME, Filters.eq(FIELD_MEMBER_ID, username));
            if (doc != null) {
                Optional.ofNullable(doc.get(FIELD_THEME)).ifPresent(v -> prefs.setTheme(v.toString()));
                Optional.ofNullable(doc.get(FIELD_LAYOUT)).ifPresent(v -> prefs.setLayout(v.toString()));
                Optional.ofNullable(doc.get(FIELD_FONT_SIZE)).ifPresent(v -> prefs.setFontSize(v.toString()));
                Optional.ofNullable(doc.get(FIELD_LANGUAGE)).ifPresent(v -> prefs.setLanguage(v.toString()));
            }
        } catch (Exception ex) {
            LOGGER.error("Failed to load user preferences for [{}]", username, ex);
            throw ApiException.internalError(
                    "preferences_load_failed",
                    "Kullanıcı tercihleri yüklenirken bir hata oluştu.",
                    ex);
        }
        prefs.setFontSizePx(resolveFontSizePx(prefs.getFontSize()));
        return prefs;
    }

    public UserPreferencesDto updatePreferences(String username, UserPreferencesDto patch) {
        if (username == null || username.isBlank()) {
            throw ApiException.unauthorized("Kimlik doğrulama gerekli.");
        }
        if (patch == null) {
            throw ApiException.badRequest("invalid_preferences", "Tercih bilgisi boş olamaz.");
        }

        UserPreferencesDto current = getPreferences(username);

        String nextTheme = patch.getTheme() != null ? patch.getTheme().trim() : current.getTheme();
        String nextLayout = patch.getLayout() != null ? patch.getLayout().trim() : current.getLayout();
        String nextFontSize = patch.getFontSize() != null ? patch.getFontSize().trim() : current.getFontSize();
        String nextLanguage = patch.getLanguage() != null ? patch.getLanguage().trim() : current.getLanguage();

        validate(nextTheme, nextLayout, nextFontSize, nextLanguage);

        Document filter = new Document(FIELD_MEMBER_ID, username);
        Document record = new Document()
                .append(FIELD_THEME, nextTheme)
                .append(FIELD_LAYOUT, nextLayout)
                .append(FIELD_FONT_SIZE, nextFontSize)
                .append(FIELD_LANGUAGE, nextLanguage);

        try {
            mongoDbUtil.updateMany(DB_NAME, COLLECTION_NAME, filter, record, new UpdateOptions().upsert(true));
        } catch (Exception ex) {
            LOGGER.error("Failed to save user preferences for [{}]", username, ex);
            throw ApiException.internalError(
                    "preferences_save_failed",
                    "Kullanıcı tercihleri kaydedilirken bir hata oluştu.",
                    ex);
        }

        return new UserPreferencesDto(
                nextTheme,
                nextLayout,
                nextFontSize,
                resolveFontSizePx(nextFontSize),
                nextLanguage);
    }

    public UserPreferencesOptionsDto getOptions() {
        return new UserPreferencesOptionsDto(THEMES, LAYOUTS, FONT_SIZES, LANGUAGES);
    }

    public List<String> getLanguages() {
        return LANGUAGES;
    }

    public List<String> getFontSizes() {
        return FONT_SIZES;
    }

    public List<String> getLayouts() {
        return LAYOUTS;
    }

    public List<String> getThemes() {
        return THEMES;
    }

    public String resolveFontSizePx(String fontSize) {
        if (fontSize == null) {
            return "14px";
        }
        return switch (fontSize.toLowerCase()) {
            case "small" -> "13px";
            case "large" -> "15px";
            case "xlarge" -> "16px";
            default -> "14px";
        };
    }

    private void validate(String theme, String layout, String fontSize, String language) {
        if (theme == null || (!DEFAULT_THEME.equals(theme) && !THEMES.contains(theme))) {
            throw ApiException.badRequest("invalid_theme", "Geçersiz tema seçimi.");
        }
        if (layout == null || !LAYOUTS.contains(layout)) {
            throw ApiException.badRequest("invalid_layout", "Geçersiz yerleşim seçimi.");
        }
        if (fontSize == null || !FONT_SIZES.contains(fontSize.toLowerCase())) {
            throw ApiException.badRequest("invalid_font_size", "Geçersiz yazı tipi boyutu.");
        }
        if (language == null || !LANGUAGES.contains(language.toLowerCase())) {
            throw ApiException.badRequest("invalid_language", "Geçersiz dil seçimi.");
        }
    }
}
