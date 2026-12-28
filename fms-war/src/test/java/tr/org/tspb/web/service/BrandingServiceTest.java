package tr.org.tspb.web.service;

import static org.junit.Assert.*;
import static tr.org.tspb.constants.ProjectConstants.*;

import java.lang.reflect.Proxy;
import org.bson.Document;
import org.junit.Test;
import tr.org.tspb.util.tools.MongoDbUtilIntr;
import tr.org.tspb.web.api.v1.dto.BrandingDto;

public class BrandingServiceTest {

    @Test
    public void mapsPublicBrandingFieldsFromMongoDocument() {
        Document props = new Document()
                .append(TITLE, "TSPB FMS")
                .append(TITLE_ACRONYM, "FMS")
                .append(PROJECT_PROPERTIES_LOGO_LARGE, "/images/tspb-large.png")
                .append(PROJECT_PROPERTIES_LOGO_SMALL, "/images/tspb-small.png")
                .append("ICON", "/images/favicon.ico")
                .append(PROJECT_PROPERTIES_COPYRIGHT, "© 2026 TSPB")
                .append("WELCOME_PAGE", "Welcome to FMS")
                .append("EIMZA_TYPE", "CARD")
                .append("LDAP_ADMIN", "cn=secret-admin");

        MongoDbUtilIntr fakeMongo = (MongoDbUtilIntr) Proxy.newProxyInstance(
                MongoDbUtilIntr.class.getClassLoader(),
                new Class<?>[]{MongoDbUtilIntr.class},
                (proxy, method, args) -> "findOne".equals(method.getName()) ? props : null);

        BrandingService service = new BrandingService(fakeMongo);
        BrandingDto dto = service.getBranding();

        assertEquals("TSPB FMS", dto.getCompanyTitle());
        assertEquals("FMS", dto.getTitleAcronym());
        assertEquals("/images/tspb-large.png", dto.getLogoLarge());
        assertEquals("/images/tspb-small.png", dto.getLogoSmall());
        assertEquals("/images/favicon.ico", dto.getIcon());
        assertEquals("© 2026 TSPB", dto.getCopyrightInfo());
        assertEquals("Welcome to FMS", dto.getWelcomePageContent());
        assertEquals("CARD", dto.getEsignType());
    }

    @Test
    public void returnsSafeDefaultsWhenNoDocumentExists() {
        BrandingService service = new BrandingService(null);
        BrandingDto dto = service.getBranding();

        assertEquals("/images/logo-large.png", dto.getLogoLarge());
        assertEquals("/images/logo-large.png", dto.getLogoSmall());
        assertEquals("to be set", dto.getCopyrightInfo());
        assertEquals("", dto.getWelcomePageContent());
    }
}
