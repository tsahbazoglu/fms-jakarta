package tr.org.tspb.web.service;

import static org.junit.Assert.*;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.bson.Document;
import org.bson.types.ObjectId;
import org.junit.Test;
import tr.org.tspb.service.BulkCopyService;
import tr.org.tspb.util.tools.MongoDbUtilIntr;

public class BulkCopyServiceTest {

    @Test
    public void copiesActiveMemberRecordsAndSkipsInactiveMembers() {
        ObjectId srcPeriodId = new ObjectId();
        ObjectId tgtPeriodId = new ObjectId();
        ObjectId activeMemberId = new ObjectId();
        ObjectId inactiveMemberId = new ObjectId();

        Document docActive = new Document("_id", new ObjectId())
                .append("member", activeMemberId)
                .append("period", srcPeriodId)
                .append("amount", 500.0);
        Document docInactive = new Document("_id", new ObjectId())
                .append("member", inactiveMemberId)
                .append("period", srcPeriodId)
                .append("amount", 900.0);

        List<Document> inserted = new ArrayList<>();

        MongoDbUtilIntr fakeMongo = (MongoDbUtilIntr) Proxy.newProxyInstance(
                MongoDbUtilIntr.class.getClassLoader(),
                new Class<?>[]{MongoDbUtilIntr.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "findOne" -> {
                        String collection = (String) args[1];
                        Document filter = (Document) args[2];
                        if ("gsy_pys_period".equals(collection)) {
                            Object val = filter.get("value");
                            if (Integer.valueOf(202603).equals(val)) yield new Document("_id", srcPeriodId);
                            if (Integer.valueOf(202606).equals(val)) yield new Document("_id", tgtPeriodId);
                        }
                        if ("common".equals(collection) && activeMemberId.equals(filter.get("_id"))) {
                            yield new Document("_id", activeMemberId).append("status", new Document("code", "001"));
                        }
                        yield null;
                    }
                    case "find" -> List.of(docActive, docInactive);
                    case "insertOne" -> {
                        inserted.add((Document) args[2]);
                        yield null;
                    }
                    default -> null;
                });

        BulkCopyService service = new BulkCopyService(fakeMongo);

        BulkCopyService.BulkCopyResult result = service.copyCollectionPeriodData(
                "uysdb", "my_form_table", "gsy_pys_db", "gsy_pys_period", "member",
                Collections.emptyList(), "202603", "202606");

        assertFalse(result.isEmptySource());
        assertEquals(1, result.getCopiedCount());
        assertEquals(1, result.getSkippedCount());
        assertEquals(1, inserted.size());
        assertEquals(tgtPeriodId, inserted.get(0).get("period"));
        assertNull("Copied document must not keep original _id", inserted.get(0).get("_id"));
    }

    @Test
    public void rejectsSameSourceAndTargetPeriod() {
        BulkCopyService service = new BulkCopyService(null);
        try {
            service.copyCollectionPeriodData(
                    "uysdb", "tbl", null, null, null, Collections.emptyList(), "202603", "202603");
            fail("Expected BulkCopyValidationException");
        } catch (BulkCopyService.BulkCopyValidationException ex) {
            assertEquals("same_period", ex.getErrorCode());
        }
    }
}
