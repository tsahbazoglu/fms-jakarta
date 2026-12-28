package tr.org.tspb.web.service;

import static org.junit.Assert.*;
import static tr.org.tspb.constants.ProjectConstants.*;

import java.lang.reflect.Proxy;
import java.util.List;
import java.util.Set;
import org.bson.Document;
import org.junit.Test;
import tr.org.tspb.constants.ProjectConstants;
import tr.org.tspb.util.tools.MongoDbUtilIntr;
import tr.org.tspb.web.api.ApiException;
import tr.org.tspb.web.api.v1.dto.NavigationModuleDto;

public class NavigationServiceTest {

    @Test
    public void loadsSortedModulesAndFiltersDisabledForms() {
        Document projectDoc = new Document()
                .append(FORM_KEY, "projA")
                .append(CONFIG_COLLECTIONS, "cfg_projA")
                .append(ADMIN_ROLE, "ADMIN")
                .append(WELCOME_PAGE, "welcome");

        Document mod2 = new Document()
                .append(PROJECT_KEY, "projA")
                .append(FORM_KEY, "mod_second")
                .append(NAME, "Second Module")
                .append(MENU_ORDER, 20);
        Document mod1 = new Document()
                .append(PROJECT_KEY, "projA")
                .append(FORM_KEY, "mod_first")
                .append(NAME, "First Module")
                .append(MENU_ORDER, 10);

        Document activeForm = new Document()
                .append(FORM_KEY, "form_b")
                .append(NAME, "Form B")
                .append(FORM, "F-002")
                .append(MENU_ORDER, 2);
        Document firstForm = new Document()
                .append(FORM_KEY, "form_a")
                .append(NAME, "Form A")
                .append(FORM, "F-001")
                .append(MENU_ORDER, 1);
        Document disabledForm = new Document()
                .append(FORM_KEY, "form_disabled")
                .append(NAME, "Hidden Form")
                .append(MENU_ORDER, 3)
                .append(DISABLED, true);
        Document roleConditionalForm = new Document()
                .append(FORM_KEY, "form_admin_only")
                .append(NAME, "Admin Only Form")
                .append(MENU_ORDER, 4)
                .append(DISABLED, new Document(NOT_ON_USER_ROLE, "SUPER_ADMIN"));

        MongoDbUtilIntr fakeMongo = (MongoDbUtilIntr) Proxy.newProxyInstance(
                MongoDbUtilIntr.class.getClassLoader(),
                new Class<?>[]{MongoDbUtilIntr.class},
                (proxy, method, args) -> {
                    if (!"find".equals(method.getName())) {
                        return null;
                    }
                    String table = (String) args[1];
                    if (CFG_TABLE_PROJECT.equals(table)) {
                        return List.of(projectDoc);
                    }
                    if ("cfg_projA".equals(table) && args.length == 3) {
                        Object filter = args[2];
                        if (filter instanceof Document) {
                            return List.of(activeForm, disabledForm, roleConditionalForm);
                        }
                        if (filter.toString().contains("schemaVersion")) {
                            return List.of(firstForm);
                        }
                        return List.of(mod2, mod1);
                    }
                    return List.of();
                });

        NavigationService service = new NavigationService(fakeMongo, null);

        List<NavigationModuleDto> tree = service.getNavigationTree(Set.of("USER", ProjectConstants.ARCHITECT_ROLE));

        assertEquals(2, tree.size());
        assertEquals("mod_first", tree.get(0).getModuleKey());
        assertEquals("mod_second", tree.get(1).getModuleKey());

        assertEquals(2, tree.get(0).getForms().size());
        assertEquals("form_a", tree.get(0).getForms().get(0).getFormKey());
        assertEquals("F-001", tree.get(0).getForms().get(0).getFormCode());
        assertEquals("form_b", tree.get(0).getForms().get(1).getFormKey());

        NavigationModuleDto single = service.getModule("mod_second", Set.of("USER"));
        assertEquals("mod_second", single.getModuleKey());
        assertNull("Non-architect must not see formCode", single.getForms().get(0).getFormCode());
    }

    @Test
    public void throwsNotFoundForUnknownModule() {
        NavigationService service = new NavigationService(null, null);
        try {
            service.getModule("missing_mod", Set.of());
            fail("Expected 404 ApiException");
        } catch (ApiException ex) {
            assertEquals(404, ex.getStatus());
            assertEquals("module_not_found", ex.getErrorCode());
        }
    }
}
