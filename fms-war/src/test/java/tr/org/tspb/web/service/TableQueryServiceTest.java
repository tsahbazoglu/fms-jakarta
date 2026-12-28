package tr.org.tspb.web.service;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static tr.org.tspb.constants.ProjectConstants.CALCULATE;
import static tr.org.tspb.constants.ProjectConstants.SHARE_AMOUNT;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.bson.Document;
import org.bson.types.ObjectId;
import org.junit.Test;
import tr.org.tspb.datamodel.dao.FmsForm;
import tr.org.tspb.datamodel.dao.MyMap;
import tr.org.tspb.datamodel.pojo.DatabaseUser;
import tr.org.tspb.service.TableQueryService;
import tr.org.tspb.util.tools.MongoDbUtilIntr;

public class TableQueryServiceTest {

    @Test
    public void findLazyData_returnsEmptyWhenFormIsNull() throws Exception {
        TableQueryService service = new TableQueryService(null);
        List<Map> rows = service.findLazyData(null, Collections.emptyMap(), 0, 20, null);
        assertTrue(rows.isEmpty());
    }

    @Test
    @SuppressWarnings("unchecked")
    public void findLazyData_appendsOwnershipSummaryRowForOyForm() throws Exception {
        List<Map> mockRows = new ArrayList<>();
        Map<String, Object> r1 = new HashMap<>();
        r1.put(SHARE_AMOUNT, 25.0);
        Map<String, Object> r2 = new HashMap<>();
        r2.put(SHARE_AMOUNT, 75.0);
        mockRows.add(r1);
        mockRows.add(r2);

        MongoDbUtilIntr mongoProxy = (MongoDbUtilIntr) Proxy.newProxyInstance(
                MongoDbUtilIntr.class.getClassLoader(),
                new Class<?>[]{MongoDbUtilIntr.class},
                (proxy, method, args) -> {
                    if ("find".equals(method.getName())) {
                        return mockRows;
                    }
                    return null;
                });

        FmsForm oyForm = (FmsForm) Proxy.newProxyInstance(
                FmsForm.class.getClassLoader(),
                new Class<?>[]{FmsForm.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "getKey" -> "oy_form";
                    case "getForm" -> "OY";
                    case "getTable" -> "oy_tbl";
                    case "getLoginFkField" -> "member";
                    default -> null;
                });

        TableQueryService service = new TableQueryService(mongoProxy);
        List<Map> result = service.findLazyData(oyForm, Collections.emptyMap(), 0, 20, null);

        assertEquals(3, result.size());
        assertEquals(25.0, (Double) result.get(0).get("sharePercent"), 0.001);
        assertEquals(75.0, (Double) result.get(1).get("sharePercent"), 0.001);
        assertEquals(Boolean.TRUE, result.get(2).get(CALCULATE));
        assertEquals(100.0, (Double) result.get(2).get(SHARE_AMOUNT), 0.001);
    }

    @Test
    public void evaluateLevelTwoAccess_allowsWhenUnconfigured() {
        TableQueryService service = new TableQueryService(null);
        TableQueryService.LevelTwoAccessResult res = service.evaluateLevelTwoAccess(null);
        assertFalse(res.blocked());
    }

    @Test
    public void initializeNewRecord_stampsLoginFkForNonAdmin() {
        ObjectId memberId = new ObjectId();
        DatabaseUser user = new DatabaseUser(new Document("_id", memberId).append("name", "Test Corp"), "uid");
        FmsForm form = (FmsForm) Proxy.newProxyInstance(
                FmsForm.class.getClassLoader(),
                new Class<?>[]{FmsForm.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "getLoginFkField" -> "member";
                    case "getFieldsAsList" -> Collections.emptyList();
                    case "getAutosetFields" -> Collections.emptyList();
                    default -> null;
                });

        MyMap map = new MyMap();
        TableQueryService service = new TableQueryService(null);
        service.initializeNewRecord(map, form, Collections.emptyMap(), user, false);

        assertEquals(memberId, map.get("member"));
    }
}
