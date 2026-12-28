package tr.org.tspb.web.service;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static tr.org.tspb.constants.ProjectConstants.HAYIR;
import static tr.org.tspb.constants.ProjectConstants.MONGO_ID;

import java.lang.reflect.Proxy;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.bson.Document;
import org.bson.types.ObjectId;
import org.junit.Test;
import tr.org.tspb.datamodel.dao.FmsForm;
import tr.org.tspb.datamodel.dao.MyMap;
import tr.org.tspb.service.TableModifyService;

public class TableModifyServiceTest {

    @Test
    public void buildYpiRequiredOverrideMap_returnsOverridesOnlyForHayir() {
        TableModifyService service = new TableModifyService(null);
        assertNull(service.buildYpiRequiredOverrideMap(Collections.singletonMap("is_operated", "EVET")));

        Map<String, Boolean> overrides = service.buildYpiRequiredOverrideMap(
                Collections.singletonMap("is_operated", HAYIR));
        assertNotNull(overrides);
        assertEquals(Boolean.TRUE, overrides.get("period"));
        assertEquals(Boolean.FALSE, overrides.get("country"));
    }

    @Test
    @SuppressWarnings("unchecked")
    public void normalizeChildRecords_convertsBsonDocumentsToMyMaps() {
        FmsForm form = (FmsForm) Proxy.newProxyInstance(
                FmsForm.class.getClassLoader(),
                new Class<?>[]{FmsForm.class},
                (proxy, method, args) -> "isHasChildFields".equals(method.getName()) ? Boolean.TRUE : null);

        Map<String, Object> record = new HashMap<>();
        record.put(MyMap.__CHILDS, Collections.singletonList(new Document("code", "C1").append("val", 42)));

        TableModifyService service = new TableModifyService(null);
        service.normalizeChildRecords(form, record);

        List<Map> childs = (List<Map>) record.get(MyMap.__CHILDS);
        assertEquals(1, childs.size());
        assertTrue(childs.get(0) instanceof MyMap);
        assertEquals("C1", childs.get(0).get("code"));
    }

    @Test
    public void buildUserFriendlyFieldError_neverLeaksRawStackOrExceptionDetails() {
        TableModifyService service = new TableModifyService(null);
        String msg = service.buildUserFriendlyFieldError(
                null, null, new NullPointerException("secret internal detail 10.0.0.1"));
        assertFalse(msg.contains("10.0.0.1"));
        assertFalse(msg.contains("NullPointerException"));
    }

    @Test
    public void unwrapDocumentIdsAndApplyDefaults_unwrapsEmbeddedId() {
        ObjectId refId = new ObjectId();
        FmsForm form = (FmsForm) Proxy.newProxyInstance(
                FmsForm.class.getClassLoader(),
                new Class<?>[]{FmsForm.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "getFieldsKeySet" -> Collections.singleton("period");
                    case "getField" -> null;
                    default -> null;
                });

        MyMap crud = new MyMap();
        crud.put("period", new Document(MONGO_ID, refId).append("name", "202603"));

        TableModifyService service = new TableModifyService(null);
        service.unwrapDocumentIdsAndApplyDefaults(form, crud, new Document(), Collections.emptyList());

        assertEquals(refId, crud.get("period"));
    }
}
