package tr.org.tspb.web.service;

import static org.junit.Assert.*;
import static tr.org.tspb.constants.ProjectConstants.*;

import java.lang.reflect.Proxy;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import org.bson.Document;
import org.bson.types.ObjectId;
import org.junit.Test;
import tr.org.tspb.util.tools.MongoDbUtilIntr;
import tr.org.tspb.web.api.ApiException;
import tr.org.tspb.web.api.v1.dto.FreeFormRecordDto;
import tr.org.tspb.web.api.v1.dto.PagedRecordsDto;

public class FreeDesignServiceTest {

    @Test
    public void listsCommonRecordsAndLoadsRecordWithLicensesAndDeletesAttachment() {
        ObjectId commonId = new ObjectId();
        ObjectId licenseId = new ObjectId();
        ObjectId fileId = new ObjectId();

        Document commonDoc = new Document()
                .append(MONGO_ID, commonId)
                .append(FreeDesignService.FIELD_GROUP, FreeDesignService.FIELD_GROUP_COMMON)
                .append(FreeDesignService.JOIN_ID, 42)
                .append("title", "Company License");
        Document licenseDoc = new Document()
                .append(MONGO_ID, licenseId)
                .append(FreeDesignService.FIELD_GROUP, FreeDesignService.FIELD_GROUP_LICENSE)
                .append(FreeDesignService.JOIN_ID, 42)
                .append("licenseType", "BROKER");

        AtomicReference<ObjectId> removedFile = new AtomicReference<>();

        Document projectDoc = new Document()
                .append(FORM_KEY, "projFree")
                .append(CONFIG_COLLECTIONS, "cfg_projFree");
        Document formDoc = new Document()
                .append(FORM_KEY, "freeForm1")
                .append(NAME, "Free Form")
                .append(FORM_DB, "uysdb")
                .append("table", "free_records")
                .append(ACCESS_CONTROL, List.of("USER"));

        MongoDbUtilIntr fakeMongo = (MongoDbUtilIntr) Proxy.newProxyInstance(
                MongoDbUtilIntr.class.getClassLoader(),
                new Class<?>[]{MongoDbUtilIntr.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "findOne" -> {
                        String collection = (String) args[1];
                        if (CFG_TABLE_PROJECT.equals(collection)) yield projectDoc;
                        if ("cfg_projFree".equals(collection)) yield formDoc;
                        if ("free_records".equals(collection)) yield commonDoc;
                        yield null;
                    }
                    case "count" -> 1L;
                    case "findSkipLimit" -> List.of(commonDoc);
                    case "find" -> List.of(licenseDoc);
                    case "removeFile" -> {
                        removedFile.set((ObjectId) args[1]);
                        yield null;
                    }
                    default -> null;
                });

        FormMetadataService metaService = new FormMetadataService(fakeMongo, null);
        FormDataService dataService = new FormDataService(fakeMongo, metaService);
        FreeDesignService service = new FreeDesignService(fakeMongo, metaService, dataService);

        PagedRecordsDto page = service.listCommonRecords("projFree", "freeForm1", Set.of("USER"), 0, 20);
        assertEquals(1L, page.getTotal());
        assertEquals(commonId.toHexString(), page.getItems().get(0).get(MONGO_ID));

        FreeFormRecordDto full = service.getRecordWithLicenses("projFree", "freeForm1", commonId.toHexString(), Set.of("USER"));
        assertEquals(commonId.toHexString(), full.getId());
        assertEquals("Company License", full.getCommon().get("title"));
        assertEquals(1, full.getLicenses().size());
        assertEquals("BROKER", full.getLicenses().get(0).get("licenseType"));

        service.deleteAttachment(fileId.toHexString());
        assertEquals(fileId, removedFile.get());
    }

    @Test
    public void rejectsInvalidFileId() {
        FreeDesignService service = new FreeDesignService(null, null, null);
        try {
            service.deleteAttachment("not-an-objectid");
            fail("Expected 400 ApiException");
        } catch (ApiException ex) {
            assertEquals(400, ex.getStatus());
            assertEquals("invalid_file_id", ex.getErrorCode());
        }
    }
}
