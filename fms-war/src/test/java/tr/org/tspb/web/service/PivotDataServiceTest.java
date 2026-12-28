package tr.org.tspb.web.service;

import static org.junit.Assert.*;
import static tr.org.tspb.constants.ProjectConstants.FORMS;
import static tr.org.tspb.constants.ProjectConstants.MONGO_ID;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.bson.Document;
import org.bson.types.ObjectId;
import org.junit.Test;
import tr.org.tspb.service.PivotDataService;
import tr.org.tspb.util.tools.MongoDbUtilIntr;

public class PivotDataServiceTest {

    @Test
    public void queriesMatrixAndUpsertsPivotCells() {
        ObjectId cellId = new ObjectId();
        ObjectId periodId = new ObjectId();
        Document cellDoc = new Document()
                .append(MONGO_ID, cellId)
                .append(FORMS, "pivotForm1")
                .append("period", periodId)
                .append("rowKey", "R1")
                .append("colKey", "C1")
                .append("val", 42.5);

        List<Document> upserted = new ArrayList<>();
        MongoDbUtilIntr fakeMongo = (MongoDbUtilIntr) Proxy.newProxyInstance(
                MongoDbUtilIntr.class.getClassLoader(),
                new Class<?>[]{MongoDbUtilIntr.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "find" -> List.of(cellDoc);
                    case "upsertOne" -> {
                        upserted.add((Document) args[3]);
                        yield null;
                    }
                    default -> null;
                });

        PivotDataService service = new PivotDataService(fakeMongo);

        Map<String, Object> matrix = service.queryMatrix(
                "uysdb", "pivot_tbl", "pivotForm1",
                List.of("colKey"), List.of("rowKey"), List.of("period"), List.of("val"),
                Map.of("period", periodId.toHexString()));

        assertEquals(1, matrix.get("totalCells"));
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> cells = (List<Map<String, Object>>) matrix.get("cells");
        assertEquals(cellId.toHexString(), cells.get(0).get(MONGO_ID));

        int saved = service.saveCells(
                "uysdb", "pivot_tbl", "pivotForm1",
                Map.of("period", periodId.toHexString()),
                List.of("colKey", "rowKey"),
                List.of(Map.of("colKey", "C1", "rowKey", "R1", "val", 99.0)),
                "alice");

        assertEquals(1, saved);
        assertEquals(1, upserted.size());
        assertEquals(periodId, upserted.get(0).get("period"));
        assertEquals("alice", upserted.get(0).get("updatedBy"));
    }
}
