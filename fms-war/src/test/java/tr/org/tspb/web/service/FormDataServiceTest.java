package tr.org.tspb.web.service;

import static org.junit.Assert.*;
import static tr.org.tspb.constants.ProjectConstants.*;

import java.lang.reflect.Proxy;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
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

        MongoDbUtilIntr fakeMongo = createFakeMongo(recordDoc, new AtomicReference<>(), new AtomicReference<>());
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

        MongoDbUtilIntr fakeMongo = createFakeMongo(recordDoc, new AtomicReference<>(), new AtomicReference<>());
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

    @Test
    public void createsRecordEnforcingRequiredFieldsAndAddsAuditMetadata() {
        AtomicReference<Document> inserted = new AtomicReference<>();
        MongoDbUtilIntr fakeMongo = createFakeMongo(null, inserted, new AtomicReference<>());
        FormMetadataService metaService = new FormMetadataService(fakeMongo, null);
        FormDataService dataService = new FormDataService(fakeMongo, metaService);

        // Missing required "amount" field -> 400
        try {
            dataService.createRecord("projA", "balanceSheet", Map.of("note", "only note"), "alice", Set.of("USER"));
            fail("Expected 400 ApiException");
        } catch (ApiException ex) {
            assertEquals(400, ex.getStatus());
            assertEquals("missing_required_field", ex.getErrorCode());
        }

        // Valid payload -> creates with fresh ObjectId & audit fields
        Map<String, Object> payload = new HashMap<>();
        payload.put("amount", 1250.0);
        payload.put("note", "Q1");

        Map<String, Object> created = dataService.createRecord("projA", "balanceSheet", payload, "alice", Set.of("USER"));

        assertNotNull(created.get(MONGO_ID));
        assertTrue(ObjectId.isValid(created.get(MONGO_ID).toString()));
        assertEquals("alice", created.get("createdBy"));
        assertEquals("balanceSheet", created.get(FORMS));
        assertNotNull(inserted.get());
    }

    @Test
    public void updatesRecordStrippingReadonlyFieldsAndDeletesExistingRecord() {
        ObjectId oid = new ObjectId();
        Document existing = new Document(MONGO_ID, oid)
                .append("lockedCode", "IMMUTABLE")
                .append("amount", 100.0);
        AtomicReference<Document> updatedDoc = new AtomicReference<>();
        AtomicReference<Document> deletedFilter = new AtomicReference<>();

        MongoDbUtilIntr fakeMongo = createFakeMongo(existing, updatedDoc, deletedFilter);
        FormMetadataService metaService = new FormMetadataService(fakeMongo, null);
        FormDataService dataService = new FormDataService(fakeMongo, metaService);

        Map<String, Object> patch = new HashMap<>();
        patch.put("lockedCode", "HACKED");
        patch.put("amount", 250.0);

        Map<String, Object> result = dataService.updateRecord(
                "projA", "balanceSheet", oid.toHexString(), patch, "bob", Set.of("USER"));

        assertEquals("IMMUTABLE", result.get("lockedCode"));
        assertEquals(250.0, result.get("amount"));
        assertEquals("bob", result.get("updatedBy"));

        dataService.deleteRecord("projA", "balanceSheet", oid.toHexString(), Set.of("USER"));
        assertNotNull(deletedFilter.get());
        assertEquals(oid, deletedFilter.get().get(MONGO_ID));
    }

    private MongoDbUtilIntr createFakeMongo(
            Document recordDoc,
            AtomicReference<Document> writeCapture,
            AtomicReference<Document> deleteCapture) {
        Document projectDoc = new Document()
                .append(FORM_KEY, "projA")
                .append(CONFIG_COLLECTIONS, "cfg_projA");
        Document fieldsDoc = new Document()
                .append("amount", new Document().append(NAME, "Amount").append("required", true).append("order", 1))
                .append("lockedCode", new Document().append(NAME, "Locked").append("readonly", true).append("order", 2));
        Document formDoc = new Document()
                .append(FORM_KEY, "balanceSheet")
                .append(NAME, "Balance Sheet")
                .append(FORM_DB, "uysdb")
                .append("table", "balance_sheet")
                .append(ACCESS_CONTROL, List.of("USER"))
                .append(FORMFIELDS, fieldsDoc);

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
                    case "count" -> recordDoc != null ? 1L : 0L;
                    case "findSkipLimit" -> recordDoc != null ? List.of(recordDoc) : List.of();
                    case "insertOne" -> {
                        writeCapture.set((Document) args[2]);
                        yield null;
                    }
                    case "updateOne" -> {
                        writeCapture.set((Document) args[3]);
                        yield null;
                    }
                    case "deleteOne" -> {
                        deleteCapture.set((Document) args[2]);
                        yield null;
                    }
                    default -> null;
                });
    }
}
