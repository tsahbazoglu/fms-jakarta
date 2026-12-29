package tr.org.tspb.service;

import static tr.org.tspb.constants.ProjectConstants.FORMS;
import static tr.org.tspb.constants.ProjectConstants.HAYIR;
import static tr.org.tspb.constants.ProjectConstants.INODE;
import static tr.org.tspb.constants.ProjectConstants.MONGO_ID;
import static tr.org.tspb.constants.ProjectConstants.PERIOD;
import static tr.org.tspb.constants.ProjectConstants.RETVAL;
import static tr.org.tspb.constants.ProjectConstants.TEMPLATE;
import static tr.org.tspb.constants.ProjectConstants.UYSDB;

import com.mongodb.client.model.Filters;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import java.io.Serializable;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.text.MessageFormat;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.bson.Document;
import org.bson.types.Code;
import org.bson.types.ObjectId;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tr.org.tspb.constants.exceptions.NullNotExpectedException;
import tr.org.tspb.converter.base.SelectOneObjectIdConverter;
import tr.org.tspb.datamodel.dao.ChildFilter;
import tr.org.tspb.datamodel.dao.CtrlItems;
import tr.org.tspb.datamodel.dao.FmsFieldItems;
import tr.org.tspb.datamodel.dao.FmsForm;
import tr.org.tspb.datamodel.dao.MyField;
import tr.org.tspb.datamodel.dao.MyMap;
import tr.org.tspb.datamodel.dao.TagEvent;
import tr.org.tspb.datamodel.dp.nullobj.PlainRecordData;
import tr.org.tspb.datamodel.pojo.MyConstraintFormula;
import tr.org.tspb.datamodel.pojo.MyControlResult;
import tr.org.tspb.datamodel.tags.FmsCheck;
import tr.org.tspb.datamodel.dao.TagActionsAction;
import tr.org.tspb.util.qualifier.KeepOpenQualifier;
import tr.org.tspb.util.tools.MongoDbUtilIntr;

/**
 * Stateless, JSF-free business service encapsulating 2D table record loading,
 * child normalization, default value resolution, constraint cross-checks,
 * e-signature record lookup, and user-friendly error message formatting.
 */
@ApplicationScoped
public class TableModifyService implements Serializable {

    private static final Logger LOGGER = LoggerFactory.getLogger(TableModifyService.class);
    private static final HttpClient SHARED_HTTP_CLIENT = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5))
            .build();

    public static final String FAIL_LIST = "failList";
    public static final String SUCCESS_LIST = "successList";

    @Inject
    @KeepOpenQualifier
    private MongoDbUtilIntr mongoDbUtil;

    public TableModifyService() {
    }

    /** Constructor for unit testing. */
    public TableModifyService(MongoDbUtilIntr mongoDbUtil) {
        this.mongoDbUtil = mongoDbUtil;
    }

    /**
     * Builds the scoped MongoDB query and fetches records eligible for e-signature.
     */
    @SuppressWarnings("unchecked")
    public List<Map> queryEimzaRecords(
            FmsForm myForm,
            boolean isAdminOrViewer,
            Object loginFkSearchMap,
            Object periodValue) throws NullNotExpectedException {
        Document query = new Document();
        if (!isAdminOrViewer) {
            if (myForm.getLoginFkField() == null) {
                throw new NullNotExpectedException("login foreign key had not been set");
            }
            query.put(myForm.getLoginFkField(), loginFkSearchMap);
        }
        query.put(FORMS, myForm.getForm());
        if (myForm.getField(PERIOD) != null) {
            query.put(PERIOD, periodValue);
        }

        List<Document> docs = mongoDbUtil.find(myForm.getDb(), myForm.getTable(), query);
        List<Map> list = new ArrayList<>();
        if (docs != null) {
            list.addAll(docs);
        }
        if (list.isEmpty()) {
            throw new NullNotExpectedException("İmzalanacak kayıtlı veriniz tespit edilemedi.");
        }
        return list;
    }

    /**
     * Optionally reloads a record from MongoDB by {@code _id} and normalizes its {@code __CHILDS} list.
     */
    @SuppressWarnings("unchecked")
    public Map reloadAndNormalizeRecord(FmsForm myForm, Map record, boolean recall) {
        Map effective = record;
        if (recall && record != null && myForm != null && mongoDbUtil != null) {
            Document reloaded = mongoDbUtil.findOne(
                    myForm.getDb(),
                    myForm.getTable(),
                    new Document(MONGO_ID, record.get(MONGO_ID)));
            if (reloaded != null) {
                effective = reloaded;
            }
        }
        normalizeChildRecords(myForm, effective);
        return effective;
    }

    /**
     * Converts embedded BSON {@link Document} child rows under {@code __CHILDS} into {@link MyMap} instances.
     */
    @SuppressWarnings("unchecked")
    public void normalizeChildRecords(FmsForm myForm, Map record) {
        if (myForm == null || record == null || !myForm.isHasChildFields()) {
            return;
        }
        List listOfChilds = (List) record.get(MyMap.__CHILDS);
        List<Map> listOfMap = new ArrayList<>();
        if (listOfChilds != null) {
            for (Object child : listOfChilds) {
                if (child instanceof Document doc) {
                    MyMap myMap = new MyMap();
                    for (String key : doc.keySet()) {
                        myMap.put(key, doc.get(key));
                    }
                    listOfMap.add(myMap);
                } else if (child instanceof Map m) {
                    listOfMap.add(m);
                }
            }
        }
        record.put(MyMap.__CHILDS, listOfMap);
    }

    /**
     * Computes YPI required-field overrides when {@code is_operated == HAYIR}; returns {@code null} otherwise.
     */
    public Map<String, Boolean> buildYpiRequiredOverrideMap(Map record) {
        if (record == null || !HAYIR.equals(record.get("is_operated"))) {
            return null;
        }
        Map<String, Boolean> mapRequired = new HashMap<>();
        mapRequired.put("period", true);
        mapRequired.put("is_operated", true);
        mapRequired.put("continent", false);
        mapRequired.put("country", false);
        mapRequired.put("stock_market", false);
        mapRequired.put("clearing_house_name", false);
        mapRequired.put("trading_volume_client", false);
        mapRequired.put("trading_volume_portfolio", false);
        return mapRequired;
    }

    /**
     * Unwraps embedded {@link Document} references to their {@code _id} and applies field {@code defaultValue}s.
     */
    @SuppressWarnings("unchecked")
    public void unwrapDocumentIdsAndApplyDefaults(
            FmsForm myForm,
            MyMap crudObject,
            Document tableFilter,
            List<String> roles) {
        if (myForm == null || crudObject == null) {
            return;
        }
        for (String key : myForm.getFieldsKeySet()) {
            if (crudObject.get(key) instanceof Document doc) {
                ObjectId id = (ObjectId) doc.get(MONGO_ID);
                if (id != null) {
                    crudObject.put(key, id);
                }
            }
        }
        if (crudObject.isEmpty()) {
            return;
        }
        for (String key : myForm.getFieldsKeySet()) {
            MyField field = myForm.getField(key);
            if (field == null) {
                continue;
            }
            Object defaultValueObject = field.getDefaultValue();
            if (defaultValueObject != null && crudObject.get(key) == null) {
                if (defaultValueObject instanceof String
                        || defaultValueObject instanceof List
                        || defaultValueObject instanceof Number
                        || defaultValueObject instanceof ObjectId) {
                    crudObject.put(key, defaultValueObject);
                } else if (defaultValueObject instanceof Code codeObj && mongoDbUtil != null) {
                    Document commandResult = mongoDbUtil.runCommand(
                            myForm.getDb(), codeObj.getCode(), tableFilter, roles);
                    if (commandResult != null) {
                        crudObject.put(key, commandResult.get(RETVAL));
                    }
                }
            }
        }
    }

    /**
     * Runs configured cross-check constraint formulas for a record and partitions results into
     * {@code SUCCESS_LIST} and {@code FAIL_LIST}.
     */
    @SuppressWarnings("unchecked")
    public Map<String, List> runConstraintChecks(
            FmsForm myForm,
            MyMap crudObject,
            Document tableFilter,
            Set<String> roles,
            CtrlService ctrlService) throws Exception {
        Map<String, List> returnMap = new HashMap<>();
        returnMap.put(SUCCESS_LIST, new ArrayList<>());
        returnMap.put(FAIL_LIST, new ArrayList<>());

        CtrlItems docConstraintItems = myForm != null ? myForm.getConstraintItems() : null;
        if (docConstraintItems == null || ctrlService == null) {
            return returnMap;
        }

        String apiToken = myForm.getMyProject().getApiToken();
        String projectKey = myForm.getMyProject().getKey();

        List<Document> constraintCursor = ctrlService.createConstraintCursor(docConstraintItems, tableFilter);
        for (Document next : constraintCursor) {
            MyConstraintFormula formula = new MyConstraintFormula(next);
            Document myCrudObject = new Document(crudObject);
            myCrudObject.remove(INODE);

            ctrlService.init(myForm.getMyProject().getConfigTable());
            List<Map> resultListOfMap = ctrlService.runConstraintCrossCheck(
                    projectKey,
                    apiToken,
                    formula,
                    true,
                    new Object[]{tableFilter, roles, myCrudObject},
                    null,
                    tableFilter);

            for (Map map : resultListOfMap) {
                formula.setControlResult(new MyControlResult(map));
                if (formula.getControlResult().isResult()) {
                    returnMap.get(SUCCESS_LIST).add(formula);
                } else {
                    returnMap.get(FAIL_LIST).add(formula);
                }
            }
        }
        return returnMap;
    }

    /**
     * Builds a sanitized, user-friendly Turkish error message without leaking stack traces or technical dumps.
     */
    public String buildUserFriendlyFieldError(FmsForm myForm, String currentProcessingField, Exception ex) {
        LOGGER.error("Error processing form [{}] field [{}]",
                myForm != null ? myForm.getKey() : "unknown", currentProcessingField, ex);

        if (currentProcessingField != null && myForm != null) {
            MyField field = myForm.getField(currentProcessingField);
            String fieldName = (field != null && field.getName() != null && !field.getName().isBlank())
                    ? field.getName()
                    : (field != null && field.getShortName() != null ? field.getShortName() : currentProcessingField);
            return "'" + fieldName + "' alanı işlenirken bir hata oluştu. Lütfen girdiğiniz değerleri kontrol ediniz.";
        }

        if (myForm != null && myForm.getName() != null && !myForm.getName().isBlank()) {
            return "'" + myForm.getName() + "' formu işlenirken bir hata oluştu.";
        }

        return "Kaydetme işlemi sırasında bir hata oluştu.";
    }

    /**
     * Resolves a human-readable display string for a field value (used by PDF export).
     */
    public String resolveFieldDisplayValue(MyField myField, Object value) {
        if (value == null) {
            return "";
        }
        if (myField.getMyconverter() instanceof SelectOneObjectIdConverter && value instanceof ObjectId) {
            if (SelectOneObjectIdConverter.NULL_VALUE.equals(value)) {
                return "Lütfen Seçiniz ...";
            }
            FmsFieldItems items = myField.getItemsAsMyItems();
            Document doc = mongoDbUtil.findOne(items.getDb(), items.getTable(), new Document(MONGO_ID, value));
            if (doc == null) {
                return String.format("no record regarding to %s", value.toString());
            }
            StringBuilder sb = new StringBuilder();
            for (String key : items.getView()) {
                Object part = doc.get(key);
                if (part != null) {
                    sb.append(part.toString());
                }
                sb.append(" - ");
            }
            return sb.toString();
        }
        return value.toString();
    }

    /**
     * Fetches the first document of the form's collection (used by JSON viewer mode).
     */
    public Document findFirstDocument(FmsForm myForm) {
        if (myForm == null) {
            return null;
        }
        return mongoDbUtil.findOne(myForm.getDb(), myForm.getTable(), new Document());
    }

    /**
     * Evaluates a form's configured {@code funcNote} either via {@code findOne} or {@code runCommand}.
     */
    public String evaluateFormFuncNote(FmsForm myForm, Document filter, boolean viaCommand) {
        if (myForm == null || myForm.getFuncNote() == null) {
            return null;
        }
        Document commandResult = viaCommand
                ? mongoDbUtil.runCommand(myForm.getDb(), myForm.getFuncNote(), filter)
                : mongoDbUtil.findOne(myForm.getDb(), myForm.getFuncNote(), filter);
        return commandResult != null ? commandResult.getString(RETVAL) : null;
    }

    /**
     * Queries active organizations in {@code uysdb.dataBankOrganizationStatus} for cross-check batching.
     */
    public List<Document> findDataBankOrgStatuses(Object period, Object template) {
        Document query = new Document("status.code", "001")
                .append(PERIOD, period)
                .append(TEMPLATE, template);
        List<Document> result = mongoDbUtil.find(UYSDB, "dataBankOrganizationStatus", query);
        return result != null ? result : Collections.emptyList();
    }

    /**
     * Executes additional action hooks (command + conditional upsert/update/copy operations).
     */
    public void executeAdditionalAction(
            TagActionsAction fmsAction,
            Document filter,
            Set<String> roles,
            MyMap crudObject) {
        if (fmsAction == null || !fmsAction.isEnable()) {
            return;
        }
        if (fmsAction.getActionFunc() != null) {
            mongoDbUtil.runCommand(fmsAction.getDb(), fmsAction.getActionFunc(), filter, roles);
        }
        if (fmsAction.getOperations() != null) {
            List<FmsCheck> fmsChecks = fmsAction.getCheckList();
            Boolean ifcase = null;
            if (fmsChecks != null) {
                for (FmsCheck fmsCheck : fmsChecks) {
                    ifcase = (ifcase == null) ? fmsCheck.execute() : ifcase && fmsCheck.execute();
                }
            }
            for (TagActionsAction.Operation operation : fmsAction.getOperations()) {
                if (ifcase == null || operation.getIfcase() == ifcase) {
                    switch (operation.getOp()) {
                        case "upsert":
                            mongoDbUtil.upsertOne(operation.getDb(), operation.getTable(), operation.getFilter(), operation.getSet());
                            break;
                        case "update":
                            mongoDbUtil.updateMany(operation.getDb(), operation.getTable(), operation.getFilter(), operation.getSet());
                            break;
                        case "copy":
                            Document doc = mongoDbUtil.findOne(operation.getDb(), operation.getTable(), operation.getFilter());
                            if (doc != null && crudObject != null) {
                                doc.remove(MONGO_ID);
                                crudObject.clear();
                                crudObject.putAll(doc);
                            }
                            break;
                        default:
                            break;
                    }
                }
            }
        }
    }

    /**
     * Populates autocomplete default records on a freshly initialized {@link MyMap}.
     */
    public void populateAutoCompleteDefaults(FmsForm myForm, MyMap crudObject) {
        if (myForm == null || crudObject == null || myForm.getFieldsAsList() == null) {
            return;
        }
        for (MyField myField : myForm.getFieldsAsList()) {
            if (myField != null && myField.isAutoComplete()) {
                FmsFieldItems myItems = myField.getItemsAsMyItems();
                if (myItems != null) {
                    Document doc = mongoDbUtil.findOne(myItems.getDb(), myItems.getTable(), Filters.eq(MONGO_ID, myField.getKey()));
                    crudObject.put(myField.getKey(), PlainRecordData.getPlainRecord(doc, myItems));
                }
            }
        }
    }

    /**
     * Ensures all configured unique indexes exist for the form's MongoDB collection.
     */
    public void ensureUniqueIndexes(FmsForm myForm) {
        if (myForm == null || myForm.getUniqueIndexList() == null) {
            return;
        }
        for (Object obj : myForm.getUniqueIndexList()) {
            if (obj instanceof Document dbo) {
                mongoDbUtil.createIndexUnique(myForm, dbo);
            }
        }
    }

    /**
     * Executes a form's {@code norecord} action (either command or upsert operations).
     */
    public void executeNorecordAction(FmsForm myForm, Document expandedSearchObject) throws Exception {
        String code = myForm.getMyActions().getNorecordAction().getEnableResult().getMyaction();
        List<TagActionsAction.Operation> list = myForm.getMyActions().getNorecordAction().getOperations();

        if (code != null) {
            for (MyField myField : myForm.getAutosetFields()) {
                if (expandedSearchObject.get(myField.getKey()) == null
                        || SelectOneObjectIdConverter.NULL_VALUE.equals(expandedSearchObject.get(myField.getKey()))) {
                    throw new Exception(MessageFormat.format("arama kriterlerinde {0} belirsiz.", myField.getKey()));
                }
            }
            mongoDbUtil.runCommand(myForm.getDb(), code, expandedSearchObject, null);
        } else if (list != null) {
            for (TagActionsAction.Operation operation : list) {
                if ("upsert".equals(operation.getOp())) {
                    mongoDbUtil.upsertOne(operation.getDb(), operation.getTable(), operation.getFilter(), operation.getSet());
                }
            }
        }
    }

    /**
     * Loads referenced chip documents by their {@link ObjectId}s.
     */
    public List<Document> findDocumentsByIds(String db, String collection, List<ObjectId> ids) {
        if (ids == null || ids.isEmpty()) {
            return Collections.emptyList();
        }
        List<Document> docs = mongoDbUtil.find(db, collection, Filters.in(MONGO_ID, ids));
        return docs != null ? docs : Collections.emptyList();
    }

    /**
     * Fetches an autocomplete reference document by {@code _id}.
     */
    public Document findAutoCompleteDocument(FmsFieldItems myItems, Object id) {
        if (myItems == null || id == null) {
            return null;
        }
        return mongoDbUtil.findOne(myItems.getDb(), myItems.getTable(), Filters.eq(MONGO_ID, id));
    }

    /**
     * Executes pre-delete trigger, child cascade/guard checks, record deletion, and post-delete
     * webhook/trigger for a 2D table record.
     */
    public void deleteTableRecord(
            FmsForm myForm,
            ObjectId objectId,
            Document expandedToBeDeleted,
            List<String> roles,
            Object memberId,
            Object periodId) throws Exception {
        if (myForm == null || objectId == null) {
            return;
        }

        mongoDbUtil.trigger(expandedToBeDeleted, myForm.getEventPreDelete(), roles);

        if (myForm.getDeleteChildsOnDelete()) {
            for (ChildFilter childFilter : myForm.getChilds()) {
                mongoDbUtil.deleteMany(childFilter.getDb(), childFilter.getTable(),
                        new Document(childFilter.getFieldKey(), objectId));
            }
        } else {
            for (ChildFilter childFilter : myForm.getChilds()) {
                if (mongoDbUtil.findOne(childFilter.getDb(), childFilter.getTable(),
                        Filters.eq(childFilter.getFieldKey(), objectId)) != null) {
                    throw new Exception(childFilter.print(objectId));
                }
            }
        }

        mongoDbUtil.deleteMany(myForm.getDb(), myForm.getTable(), new Document(MONGO_ID, objectId));

        TagEvent postDelete = myForm.getEventPostDelete();
        if (postDelete != null && TagEvent.TagEventType.externalApi.equals(postDelete.getType())) {
            String memberIdAsStr = memberId instanceof ObjectId oid ? oid.toHexString() : String.valueOf(memberId);
            String periodIdAsStr = periodId instanceof ObjectId oid ? oid.toHexString() : String.valueOf(periodId);

            Document payload = new Document()
                    .append("member", memberIdAsStr)
                    .append("period", periodIdAsStr)
                    .append("table", myForm.getTable());
            String targetUrl = "http://localhost:8080" + postDelete.getUri();
            try {
                HttpRequest request = HttpRequest.newBuilder()
                        .uri(URI.create(targetUrl))
                        .timeout(Duration.ofSeconds(15))
                        .header("Content-Type", "application/json")
                        .header("X-API-KEY", String.valueOf(myForm.getMyProject().getApiToken()))
                        .header("X-API-PROJECT", String.valueOf(myForm.getMyProject().getKey()))
                        .POST(HttpRequest.BodyPublishers.ofString(payload.toJson(), StandardCharsets.UTF_8))
                        .build();
                HttpResponse<String> response = SHARED_HTTP_CLIENT.send(
                        request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
                if (response.statusCode() != 200) {
                    LOGGER.warn("Post-delete webhook {} returned HTTP {}", targetUrl, response.statusCode());
                }
            } catch (Exception ex) {
                LOGGER.error("Failed invoking post-delete webhook {}: {}", targetUrl, ex.getMessage(), ex);
            }
        } else {
            mongoDbUtil.trigger(expandedToBeDeleted, postDelete, roles);
        }
    }
}
