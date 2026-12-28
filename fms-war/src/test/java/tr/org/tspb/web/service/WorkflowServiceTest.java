package tr.org.tspb.web.service;

import static org.junit.Assert.*;

import java.lang.reflect.Proxy;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import org.bson.Document;
import org.bson.types.ObjectId;
import org.junit.Test;
import tr.org.tspb.service.WorkflowService;
import tr.org.tspb.util.tools.MongoDbUtilIntr;

public class WorkflowServiceTest {

    @Test
    public void readsWorkflowStateAndRecordsTransitionWithHistoryPush() {
        ObjectId oid = new ObjectId();
        Document existing = new Document("_id", oid)
                .append(WorkflowService.SM_STATE, "DRAFT")
                .append(WorkflowService.WF_HISTORY, List.of(
                        new Document(WorkflowService.SM_STATE, "DRAFT").append(WorkflowService.SM_TRIGGER, "START")));

        AtomicReference<Document> updatedDoc = new AtomicReference<>();
        AtomicReference<Document> pushedDoc = new AtomicReference<>();

        MongoDbUtilIntr fakeMongo = (MongoDbUtilIntr) Proxy.newProxyInstance(
                MongoDbUtilIntr.class.getClassLoader(),
                new Class<?>[]{MongoDbUtilIntr.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "findOne" -> existing;
                    case "updateOne" -> {
                        updatedDoc.set((Document) args[3]);
                        yield null;
                    }
                    case "updatePush" -> {
                        pushedDoc.set((Document) args[3]);
                        yield null;
                    }
                    default -> null;
                });

        WorkflowService service = new WorkflowService(fakeMongo);

        Document state = service.getWorkflowState("uysdb", "orders", oid);
        assertTrue(state.getBoolean("started"));
        assertEquals("DRAFT", state.getString("currentState"));
        assertEquals(1, service.getHistory("uysdb", "orders", oid).size());

        Document transition = service.recordTransition("uysdb", "orders", oid, "APPROVED", "APPROVE", "OK");
        assertEquals("DRAFT", transition.get(WorkflowService.SM_PRE_STATE));
        assertEquals("APPROVED", transition.get(WorkflowService.SM_STATE));
        assertEquals("APPROVE", transition.get(WorkflowService.SM_TRIGGER));
        assertNotNull(updatedDoc.get());
        assertNotNull(pushedDoc.get().get(WorkflowService.WF_HISTORY));
    }
}
