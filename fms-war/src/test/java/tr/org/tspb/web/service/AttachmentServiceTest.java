package tr.org.tspb.web.service;

import static org.junit.Assert.*;
import static tr.org.tspb.constants.ProjectConstants.CRUD_OBJECT_ID;

import java.io.ByteArrayInputStream;
import java.lang.reflect.Proxy;
import java.util.concurrent.atomic.AtomicReference;
import org.bson.Document;
import org.bson.types.ObjectId;
import org.junit.Test;
import tr.org.tspb.service.AttachmentService;
import tr.org.tspb.util.tools.MongoDbUtilIntr;

public class AttachmentServiceTest {

    @Test
    public void uploadsSanitizedFilenameAndDeletesById() {
        ObjectId recordId = new ObjectId();
        ObjectId createdId = new ObjectId();
        AtomicReference<String> capturedName = new AtomicReference<>();
        AtomicReference<Document> capturedMeta = new AtomicReference<>();
        AtomicReference<ObjectId> deletedId = new AtomicReference<>();

        MongoDbUtilIntr fakeMongo = (MongoDbUtilIntr) Proxy.newProxyInstance(
                MongoDbUtilIntr.class.getClassLoader(),
                new Class<?>[]{MongoDbUtilIntr.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "createFile" -> {
                        capturedName.set((String) args[1]);
                        capturedMeta.set((Document) args[3]);
                        yield createdId;
                    }
                    case "removeFile" -> {
                        deletedId.set((ObjectId) args[1]);
                        yield null;
                    }
                    default -> null;
                });

        AttachmentService service = new AttachmentService(fakeMongo);

        AttachmentService.AttachmentInfo info = service.uploadAttachment(
                recordId, "form1", "Form One", "alice", "../../secret/report.pdf",
                new ByteArrayInputStream("pdf-bytes".getBytes()));

        assertEquals(createdId.toHexString(), info.getId());
        assertEquals("report.pdf", info.getFileName());
        assertEquals("report.pdf", capturedName.get());
        assertEquals(recordId, capturedMeta.get().get(CRUD_OBJECT_ID));

        service.deleteAttachment(createdId);
        assertEquals(createdId, deletedId.get());
    }
}
