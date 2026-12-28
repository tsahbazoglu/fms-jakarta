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
import tr.org.tspb.web.api.v1.dto.FormDefinitionDto;

public class FormMetadataServiceTest {

    @Test
    public void loadsFormMetadataAndSortsFieldsByOrder() {
        Document projectDoc = new Document()
                .append(FORM_KEY, "projA")
                .append(CONFIG_COLLECTIONS, "cfg_projA");

        Document fieldsDoc = new Document()
                .append("amount", new Document()
                        .append(NAME, "Amount")
                        .append("componentType", "inputNumber")
                        .append("order", 20)
                        .append("required", true))
                .append("memberName", new Document()
                        .append(NAME, "Member Name")
                        .append("componentType", "inputText")
                        .append("order", 10)
                        .append("readonly", true));

        Document formDoc = new Document()
                .append(FORM_KEY, "balanceSheet")
                .append(FORM, "BS-100")
                .append(NAME, "Balance Sheet")
                .append(DIMENSION_LOWER_CASE, 2)
                .append(FORM_DB, "uysdb")
                .append("table", "balance_sheet")
                .append(ACCESS_CONTROL, List.of("USER", "ADMIN"))
                .append(FORMFIELDS, fieldsDoc);

        MongoDbUtilIntr fakeMongo = fakeMongo(projectDoc, formDoc);
        FormMetadataService service = new FormMetadataService(fakeMongo, null);

        FormDefinitionDto dto = service.getFormDefinition("projA", "balanceSheet",
                Set.of("USER", ProjectConstants.ARCHITECT_ROLE));

        assertEquals("projA", dto.getProjectKey());
        assertEquals("balanceSheet", dto.getFormKey());
        assertEquals("BS-100", dto.getFormCode());
        assertEquals(Integer.valueOf(2), dto.getDimension());
        assertEquals(2, dto.getFields().size());
        assertEquals("memberName", dto.getFields().get(0).getKey());
        assertTrue(dto.getFields().get(0).isReadonly());
        assertEquals("amount", dto.getFields().get(1).getKey());
        assertTrue(dto.getFields().get(1).isRequired());
    }

    @Test
    public void enforcesAccessControlWithForbidden() {
        Document projectDoc = new Document()
                .append(FORM_KEY, "projA")
                .append(CONFIG_COLLECTIONS, "cfg_projA");
        Document formDoc = new Document()
                .append(FORM_KEY, "secretForm")
                .append(ACCESS_CONTROL, List.of("ADMIN"));

        FormMetadataService service = new FormMetadataService(fakeMongo(projectDoc, formDoc), null);

        try {
            service.getFormDefinition("projA", "secretForm", Set.of("USER"));
            fail("Expected 403 ApiException");
        } catch (ApiException ex) {
            assertEquals(403, ex.getStatus());
            assertEquals("forbidden", ex.getErrorCode());
        }
    }

    @Test
    public void returnsNotFoundWhenProjectOrFormMissing() {
        FormMetadataService service = new FormMetadataService(fakeMongo(null, null), null);

        try {
            service.getFormDefinition("missingProj", "anyForm", Set.of("USER"));
            fail("Expected 404 ApiException");
        } catch (ApiException ex) {
            assertEquals(404, ex.getStatus());
            assertEquals("project_not_found", ex.getErrorCode());
        }
    }

    private MongoDbUtilIntr fakeMongo(Document projectDoc, Document formDoc) {
        return (MongoDbUtilIntr) Proxy.newProxyInstance(
                MongoDbUtilIntr.class.getClassLoader(),
                new Class<?>[]{MongoDbUtilIntr.class},
                (proxy, method, args) -> {
                    if (!"findOne".equals(method.getName())) {
                        return null;
                    }
                    String collection = (String) args[1];
                    if (CFG_TABLE_PROJECT.equals(collection)) {
                        return projectDoc;
                    }
                    if ("cfg_projA".equals(collection)) {
                        return formDoc;
                    }
                    return null;
                });
    }
}
