package tr.org.tspb.service;

import static tr.org.tspb.constants.ProjectConstants.FORMS;
import static tr.org.tspb.constants.ProjectConstants.HAYIR;
import static tr.org.tspb.constants.ProjectConstants.INODE;
import static tr.org.tspb.constants.ProjectConstants.MONGO_ID;
import static tr.org.tspb.constants.ProjectConstants.PERIOD;
import static tr.org.tspb.constants.ProjectConstants.RETVAL;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import java.io.Serializable;
import java.util.ArrayList;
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
import tr.org.tspb.datamodel.dao.CtrlItems;
import tr.org.tspb.datamodel.dao.FmsForm;
import tr.org.tspb.datamodel.dao.MyField;
import tr.org.tspb.datamodel.dao.MyMap;
import tr.org.tspb.datamodel.pojo.MyConstraintFormula;
import tr.org.tspb.datamodel.pojo.MyControlResult;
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
}
