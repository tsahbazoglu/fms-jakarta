package tr.org.tspb.web.service;

import static org.junit.Assert.*;
import static tr.org.tspb.constants.ProjectConstants.*;

import java.lang.reflect.Proxy;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.bson.Document;
import org.bson.types.ObjectId;
import org.junit.Test;
import tr.org.tspb.util.tools.MongoDbUtilIntr;
import tr.org.tspb.web.api.ApiException;
import tr.org.tspb.web.api.v1.dto.PagedRecordsDto;

public class FormDataServiceTest {

    @Test
    public void listsPaginatedRecordsAndSanitizesBsonTypes() {
        ObjectId oid = new ObjectId();
        Date now = new Date();
        Document recordDoc = new Document()
                .append(MONGO_ID, oid)
                .append("title", "Q1 Report")
                .append("createdAt", now)
                .append("nested", new Document("refId", oid));

        MongoDbUtilIntr fakeMongo = createFakeMongo(recordDoc);
        FormMetadataService metaService = new FormMetadataService(fakeMongo, null);
        FormDataService dataService = new FormDataService(fakeMongo, metaService);

        PagedRecordsDto page = dataService.listRecords("projA", "balanceSheet", Set.of("USER"), -5, 500);

        assertEquals("projA", page.getProjectKey());
        assertEquals("balanceSheet", page.getFormKey());
        assertEquals(0, page.getSkip());
        assertEquals(FormDataService.MAX_LIMIT, page.getLimit());
        assertEquals(1L, page.getTotal());
        assertEquals(1, page.getItems().size());

        Map<String, Object> item = page.getItems().get(0);
        assertEquals(oid.toHexString(), item.get(MONGO_ID));
        assertEquals("Q1 Report", item.get("title"));
        assertEquals(now.toInstant().toString(), item.get("createdAt"));
        @SuppressWarnings("unchecked")
        Map<String, Object> nested = (Map<String, Object>) item.get("nested");
        assertEquals(oid.toHexString(), nested.get("refId"));
    }

    @Test
    public void fetchesSingleRecordByIdAndRejectsInvalidObjectId() {
        ObjectId oid = new ObjectId();
        Document recordDoc = new Document(MONGO_ID, oid).append("name", "Row 1");

        MongoDbUtilIntr fakeMongo = createFakeMongo(recordDoc);
        FormMetadataService metaService = new FormMetadataService(fakeMongo, null);
        FormDataService dataService = new FormDataService(fakeMongo, metaService);

        Map<String, Object> found = dataService.getRecordById("projA", "balanceSheet", oid.toHexString(), Set.of("USER"));
        assertEquals(oid.toHexString(), found.get(MONGO_ID));
        assertEquals("Row 1", found.get("name"));

        try {
            dataService.getRecordById("projA", "balanceSheet", "not-an-objectid", Set.of("USER"));
            fail("Expected 400 ApiException");
        } catch (ApiException ex) {
            assertEquals(400, ex.getStatus());
            assertEquals("invalid_record_id", ex.getErrorCode());
        }
    }

    private MongoDbUtilIntr createFakeMongo(Document recordDoc) {
        Document projectDoc = new Document()
                .append(FORM_KEY, "projA")
                .append(CONFIG_COLLECTIONS, "cfg_projA");
        Document formDoc = new Document()
                .append(FORM_KEY, "balanceSheet")
                .append(NAME, "Balance Sheet")
                .append(FORM_DB, "uysdb")
                .append("table", "balance_sheet")
                .append(ACCESS_CONTROL, List.of("USER"));

        return (MongoDbUtilIntr) Proxy.newProxyInstance(
                MongoDbUtilIntr.class.getClassLoader(),
                new Class<?>[]{MongoDbUtilIntr.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "findOne" -> {
                        String collection = (String) args[1];
                        if (CFG_TABLE_PROJECT.equals(collection)) yield projectDoc;
                        if ("cfg_projA".equals(collection)) yield formDoc;
                        if ("balance_sheet".equals(collection)) yield recordDoc;
                        yield null;
                    }
                    case "count" -> 1L;
                    case "findSkipLimit" -> List.of(recordDoc);
                    default -> null;
                });
    }
}
