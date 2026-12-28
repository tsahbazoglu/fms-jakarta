package tr.org.tspb.web.service;

import static org.junit.Assert.*;

import java.lang.reflect.Proxy;
import java.util.concurrent.atomic.AtomicLong;
import org.bson.Document;
import org.bson.types.ObjectId;
import org.junit.Test;
import tr.org.tspb.service.MasakRiskService;
import tr.org.tspb.util.tools.MongoDbUtilIntr;

public class MasakRiskServiceTest {

    @Test
    public void exposesCompleteCatalogOf27RisksAnd22Measures() {
        MasakRiskService service = new MasakRiskService();
        long nonHeaderRisks = service.getRiskCatalog().stream().filter(r -> !r.isCategoryHeader()).count();
        assertEquals(27L, nonHeaderRisks);
        assertEquals(22, service.getMeasureCatalog().size());
        assertTrue(service.isValidRiskCode("1.1"));
        assertTrue(service.isValidRiskCode("4.5"));
        assertFalse(service.isValidRiskCode("1")); // category header
        assertFalse(service.isValidRiskCode("9.9"));
    }

    @Test
    public void tracksCompletionProgressOnSave() {
        AtomicLong count = new AtomicLong(10L);
        MongoDbUtilIntr fakeMongo = (MongoDbUtilIntr) Proxy.newProxyInstance(
                MongoDbUtilIntr.class.getClassLoader(),
                new Class<?>[]{MongoDbUtilIntr.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "count" -> count.get();
                    case "upsertOne", "updateOne" -> null;
                    default -> null;
                });

        MasakRiskService service = new MasakRiskService(fakeMongo);
        ObjectId memberId = new ObjectId();

        MasakRiskService.SaveRiskResult partial = service.saveRisk(memberId, new Document("risk-code", "1.1"));
        assertEquals(10L, partial.getSubmittedCount());
        assertFalse(partial.isCompleted());
        assertFalse(partial.isExceeded());

        count.set(27L);
        MasakRiskService.SaveRiskResult complete = service.saveRisk(memberId, new Document("risk-code", "4.5"));
        assertEquals(27L, complete.getSubmittedCount());
        assertTrue(complete.isCompleted());
        assertFalse(complete.isExceeded());
    }
}
