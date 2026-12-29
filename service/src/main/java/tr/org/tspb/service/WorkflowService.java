package tr.org.tspb.service;

import static tr.org.tspb.constants.ProjectConstants.MONGO_ID;
import static tr.org.tspb.constants.ProjectConstants.RETVAL;

import com.mongodb.client.model.Filters;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.bson.Document;
import org.bson.conversions.Bson;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tr.org.tspb.datamodel.pojo.MyCommandResult;
import tr.org.tspb.datamodel.wf.MyRule;
import tr.org.tspb.util.qualifier.KeepOpenQualifier;
import tr.org.tspb.util.tools.MongoDbUtilIntr;

/**
 * Headless, stateless service managing record workflow state persistence,
 * transition history ({@code wfHistory}), and rule command evaluation results.
 * <p>
 * Shared by both {@code WorkFlowCtrl} (JSF bridge in {@code workflow}) and
 * {@code WorkflowResource} (REST API in {@code fms-war}).
 */
@ApplicationScoped
public class WorkflowService {

    private static final Logger LOGGER = LoggerFactory.getLogger(WorkflowService.class);

    public static final String SM_RESULT = "smResult";
    public static final String SM_TRIGGER = "smTrigger";
    public static final String SM_TRIGGER_DATE = "smTriggerDate";
    public static final String SM_PRE_STATE = "smPreState";
    public static final String SM_STATE = "smState";
    public static final String WF_HISTORY = "wfHistory";

    @Inject
    @KeepOpenQualifier
    private MongoDbUtilIntr mongoDbUtil;

    public WorkflowService() {
    }

    /** Constructor for unit testing. */
    public WorkflowService(MongoDbUtilIntr mongoDbUtil) {
        this.mongoDbUtil = mongoDbUtil;
    }

    /**
     * Reads the chronological workflow transition history ({@code wfHistory}) for a record.
     */
    public List<Document> getHistory(String db, String table, Object recordId) {
        if (db == null || table == null || recordId == null) {
            return Collections.emptyList();
        }
        Document doc = mongoDbUtil.findOne(db, table, Filters.eq(MONGO_ID, recordId));
        if (doc == null) {
            return Collections.emptyList();
        }
        return doc.getList(WF_HISTORY, Document.class, new ArrayList<>());
    }

    /**
     * Loads the current workflow state and history for a record, or {@code null} if record not found.
     */
    public Document getWorkflowState(String db, String table, Object recordId) {
        if (db == null || table == null || recordId == null) {
            return null;
        }
        Document doc = mongoDbUtil.findOne(db, table, Filters.eq(MONGO_ID, recordId));
        if (doc == null) {
            return null;
        }
        String currentState = doc.getString(SM_STATE);
        List<Document> history = doc.getList(WF_HISTORY, Document.class, new ArrayList<>());

        return new Document()
                .append("started", currentState != null && !currentState.isBlank())
                .append("currentState", currentState)
                .append("previousState", doc.get(SM_PRE_STATE))
                .append("lastTrigger", doc.get(SM_TRIGGER))
                .append("lastTriggerDate", doc.get(SM_TRIGGER_DATE))
                .append("lastResult", doc.get(SM_RESULT))
                .append(WF_HISTORY, history);
    }

    /**
     * Persists a workflow state transition on the target record and appends an entry to {@code wfHistory}.
     */
    public Document recordTransition(
            String db,
            String table,
            Object recordId,
            String newState,
            String trigger,
            String resultMessage) {
        if (db == null || table == null || recordId == null) {
            throw new IllegalArgumentException("Database, table, and recordId are required");
        }
        if (newState == null || newState.isBlank()) {
            throw new IllegalArgumentException("Target state is required");
        }
        if (trigger == null || trigger.isBlank()) {
            throw new IllegalArgumentException("Trigger is required");
        }

        Bson filter = Filters.eq(MONGO_ID, recordId);
        Document existing = mongoDbUtil.findOne(db, table, filter);
        if (existing == null) {
            return null;
        }

        Date now = new Date();
        Document update = new Document()
                .append(SM_PRE_STATE, existing.get(SM_STATE))
                .append(SM_STATE, newState)
                .append(SM_TRIGGER, trigger)
                .append(SM_TRIGGER_DATE, now)
                .append(SM_RESULT, resultMessage);

        mongoDbUtil.updateOne(db, table, filter, update);
        mongoDbUtil.updatePush(db, table, filter, new Document(WF_HISTORY, update));

        LOGGER.info("Recorded workflow transition on {}.{} [{}]: {} -> {} via [{}]",
                db, table, recordId, existing.get(SM_STATE), newState, trigger);
        return update;
    }

    /**
     * Parses a MongoDB command evaluation document into a {@link MyCommandResult}.
     */
    public MyCommandResult parseControlResult(Document commandResult) {
        Object retval = commandResult != null ? commandResult.get(RETVAL) : null;
        boolean result = Boolean.TRUE.equals(retval);
        String msg = result ? "Kısıtlayıcı Kontrol Yok" : "Veri Eksikliğini Düzeltiniz";
        if (retval instanceof Document doc) {
            result = Boolean.TRUE.equals(doc.get("result"));
            Object msgObj = doc.get("msg");
            msg = msgObj != null ? msgObj.toString() : "";
        }
        return new MyCommandResult(result, msg);
    }

    /**
     * Fetches a single record document by {@code _id} for workflow state inspection.
     */
    public Document findRecord(String db, String table, Object recordId) {
        if (db == null || table == null || recordId == null) {
            return null;
        }
        return mongoDbUtil.findOne(db, table, Filters.eq(MONGO_ID, recordId));
    }

    /**
     * Evaluates a workflow rule's MongoDB control function against the record and caller roles.
     */
    public MyCommandResult evaluateRuleCommand(MyRule myRule, Map crudObject, Set<String> roles) {
        Document commandResult = mongoDbUtil.runCommand(
                "test",
                myRule.getControlFunc().getCode(),
                crudObject,
                roles);
        return parseControlResult(commandResult);
    }

    /**
     * Exposes the underlying {@link MongoDbUtilIntr} for state-machine action factories.
     */
    public MongoDbUtilIntr getMongoDbUtil() {
        return mongoDbUtil;
    }
}
