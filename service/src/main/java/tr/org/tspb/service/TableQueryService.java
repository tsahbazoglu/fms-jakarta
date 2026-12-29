package tr.org.tspb.service;

import static tr.org.tspb.constants.ProjectConstants.CALCULATE;
import static tr.org.tspb.constants.ProjectConstants.COLLECTION;
import static tr.org.tspb.constants.ProjectConstants.FORM_DB;
import static tr.org.tspb.constants.ProjectConstants.HAYIR;
import static tr.org.tspb.constants.ProjectConstants.INODE;
import static tr.org.tspb.constants.ProjectConstants.MESSAGE;
import static tr.org.tspb.constants.ProjectConstants.MONGO_ID;
import static tr.org.tspb.constants.ProjectConstants.PERIOD;
import static tr.org.tspb.constants.ProjectConstants.QUERY;
import static tr.org.tspb.constants.ProjectConstants.RETURN_KEY;
import static tr.org.tspb.constants.ProjectConstants.RETVAL;
import static tr.org.tspb.constants.ProjectConstants.SHARE_AMOUNT;
import static tr.org.tspb.constants.ProjectConstants.STYLE;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import java.io.Serializable;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;
import org.bson.Document;
import org.bson.conversions.Bson;
import org.bson.types.ObjectId;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tr.org.tspb.constants.exceptions.NullNotExpectedException;
import tr.org.tspb.datamodel.dao.AdditionalRow;
import tr.org.tspb.datamodel.dao.FmsForm;
import tr.org.tspb.datamodel.dao.MyField;
import tr.org.tspb.datamodel.dao.MyFieldReportComparator;
import tr.org.tspb.datamodel.dao.MyMap;
import tr.org.tspb.datamodel.pojo.DatabaseUser;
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

    private static final Logger LOGGER = LoggerFactory.getLogger(TableQueryService.class);
    private static final HttpClient SHARED_HTTP_CLIENT = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5))
            .build();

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
        return findLazyData(myForm, filter, startRow, maxResults, sortMap, false);
    }

    /**
     * Loads a lazy-paginated slice of 2D table records, optionally appending external-API
     * {@code additionalRows} summaries and calculated {@code OY} ownership summary rows.
     */
    @SuppressWarnings("unchecked")
    public List<Map> findLazyData(
            FmsForm myForm,
            Map filter,
            int startRow,
            int maxResults,
            Map sortMap,
            boolean includeAdditionalRows) throws NullNotExpectedException {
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

        if (includeAdditionalRows) {
            appendAdditionalRows(myForm, filter, list);
        }

        if ("OY".equals(myForm.getForm())) {
            appendOwnershipSummaryRow(myForm, list);
        }

        return list;
    }

    /**
     * Initializes a fresh record map for a 2D form with generated UUIDs, autoset filter values,
     * and non-admin member {@code loginFkField} stamping.
     */
    @SuppressWarnings("unchecked")
    public MyMap initializeNewRecord(
            MyMap crudObject,
            FmsForm myForm,
            Map filter,
            DatabaseUser loginRecord,
            boolean isAdmin) {
        crudObject.clear();

        if (myForm.getFieldsAsList() != null) {
            for (MyField myField : myForm.getFieldsAsList()) {
                if (myField.getGenererate() != null) {
                    crudObject.put(myField.getKey(), UUID.randomUUID().toString());
                }
            }
        }

        if (myForm.getAutosetFields() != null && filter != null) {
            for (MyField myField : myForm.getAutosetFields()) {
                crudObject.put(myField.getKey(), filter.get(myField.getKey()));
            }
        }

        if (!isAdmin && loginRecord != null && myForm.getLoginFkField() != null) {
            crudObject.put(myForm.getLoginFkField(), loginRecord.getObjectId());
        }

        crudObject.put(INODE, myForm);
        return crudObject;
    }

    @SuppressWarnings("unchecked")
    private void appendAdditionalRows(FmsForm myForm, Map rawFilter, List<Map> list) {
        List<AdditionalRow> additionalRows = myForm.getAdditionalRows();
        if (additionalRows == null || additionalRows.isEmpty()) {
            return;
        }
        Document filter = rawFilter != null ? new Document(rawFilter) : new Document();

        for (AdditionalRow additionalRow : additionalRows) {
            if (!"external_api".equals(additionalRow.getType())) {
                continue;
            }
            try {
                List<String> memberIds = unpackFilterIds(filter.get("member"));
                List<String> periodIds = unpackFilterIds(filter.get("period"));
                if (memberIds.isEmpty() || periodIds.isEmpty()) {
                    LOGGER.warn("Skipping additionalRows REST call: 'member' or 'period' filter is empty.");
                    continue;
                }

                Map<String, Object> requestPayload = new HashMap<>();
                requestPayload.put("members", memberIds);
                requestPayload.put("periods", periodIds);
                requestPayload.put("table", myForm.getTable());

                String targetUrl = "http://localhost:8080" + additionalRow.getUri();
                List<Document> restSummaryRows = new ArrayList<>();

                try {
                    String jsonBody = new Document(requestPayload).toJson();
                    HttpRequest request = HttpRequest.newBuilder()
                            .uri(URI.create(targetUrl))
                            .timeout(Duration.ofSeconds(15))
                            .header("Content-Type", "application/json")
                            .header("Accept", "application/json")
                            .header("X-API-KEY", String.valueOf(myForm.getMyProject().getApiToken()))
                            .header("X-API-PROJECT", String.valueOf(myForm.getMyProject().getKey()))
                            .POST(HttpRequest.BodyPublishers.ofString(jsonBody, StandardCharsets.UTF_8))
                            .build();

                    HttpResponse<String> response = SHARED_HTTP_CLIENT.send(
                            request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));

                    if (response.statusCode() == 200 && response.body() != null && !response.body().isBlank()) {
                        Document wrapped = Document.parse("{\"items\":" + response.body() + "}");
                        List<Document> parsedList = wrapped.getList("items", Document.class);
                        if (parsedList != null) {
                            restSummaryRows.addAll(parsedList);
                        }
                    } else {
                        LOGGER.warn("Calculation microservice returned HTTP {} for {}",
                                response.statusCode(), targetUrl);
                    }
                } catch (Exception ex) {
                    LOGGER.error("REST error invoking additionalRows endpoint {}: {}", targetUrl, ex.getMessage(), ex);
                }

                for (Document addDoc : restSummaryRows) {
                    addDoc.put(MONGO_ID, UUID.randomUUID().toString());
                    convertToObjectIdIfValid(addDoc, "member");
                    convertToObjectIdIfValid(addDoc, "period");
                    list.add(mongoDbUtil.wrapIt(myForm, addDoc));
                }
            } catch (Exception ex) {
                LOGGER.error("Failed processing additionalRow for form [{}]: {}", myForm.getKey(), ex.getMessage(), ex);
            }
        }
    }

    private List<String> unpackFilterIds(Object value) {
        List<String> ids = new ArrayList<>();
        if (value == null) {
            return ids;
        }
        if (value instanceof Document doc && doc.containsKey("$in")) {
            List<?> rawList = doc.getList("$in", Object.class);
            if (rawList != null) {
                for (Object item : rawList) {
                    if (item != null) {
                        ids.add(item instanceof ObjectId oid ? oid.toHexString() : item.toString());
                    }
                }
            }
        } else {
            ids.add(value instanceof ObjectId oid ? oid.toHexString() : value.toString());
        }
        return ids;
    }

    private void convertToObjectIdIfValid(Document doc, String key) {
        Object val = doc.get(key);
        if (val != null) {
            String str = val.toString();
            if (ObjectId.isValid(str)) {
                doc.put(key, new ObjectId(str));
            }
        }
    }

    /**
     * Counts records in a MongoDB collection matching the given filter.
     * Shared by both JSF 2D bridges and REST API {@code FormDataService}.
     */
    public long countRecords(String db, String table, Bson filter) {
        Bson safeFilter = filter != null ? filter : new Document();
        return mongoDbUtil.count(db, table, safeFilter);
    }

    /**
     * Fetches a paginated slice of raw {@link Document}s from MongoDB.
     * Shared by both JSF 2D bridges and REST API {@code FormDataService}.
     */
    public List<Document> findRecordsPaged(String db, String table, Document filter, int skip, int limit) {
        Document safeFilter = filter != null ? filter : new Document();
        List<Document> docs = mongoDbUtil.findSkipLimit(db, table, safeFilter, skip, limit);
        return docs != null ? docs : Collections.emptyList();
    }

    /**
     * Appends calculated {@code sharePercent} values and the {@code Toplam} summary row
     * when {@code formCode} is {@code "OY"} (Ortaklık Yapısı).
     * Shared by both JSF 2D views and REST API {@code FormDataService}.
     */
    public void enrichOwnershipSummaryIfApplicable(
            String formCode,
            String loginFkField,
            List<Map<String, Object>> rows) {
        if (!"OY".equals(formCode) || rows == null || rows.isEmpty()) {
            return;
        }
        double sum = 0D;
        for (Map<String, Object> map : rows) {
            Object obj = map.get(SHARE_AMOUNT);
            if (obj instanceof Number n) {
                sum += n.doubleValue();
            }
        }
        for (Map<String, Object> map : rows) {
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
        if (loginFkField != null) {
            calculateSum.put(loginFkField, "");
        }
        calculateSum.put(PERIOD, "");
        calculateSum.put("partnerNameTitle", "Toplam");
        calculateSum.put(SHARE_AMOUNT, sum);
        calculateSum.put("sharePercent", 100);
        calculateSum.put(CALCULATE, true);
        calculateSum.put(STYLE, "background:paleGreen;text-align:right");
        rows.add(calculateSum);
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
        return (int) countRecords(myForm.getDb(), myForm.getTable(), bsonFilter);
    }

    @SuppressWarnings("unchecked")
    private void appendOwnershipSummaryRow(FmsForm myForm, List<Map> list) {
        enrichOwnershipSummaryIfApplicable(myForm.getForm(), myForm.getLoginFkField(), (List) list);
    }

    /**
     * Collects constant, user, read-only, and function-evaluated form messages for a 2D form.
     */
    public List<String> createFormMessages(FmsForm myForm, Document tableFilter) {
        List<String> msgs = new ArrayList<>();
        if (myForm == null) {
            return msgs;
        }
        if (myForm.getConstantNote() != null && !myForm.getConstantNote().isEmpty()) {
            msgs.add(myForm.getConstantNote());
        }
        if (myForm.getUserConstantNoteList() != null) {
            msgs.addAll(myForm.getUserConstantNoteList());
        }
        if (myForm.getMyActions() != null && myForm.getMyActions().isSave() && myForm.getReadOnlyNote() != null) {
            msgs.add(myForm.getReadOnlyNote());
        }
        if (myForm.getFuncNote() != null) {
            Document commandResult = mongoDbUtil.runCommand(myForm.getDb(), myForm.getFuncNote(), tableFilter);
            String commandResultValue = commandResult != null ? commandResult.getString(RETVAL) : null;
            if (commandResultValue != null) {
                msgs.add(commandResultValue);
            }
        }
        return msgs;
    }

    /**
     * Wraps a list of raw {@link Document} instances using {@code mongoDbUtil.wrapIt(...)}.
     */
    public List<Map> wrapDocuments(FmsForm myForm, List<?> docs) {
        List<Map> wrapped = new ArrayList<>();
        if (docs == null || myForm == null) {
            return wrapped;
        }
        for (Object obj : docs) {
            if (obj instanceof Document doc) {
                try {
                    wrapped.add(mongoDbUtil.wrapIt(myForm, doc));
                } catch (NullNotExpectedException ex) {
                    LOGGER.error("Failed wrapping document for form [{}]", myForm.getKey(), ex);
                }
            }
        }
        return wrapped;
    }

    /**
     * Loads a single 2D row by its string {@code _id} key (ignoring synthetic keys containing '-').
     */
    public Map findRowByKey(FmsForm myForm, String rowKey) {
        if (myForm == null || rowKey == null || rowKey.contains("-") || !ObjectId.isValid(rowKey)) {
            return null;
        }
        return mongoDbUtil.findOne(myForm.getDb(), myForm.getTable(), new Document(MONGO_ID, new ObjectId(rowKey)));
    }
}
