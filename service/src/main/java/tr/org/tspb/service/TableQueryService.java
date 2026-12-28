package tr.org.tspb.service;

import static tr.org.tspb.constants.ProjectConstants.CALCULATE;
import static tr.org.tspb.constants.ProjectConstants.COLLECTION;
import static tr.org.tspb.constants.ProjectConstants.FORM_DB;
import static tr.org.tspb.constants.ProjectConstants.HAYIR;
import static tr.org.tspb.constants.ProjectConstants.MESSAGE;
import static tr.org.tspb.constants.ProjectConstants.MONGO_ID;
import static tr.org.tspb.constants.ProjectConstants.PERIOD;
import static tr.org.tspb.constants.ProjectConstants.QUERY;
import static tr.org.tspb.constants.ProjectConstants.RETURN_KEY;
import static tr.org.tspb.constants.ProjectConstants.SHARE_AMOUNT;
import static tr.org.tspb.constants.ProjectConstants.STYLE;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import org.bson.Document;
import org.bson.conversions.Bson;
import tr.org.tspb.constants.exceptions.NullNotExpectedException;
import tr.org.tspb.datamodel.dao.FmsForm;
import tr.org.tspb.datamodel.dao.MyField;
import tr.org.tspb.datamodel.dao.MyFieldReportComparator;
import tr.org.tspb.util.qualifier.KeepOpenQualifier;
import tr.org.tspb.util.tools.MongoDbUtilIntr;

/**
 * Stateless, JSF-free service encapsulating 2D table view querying, count validation,
 * level-two access checks, visible column resolution, and calculated summary rows.
 * <p>
 * Shared by JSF 2D table bridges ({@code FmsTableView}, {@code TwoDimViewCtrl})
 * and API layers.
 */
@ApplicationScoped
public class TableQueryService implements Serializable {

    @Inject
    @KeepOpenQualifier
    private MongoDbUtilIntr mongoDbUtil;

    public TableQueryService() {
    }

    /** Constructor for unit testing. */
    public TableQueryService(MongoDbUtilIntr mongoDbUtil) {
        this.mongoDbUtil = mongoDbUtil;
    }

    public record LevelTwoAccessResult(boolean blocked, String infoMessage) {
        public static LevelTwoAccessResult allowed() {
            return new LevelTwoAccessResult(false, null);
        }
    }

    /**
     * Evaluates optional {@code accessControlLevelTwo} rules configured on a form.
     */
    public LevelTwoAccessResult evaluateLevelTwoAccess(FmsForm myForm) {
        if (myForm == null || myForm.getAccessControlLevelTwo() == null || mongoDbUtil == null) {
            return LevelTwoAccessResult.allowed();
        }
        Document accessControlLevelTwo = myForm.getAccessControlLevelTwo();
        String db = (String) accessControlLevelTwo.get(FORM_DB);
        String collection = (String) accessControlLevelTwo.get(COLLECTION);
        String returnKey = (String) accessControlLevelTwo.get(RETURN_KEY);
        Document message = (Document) accessControlLevelTwo.get(MESSAGE);
        Document query = (Document) accessControlLevelTwo.get(QUERY);

        query = mongoDbUtil.replaceToDollar(query);
        Document result = mongoDbUtil.findOne(db, collection, query);

        if (result == null) {
            String msg = message != null ? (String) message.get("norecord") : null;
            return new LevelTwoAccessResult(true, msg);
        }

        String returnValue = (String) result.get(returnKey);
        if (HAYIR.equals(returnValue)) {
            String msg = message != null ? (String) message.get("noresponse") : null;
            return new LevelTwoAccessResult(false, msg);
        }

        return LevelTwoAccessResult.allowed();
    }

    /**
     * Resolves and sorts report-rendered columns visible to the caller's roles.
     */
    public List<MyField> resolveVisibleColumns(FmsForm myForm, Predicate<String> hasRole) {
        List<MyField> columnList = new ArrayList<>();
        if (myForm != null && myForm.getFieldsKeySet() != null) {
            for (String key : myForm.getFieldsKeySet()) {
                MyField myField = myForm.getField(key);
                if (myField == null || !myField.isReportRendered()) {
                    continue;
                }
                String accesscontrol = myField.getAccesscontrol();
                String visibleValue = myField.getVisible();
                if (accesscontrol == null && visibleValue == null) {
                    continue;
                }
                boolean allowed = (accesscontrol != null && hasRole.test(accesscontrol))
                        || (visibleValue != null && hasRole.test(visibleValue));
                if (allowed) {
                    columnList.add(myField);
                }
            }
        }
        columnList.sort(new MyFieldReportComparator());
        return columnList;
    }

    /**
     * Loads a lazy-paginated slice of 2D table records and enriches calculated forms (e.g. {@code OY}).
     */
    @SuppressWarnings("unchecked")
    public List<Map> findLazyData(
            FmsForm myForm,
            Map filter,
            int startRow,
            int maxResults,
            Map sortMap) throws NullNotExpectedException {
        if (myForm == null || myForm.getKey() == null) {
            return Collections.emptyList();
        }

        Map effectiveSort = sortMap;
        if (effectiveSort == null && myForm.getDefaultSortField() != null) {
            effectiveSort = new LinkedHashMap(myForm.getDefaultSortField());
        }

        List<Map> list = mongoDbUtil.find(
                myForm,
                myForm.getTable(),
                filter,
                null,
                startRow,
                maxResults,
                effectiveSort,
                null);

        if (list == null) {
            return Collections.emptyList();
        }

        if ("OY".equals(myForm.getForm())) {
            appendOwnershipSummaryRow(myForm, list);
        }

        return list;
    }

    /**
     * Counts matching 2D table records after validating member foreign-key configuration.
     */
    @SuppressWarnings("unchecked")
    public int findDataCount(FmsForm myForm, Map filter, boolean isAdminOrViewer)
            throws NullNotExpectedException {
        if (!isAdminOrViewer && myForm.getLoginFkField() == null) {
            throw new NullNotExpectedException("login foreign key had not been set");
        }
        Bson bsonFilter = filter instanceof Bson b
                ? b
                : (filter != null ? new Document(filter) : new Document());
        return (int) mongoDbUtil.count(myForm.getDb(), myForm.getTable(), bsonFilter);
    }

    @SuppressWarnings("unchecked")
    private void appendOwnershipSummaryRow(FmsForm myForm, List<Map> list) {
        double sum = 0D;
        for (Map<String, Object> map : list) {
            Object obj = map.get(SHARE_AMOUNT);
            if (obj instanceof Number n) {
                sum += n.doubleValue();
            }
        }
        for (Map<String, Object> map : list) {
            Object obj = map.get(SHARE_AMOUNT);
            if (obj instanceof String) {
                obj = 0D;
            }
            if (obj != null && sum != 0D) {
                map.put("sharePercent", 100 * ((Number) obj).doubleValue() / sum);
            }
        }

        Map<String, Object> calculateSum = new HashMap<>();
        calculateSum.put(MONGO_ID, "dummy_sum_id");
        calculateSum.put(myForm.getLoginFkField(), "");
        calculateSum.put(PERIOD, "");
        calculateSum.put("partnerNameTitle", "Toplam");
        calculateSum.put(SHARE_AMOUNT, sum);
        calculateSum.put("sharePercent", 100);
        calculateSum.put(CALCULATE, true);
        calculateSum.put(STYLE, "background:paleGreen;text-align:right");
        list.add(calculateSum);
    }
}
