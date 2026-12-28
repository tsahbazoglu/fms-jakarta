package tr.org.tspb.web.service;

import static org.junit.Assert.*;
import static tr.org.tspb.constants.ProjectConstants.*;

import java.lang.reflect.Proxy;
import java.util.List;
import java.util.Map;
import org.bson.Document;
import org.bson.types.ObjectId;
import org.junit.Test;
import tr.org.tspb.service.FieldLookupService;
import tr.org.tspb.util.tools.MongoDbUtilIntr;

public class FieldLookupServiceTest {

    @Test
    public void resolvesStaticAndMongoLookupOptions() {
        FieldLookupService staticService = new FieldLookupService(null);
        Document staticField = new Document(ITEMS, List.of("TRY", "USD", "EUR"));

        List<Map<String, Object>> filtered = staticService.resolveFieldOptions(staticField, "uysdb", "us", 10);
        assertEquals(1, filtered.size());
        assertEquals("USD", filtered.get(0).get("value"));

        ObjectId cityId = new ObjectId();
        MongoDbUtilIntr fakeMongo = (MongoDbUtilIntr) Proxy.newProxyInstance(
                MongoDbUtilIntr.class.getClassLoader(),
                new Class<?>[]{MongoDbUtilIntr.class},
                (proxy, method, args) -> "find".equals(method.getName())
                        ? List.of(new Document(MONGO_ID, cityId).append(NAME, "Istanbul"))
                        : null);

        FieldLookupService dbService = new FieldLookupService(fakeMongo);
        Document dbField = new Document(ITEMS, new Document()
                .append(FORM_DB, "uysdb")
                .append("table", "cities")
                .append("view", List.of(NAME)));

        List<Map<String, Object>> dbOptions = dbService.resolveFieldOptions(dbField, "uysdb", "ist", 10);
        assertEquals(1, dbOptions.size());
        assertEquals(cityId.toHexString(), dbOptions.get(0).get("value"));
        assertEquals("Istanbul", dbOptions.get(0).get("label"));
    }
}
