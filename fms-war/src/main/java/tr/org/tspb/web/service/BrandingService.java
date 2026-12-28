package tr.org.tspb.web.service;

import static tr.org.tspb.constants.ProjectConstants.*;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.bson.Document;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tr.org.tspb.util.qualifier.KeepOpenQualifier;
import tr.org.tspb.util.tools.MongoDbUtilIntr;
import tr.org.tspb.web.api.ApiException;
import tr.org.tspb.web.api.v1.dto.BrandingDto;

/**
 * Stateless, JSF-free service exposing public application branding metadata
 * from {@code configdb.properties}.
 * <p>
 * Shared by both {@code BrandingResource} (REST API) and {@code MainFrame} (JSF bridge).
 */
@ApplicationScoped
public class BrandingService {

    private static final Logger LOGGER = LoggerFactory.getLogger(BrandingService.class);

    public static final String PROPERTIES_DB = "configdb";
    public static final String PROPERTIES_COLLECTION = "properties";
    public static final String DEFAULT_LOGO = "/images/logo-large.png";
    public static final String DEFAULT_COPYRIGHT = "to be set";

    @Inject
    @KeepOpenQualifier
    private MongoDbUtilIntr mongoDbUtil;

    public BrandingService() {
    }

    /** Package-private constructor for unit testing. */
    BrandingService(MongoDbUtilIntr mongoDbUtil) {
        this.mongoDbUtil = mongoDbUtil;
    }

    public BrandingDto getBranding() {
        Document doc = null;
        if (mongoDbUtil != null) {
            try {
                doc = mongoDbUtil.findOne(PROPERTIES_DB, PROPERTIES_COLLECTION, new Document(FORM_KEY, "product"));
            } catch (Exception ex) {
                LOGGER.error("Failed to load branding properties from {}.{}", PROPERTIES_DB, PROPERTIES_COLLECTION, ex);
                throw ApiException.internalError(
                        "branding_load_failed",
                        "Uygulama bilgileri yüklenirken bir hata oluştu.",
                        ex);
            }
        }
        return mapBranding(doc);
    }

    private BrandingDto mapBranding(Document doc) {
        if (doc == null) {
            return new BrandingDto(null, null, DEFAULT_LOGO, DEFAULT_LOGO, null, DEFAULT_COPYRIGHT, "", null);
        }
        return new BrandingDto(
                stringOrDefault(doc, TITLE, null),
                stringOrDefault(doc, TITLE_ACRONYM, null),
                stringOrDefault(doc, PROJECT_PROPERTIES_LOGO_LARGE, DEFAULT_LOGO),
                stringOrDefault(doc, PROJECT_PROPERTIES_LOGO_SMALL, DEFAULT_LOGO),
                stringOrDefault(doc, "ICON", null),
                stringOrDefault(doc, PROJECT_PROPERTIES_COPYRIGHT, DEFAULT_COPYRIGHT),
                stringOrDefault(doc, "WELCOME_PAGE", ""),
                stringOrDefault(doc, "EIMZA_TYPE", null));
    }

    private String stringOrDefault(Document doc, String key, String defaultValue) {
        Object val = doc.get(key);
        if (val == null) {
            return defaultValue;
        }
        String str = val.toString();
        return str.isEmpty() ? defaultValue : str;
    }
}
