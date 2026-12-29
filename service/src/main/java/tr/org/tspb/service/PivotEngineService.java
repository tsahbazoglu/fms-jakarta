package tr.org.tspb.service;

import static tr.org.tspb.constants.ProjectConstants.COMMON;
import static tr.org.tspb.constants.ProjectConstants.DIEZ;
import static tr.org.tspb.constants.ProjectConstants.DOLAR;
import static tr.org.tspb.constants.ProjectConstants.DOLAR_GTE;
import static tr.org.tspb.constants.ProjectConstants.DOLAR_IN;
import static tr.org.tspb.constants.ProjectConstants.DOLAR_LTE;
import static tr.org.tspb.constants.ProjectConstants.DOLAR_NE;
import static tr.org.tspb.constants.ProjectConstants.DOLAR_SET;
import static tr.org.tspb.constants.ProjectConstants.FIELDS_ROW;
import static tr.org.tspb.constants.ProjectConstants.FORMS;
import static tr.org.tspb.constants.ProjectConstants.FORM_DB;
import static tr.org.tspb.constants.ProjectConstants.MEASURE;
import static tr.org.tspb.constants.ProjectConstants.MEMBER;
import static tr.org.tspb.constants.ProjectConstants.MESSAGE;
import static tr.org.tspb.constants.ProjectConstants.MONGO_ID;
import static tr.org.tspb.constants.ProjectConstants.MONGO_LDAP_UID;
import static tr.org.tspb.constants.ProjectConstants.NAME;
import static tr.org.tspb.constants.ProjectConstants.ON_USER_ROLE;
import static tr.org.tspb.constants.ProjectConstants.OPERATOR_LDAP_UID;
import static tr.org.tspb.constants.ProjectConstants.PERIOD;
import static tr.org.tspb.constants.ProjectConstants.RESULT;
import static tr.org.tspb.constants.ProjectConstants.RETVAL;
import static tr.org.tspb.constants.ProjectConstants.TEMPLATE;
import static tr.org.tspb.constants.ProjectConstants.UPSERT_DATE;
import static tr.org.tspb.constants.ProjectConstants.UYSDB;
import static tr.org.tspb.constants.ProjectConstants.VALUE;

import com.google.gson.Gson;
import com.mongodb.BasicDBList;
import com.mongodb.client.model.Filters;
import com.mongodb.client.model.UpdateOptions;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import java.io.Serializable;
import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Predicate;
import org.bson.Document;
import org.bson.conversions.Bson;
import org.bson.types.Code;
import org.bson.types.ObjectId;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tr.org.tspb.common.pojo.CellMultiDimensionKey;
import tr.org.tspb.common.util.CustomOlapHashMap;
import tr.org.tspb.constants.exceptions.UserException;
import tr.org.tspb.converter.base.MoneyConverter;
import tr.org.tspb.converter.base.NumberConverter;
import tr.org.tspb.converter.base.SelectOneObjectIdConverter;
import tr.org.tspb.datamodel.dao.FmsForm;
import tr.org.tspb.datamodel.dao.MyField;
import tr.org.tspb.util.qualifier.KeepOpenQualifier;
import tr.org.tspb.util.tools.MongoDbUtilIntr;

/**
 * Stateless, JSF-free business service encapsulating 3D pivot matrix persistence,
 * Handsontable matrix parsing/conversion, level-two access evaluation, e-signature
 * license ordering, row-status updates, and form message evaluation.
 * <p>
 * Shared by JSF pivot controllers ({@code PivotModifierCtrl}, {@code PivotViewerCtrl})
 * and REST API layers.
 */
@ApplicationScoped
public class PivotEngineService implements Serializable {

    private static final Logger LOGGER = LoggerFactory.getLogger(PivotEngineService.class);
    private static final String LICENSE = "license";
    private static final String DATA_STATUS = "dataStatus";
    private static final String SECINIZ = " seçiniz";

    @Inject
    @KeepOpenQualifier
    private MongoDbUtilIntr mongoDbUtil;

    public PivotEngineService() {
    }

    /** Constructor for unit testing. */
    public PivotEngineService(MongoDbUtilIntr mongoDbUtil) {
        this.mongoDbUtil = mongoDbUtil;
    }

    /**
     * Validates autoset fields and caller ownership, maps measure coordinates down to pure
     * dimension records, and persists all pivot cells to MongoDB.
     */
    @SuppressWarnings("unchecked")
    public void persistPivotCells(
            FmsForm myForm,
            Map<CellMultiDimensionKey, List<CustomOlapHashMap>> pivotData,
            Map<String, Object> autosetSourceValues,
            String username,
            boolean isAdmin,
            ObjectId loginUserObjectId) throws Exception {
        Map<String, Object> autosetMapValues = new HashMap<>();

        for (MyField myField : myForm.getAutosetFields()) {
            Object autosetKeyValue = autosetSourceValues != null ? autosetSourceValues.get(myField.getField()) : null;
            if (autosetKeyValue == null) {
                throw new UserException("Lütfen ".concat(myField.getName()).concat(SECINIZ));
            }
            if (autosetKeyValue instanceof ObjectId) {
                if (SelectOneObjectIdConverter.NULL_VALUE.equals(autosetKeyValue)) {
                    throw new UserException("Lütfen ".concat(myField.getName()).concat(SECINIZ));
                }
                autosetMapValues.put(myField.getKey(), autosetKeyValue);
            } else {
                throw new UserException("Lütfen ".concat(myField.getName()).concat(SECINIZ));
            }
        }

        Object member = autosetMapValues.get(myForm.getLoginFkField());
        if (member == null) {
            throw new UserException("Veri ile kurum ilişkilendirilemedi.");
        }
        if (!isAdmin && (loginUserObjectId == null || !loginUserObjectId.equals(member))) {
            throw new UserException("Seçilen kurum sizin kurumunuz değil.");
        }

        Map<CellMultiDimensionKey, Document> pureDimensionMap = new HashMap<>();

        for (Map.Entry<CellMultiDimensionKey, List<CustomOlapHashMap>> entry : pivotData.entrySet()) {
            CellMultiDimensionKey cellMultiKey = entry.getKey();
            List<CustomOlapHashMap> list = entry.getValue();
            if (list.size() > 1) {
                throw new Exception("More than one record had been detected on the cell. " + cellMultiKey);
            }

            CellMultiDimensionKey pureKey = eliminateMeasureCoordinate(cellMultiKey);
            Document targetDoc = pureDimensionMap.computeIfAbsent(pureKey, k -> new Document());

            CustomOlapHashMap customOlapHashMap = list.get(0);
            if (customOlapHashMap.getField() == null) {
                throw new Exception(customOlapHashMap.toString()
                        .concat(" does not have a \"field\" key. It seems the new record Map missed the \"field\" key."));
            }
            targetDoc.putAll(customOlapHashMap.toDocument());
        }

        Date upsertDate = new Date();
        for (Map.Entry<CellMultiDimensionKey, Document> entry : pureDimensionMap.entrySet()) {
            CellMultiDimensionKey dimKey = entry.getKey();
            Document recordMapValue = entry.getValue();
            Document indexRecord = new Document();

            for (MyField myField : dimKey.getCoordinates()) {
                String fieldKey = myField.getKey();
                indexRecord.put(fieldKey, myField.getId());
                if (indexRecord.get(fieldKey) == null && myField.getItemsAsMyItems() == null) {
                    indexRecord.put(fieldKey, myField.getDefaultValue());
                }
            }

            indexRecord.put(FORMS, myForm.getKey());
            indexRecord.putAll(autosetMapValues);

            recordMapValue.putAll(indexRecord);
            recordMapValue.put(OPERATOR_LDAP_UID, username);
            recordMapValue.put(UPSERT_DATE, upsertDate);

            if (recordMapValue.get(MONGO_ID, ObjectId.class) == null) {
                Document index = new Document();
                for (String key : indexRecord.keySet()) {
                    index.put(key, 1);
                }
                mongoDbUtil.createIndex(myForm, index);
                mongoDbUtil.updateMany(myForm, indexRecord, new Document(recordMapValue), new UpdateOptions().upsert(true));
            } else {
                Bson searchPart = Filters.eq(MONGO_ID, recordMapValue.get(MONGO_ID, ObjectId.class));
                mongoDbUtil.updateMany(myForm, searchPart, recordMapValue);
            }
        }
    }

    private CellMultiDimensionKey eliminateMeasureCoordinate(CellMultiDimensionKey cellMultiKey) {
        List<MyField> coordinates = new ArrayList<>(cellMultiKey.getCoordinates());
        for (MyField coordinate : cellMultiKey.getCoordinates()) {
            if (MEASURE.equals(coordinate.getNdType())) {
                coordinates.remove(coordinate);
            }
        }
        return new CellMultiDimensionKey(coordinates);
    }

    /**
     * Parses the Handsontable JSON matrix and updates {@code pivotData} cell values using
     * configured {@link MoneyConverter} / {@link NumberConverter} rules.
     */
    @SuppressWarnings("unchecked")
    public void applyHandsonMatrixValues(
            FmsForm myForm,
            String jsonMatrix,
            List<MyField> iksDimension,
            List<MyField> igrekDimension,
            Map<CellMultiDimensionKey, List<CustomOlapHashMap>> pivotData) throws UserException {
        if (jsonMatrix == null || jsonMatrix.trim().isEmpty()) {
            throw new UserException("Kaydedilecek bir değişiklik tespit edilemedi");
        }

        Gson gson = new Gson();
        List<List> dataList = gson.fromJson(jsonMatrix, List.class);
        Locale locale = new Locale("tr", "TR");
        NumberFormat toModel = NumberFormat.getInstance(locale);

        int i = 0;
        for (MyField coordinateRow : iksDimension) {
            int j = 0;
            for (MyField coordinateColumn : igrekDimension) {
                List<MyField> coordinates = new ArrayList<>(2);
                coordinates.add(coordinateColumn);
                coordinates.add(coordinateRow);
                CellMultiDimensionKey cellMultiDimensionKey = new CellMultiDimensionKey(coordinates);

                List<CustomOlapHashMap> customOlapHashMaps = pivotData.get(cellMultiDimensionKey);
                if (customOlapHashMaps != null && !customOlapHashMaps.isEmpty()) {
                    CustomOlapHashMap cell = customOlapHashMaps.get(0);
                    Object converter = cell.getConverter();
                    Object value = dataList.get(i).get(j);

                    if (value == null || (value instanceof String && value.toString().trim().isEmpty())) {
                        cell.resetValue();
                    } else if (converter instanceof MoneyConverter) {
                        if (value instanceof Number num) {
                            cell.setValue((long) (Math.round(num.doubleValue()) * 100));
                        } else {
                            try {
                                cell.setValue((long) (Math.round(toModel.parse(value.toString()).doubleValue()) * 100));
                            } catch (Exception ex) {
                                cell.setValue(0L);
                            }
                        }
                        if ("kpbdb".equals(myForm.getDb()) && ((Number) cell.getValue()).doubleValue() < 0) {
                            throw new UserException("Değerler pozitif olmalı");
                        }
                    } else if (converter instanceof NumberConverter numConv) {
                        int div = numConv.getDiv();
                        if (cell.getUysformat() != null) {
                            div = numConv.getDiv(cell.getUysformat());
                        }
                        if (value instanceof Number num) {
                            cell.setValue((double) Math.round(num.doubleValue() * div));
                        } else {
                            try {
                                cell.setValue((double) Math.round(toModel.parse(value.toString()).doubleValue() * div));
                            } catch (Exception ex) {
                                cell.resetValue();
                            }
                        }
                        if ("kpbdb".equals(myForm.getDb()) && cell.getValue() instanceof Number lastCheck
                                && lastCheck.doubleValue() < 0) {
                            throw new UserException("Değerler pozitif olmalı");
                        }
                    } else {
                        cell.setValue(value);
                    }
                }
                j++;
            }
            i++;
        }
    }

    /**
     * Deletes all pivot records matching the current filter.
     */
    public void deletePivotRecords(FmsForm myForm, Document filter) {
        if (myForm != null) {
            mongoDbUtil.deleteMany(myForm.getDb(), myForm.getTable(), new Document(filter));
        }
    }

    /**
     * Persists row-status metadata for {@code fieldsRowKeys} forms and clears cell records
     * when {@code dataStatus == "001"}. Returns {@code true} if pivot data should be refreshed.
     */
    @SuppressWarnings("unchecked")
    public boolean saveRowStatusAndClearIfNeeded(
            FmsForm myForm,
            Map rowObject,
            Document filter,
            boolean isAdmin,
            ObjectId loginUserObjectId,
            Object selectedLoginFk) throws UserException {
        Object status = rowObject.get(DATA_STATUS);
        if (!"001".equals(status) && !"000".equals(status)) {
            throw new UserException("\"Bildirime konu veri bulunuyor mu?\" alanı zorunlu alandır");
        }

        rowObject.putAll(filter);
        rowObject.put(FORMS, FIELDS_ROW);

        if (rowObject.get(MONGO_ID) != null) {
            mongoDbUtil.updateMany(myForm, new Document(MONGO_ID, rowObject.get(MONGO_ID)), new Document(rowObject));
        } else {
            Document srchobj = new Document(filter);
            srchobj.put(FORMS, FIELDS_ROW);
            mongoDbUtil.updateMany(myForm, srchobj, new Document(DOLAR_SET, new Document(rowObject)));
        }

        if ("001".equals(status)) {
            if (!(isAdmin || (loginUserObjectId != null && loginUserObjectId.equals(selectedLoginFk)))) {
                return false;
            }
            mongoDbUtil.deleteMany(myForm.getDb(), myForm.getTable(), new Document(filter).append(FORMS, myForm.getKey()));
            return true;
        }
        throw new UserException("\"Bildirime konu veri bulunuyor mu?\" alanı zorunlu alandır");
    }

    /**
     * Sorts e-signature pivot records by {@code iondb.setting_license_type_deneme.orderno}.
     */
    public void sortEimzaByLicenseOrder(List<Map> list) {
        if (list == null || list.size() <= 1) {
            return;
        }
        List<Document> sortRefs = mongoDbUtil.find("iondb", "setting_license_type_deneme");
        Map<ObjectId, Integer> sortMap = new HashMap<>();
        if (sortRefs != null) {
            for (Document doc : sortRefs) {
                Object id = doc.get(MONGO_ID);
                Object orderNo = doc.get("orderno");
                if (id instanceof ObjectId oid && orderNo instanceof Number num) {
                    sortMap.put(oid, num.intValue());
                }
            }
        }
        list.sort(Comparator.comparingInt(m -> sortMap.getOrDefault(m.get(LICENSE), 0)));
    }

    /**
     * Evaluates pivot {@code accessControlLevelTwo} rules; returns an info message to display or {@code null}.
     */
    public String evaluateLevelTwoAccess(FmsForm myForm, Document filter, Predicate<Object> hasRole) {
        if (myForm == null || myForm.getAccessControlLevelTwo() == null) {
            return null;
        }
        Document accessControlLevelTwo = myForm.getAccessControlLevelTwo();
        if (!hasRole.test(accessControlLevelTwo.get(ON_USER_ROLE))) {
            return null;
        }
        String dbName = (String) accessControlLevelTwo.get(FORM_DB);
        String pipelineCode = accessControlLevelTwo.get("func", String.class);
        if (pipelineCode == null) {
            return null;
        }
        pipelineCode = pipelineCode.replace(DIEZ, DOLAR);
        Document commandResult = mongoDbUtil.runCommand(dbName, pipelineCode, filter);
        if (commandResult == null) {
            return null;
        }
        Document value = (Document) commandResult.get(RETVAL);
        if (value == null) {
            return null;
        }
        int result = ((Number) value.get(RESULT)).intValue();
        if (result == 1 || result == 2) {
            return value.getString(MESSAGE);
        }
        return null;
    }

    /**
     * Collects all constant, user, read-only, and function-evaluated messages for a 3D pivot form.
     */
    public List<String> createFormMessages(FmsForm myForm, Document filter) {
        List<String> messages = new ArrayList<>();
        if (myForm == null) {
            return messages;
        }
        if (myForm.getConstantNote() != null && !myForm.getConstantNote().isEmpty()) {
            messages.add(myForm.getConstantNote());
        }
        if (myForm.getUserConstantNoteList() != null) {
            messages.addAll(myForm.getUserConstantNoteList());
        }
        if (myForm.getMyActions() != null && myForm.getMyActions().isSave() && myForm.getReadOnlyNote() != null) {
            messages.add(myForm.getReadOnlyNote());
        }
        if (myForm.getFuncNote() != null) {
            Document commandResult = mongoDbUtil.runCommand(myForm.getDb(), myForm.getFuncNote(), filter);
            String commandResultValue = commandResult != null ? commandResult.getString(RETVAL) : null;
            if (commandResultValue != null) {
                messages.add(commandResultValue);
            }
        }
        return messages;
    }

    /**
     * Fetches the optional {@code snapshotNullHandler} document for a pivot form.
     */
    public Document findSnapshotNullHandler(FmsForm myForm, Document filter) {
        if (myForm == null) {
            return null;
        }
        return mongoDbUtil.findOne(myForm.getDb(), "snapshotNullHandler", new Document(filter));
    }

    /**
     * Returns custom Handsontable nested headers for forms requiring grouped column headers (e.g. {@code ume_form_02}).
     */
    public List<Object> buildNestedHeadersIfApplicable(String formKey) {
        if (!"ume_form_02".equals(formKey)) {
            return Collections.emptyList();
        }
        List<Object> nestedHeaders = new ArrayList<>();
        Map<String, String> map = new HashMap<>();
        map.put("label", "T.C. Vatandaşı");
        map.put("colspan", "2");
        nestedHeaders.add(map);

        map = new HashMap<>();
        map.put("label", "Yabancı Uyruklu");
        map.put("colspan", "2");
        nestedHeaders.add(map);

        map = new HashMap<>();
        map.put("label", "-");
        nestedHeaders.add(map);

        map = new HashMap<>();
        map.put("label", "-");
        nestedHeaders.add(map);

        return nestedHeaders;
    }

    /**
     * Resolves and queries dimension item documents for a pivot axis field.
     */
    public List<Document> findDimensionItemDocuments(FmsForm myForm, MyField myField, Document filter) {
        Object collectionName = myField.getItemsAsMyItems().getTable();
        if (collectionName instanceof Code codeObj) {
            Document commandResult = mongoDbUtil.runCommand(
                    myForm.getDb(), codeObj.getCode(), new Document(filter), null);
            collectionName = commandResult != null ? commandResult.get(RETVAL) : null;
        }
        Document projection = myField.getItemsAsMyItems().getQueryProjection();
        if (projection != null) {
            projection.put("converter", true);
        }
        List<Document> cursor = mongoDbUtil.findProjectLookup(
                myForm.getDb(),
                (String) collectionName,
                mongoDbUtil.expandQuery(myField.getItemsAsMyItems().getEditQuery(), filter),
                myField.getItemsAsMyItems().getSort(),
                myField.getItemsAsMyItems().getLimit(),
                projection,
                myField.getItemsAsMyItems().getLookup(),
                myField.getItemsAsMyItems().getResultProjection());
        return cursor != null ? cursor : Collections.emptyList();
    }

    /**
     * Loads the {@code fieldsRow} status document for a pivot form.
     */
    public Document findRowStatusDocument(FmsForm myForm, Document filter) {
        if (myForm == null) {
            return null;
        }
        return mongoDbUtil.findOne(myForm.getDb(), myForm.getTable(),
                new Document(filter).append(FORMS, FIELDS_ROW));
    }

    /**
     * Exposes the underlying {@link MongoDbUtilIntr} for helper providers such as {@code ItemProvider}.
     */
    public MongoDbUtilIntr getMongoDbUtil() {
        return mongoDbUtil;
    }

    /**
     * Fetches a member's single simple-pivot record document.
     */
    public Document findSimplePivotRecord(FmsForm myForm, ObjectId memberId) {
        if (myForm == null || memberId == null) {
            return null;
        }
        return mongoDbUtil.findOne(myForm.getDb(), myForm.getTable(), Filters.eq(MEMBER, memberId));
    }

    /**
     * Upserts or updates a simple-pivot record after verifying caller ownership.
     *
     * @return {@code true} if saved, {@code false} if caller is not authorized for the record.
     */
    public boolean saveSimplePivotRecord(
            FmsForm myForm,
            ObjectId loginId,
            ObjectId recordObjectId,
            ObjectId recordMemberId,
            Document recordDoc) {
        if (recordObjectId == null) {
            mongoDbUtil.upsertOne(myForm.getDb(), myForm.getTable(), Filters.eq(MEMBER, loginId), recordDoc);
            return true;
        }
        if (loginId != null && loginId.equals(recordMemberId)) {
            mongoDbUtil.updateOne(myForm.getDb(), myForm.getTable(), Filters.eq(MONGO_ID, recordObjectId), recordDoc);
            return true;
        }
        return false;
    }

    /**
     * Loads available {@code dataBankTemplate} options for pivot resave.
     */
    public List<Document> findResaveTemplates() {
        List<Document> docs = mongoDbUtil.find(UYSDB, "dataBankTemplate",
                new Document(FORMS, TEMPLATE), new Document(NAME, 1), null);
        return docs != null ? docs : Collections.emptyList();
    }

    /**
     * Loads member options for pivot resave.
     */
    public List<Document> findResaveMembers(String loginFormKey) {
        List<Document> docs = mongoDbUtil.find(UYSDB, COMMON,
                Filters.and(
                        Filters.eq(FORMS, loginFormKey),
                        Filters.eq(MONGO_LDAP_UID, new Document(DOLAR_NE, "empty"))),
                new Document(MONGO_LDAP_UID, 1), null);
        return docs != null ? docs : Collections.emptyList();
    }

    /**
     * Loads period options for pivot resave.
     */
    public List<Document> findResavePeriods() {
        List<Document> docs = mongoDbUtil.find(UYSDB, COMMON,
                new Document(FORMS, PERIOD), new Document(NAME, 1), null);
        return docs != null ? docs : Collections.emptyList();
    }

    /**
     * Loads an {@code _id -> name} map from {@code uysdb.common} for a given form key.
     */
    public Map<ObjectId, String> loadCommonNameCache(String formKey) {
        Map<ObjectId, String> cache = new HashMap<>();
        List<Document> docs = mongoDbUtil.findWithProjection(
                UYSDB, COMMON, new Document(FORMS, formKey),
                new Document(MONGO_ID, true).append(NAME, true));
        if (docs != null) {
            for (Document doc : docs) {
                Object id = doc.get(MONGO_ID);
                if (id instanceof ObjectId oid) {
                    cache.put(oid, doc.getString(NAME));
                }
            }
        }
        return cache;
    }

    /**
     * Queries and sorts {@code dataBankOrganizationStatus} documents matching resave filters.
     */
    public List<Document> findResaveOrgStatuses(
            int periodStart,
            int periodEnd,
            String templateIdStr,
            String memberIdStr,
            Map<ObjectId, String> memberNameCache) {
        BasicDBList statusList = new BasicDBList();
        statusList.add("ONAYLANDI");
        statusList.add("İNCELENİYOR");

        Document periodQuery = new Document(VALUE,
                new Document(DOLAR_GTE, periodStart).append(DOLAR_LTE, periodEnd));
        List<Document> cursorPeriod = mongoDbUtil.find(UYSDB, COMMON, periodQuery);
        BasicDBList periodList = new BasicDBList();
        if (cursorPeriod != null) {
            for (Document d : cursorPeriod) {
                periodList.add(d.get(MONGO_ID));
            }
        }

        Document query = new Document()
                .append("workflowStatus.name", new Document(DOLAR_IN, statusList))
                .append(PERIOD, new Document(DOLAR_IN, periodList));
        if (templateIdStr != null) {
            query.append(TEMPLATE, new ObjectId(templateIdStr));
        }
        if (memberIdStr != null && !"none".equals(memberIdStr)) {
            query.append(MEMBER, new ObjectId(memberIdStr));
        }

        List<Document> orgStatusList = mongoDbUtil.find(UYSDB, "dataBankOrganizationStatus", query);
        if (orgStatusList == null) {
            return Collections.emptyList();
        }
        orgStatusList.sort((t1, t2) -> {
            String o1 = memberNameCache.getOrDefault(t1.get(MEMBER), "");
            String o2 = memberNameCache.getOrDefault(t2.get(MEMBER), "");
            return o1.compareToIgnoreCase(o2);
        });
        return orgStatusList;
    }

    /**
     * Looks up a single document in {@code uysdb.common} by form key and {@code _id}.
     */
    public Document findCommonByFormAndId(String formKey, ObjectId id) {
        return mongoDbUtil.findOne(UYSDB, COMMON, new Document(FORMS, formKey).append(MONGO_ID, id));
    }

    /**
     * Looks up a single document in {@code uysdb.dataBankTemplate} by {@code _id}.
     */
    public Document findTemplateById(ObjectId id) {
        return mongoDbUtil.findOne(UYSDB, "dataBankTemplate", new Document(FORMS, TEMPLATE).append(MONGO_ID, id));
    }

    /**
     * Persists recalculated pivot cells during batch resave for a specific {@code (member, period, template)}.
     */
    @SuppressWarnings("unchecked")
    public void persistResaveCells(
            FmsForm myForm,
            Map<CellMultiDimensionKey, List<CustomOlapHashMap>> pivotData,
            String loginFkField,
            ObjectId memberId,
            ObjectId periodId,
            ObjectId templateId) throws Exception {
        Map<CellMultiDimensionKey, List<Document>> mapReduce = new HashMap<>();

        for (Map.Entry<CellMultiDimensionKey, List<CustomOlapHashMap>> entry : pivotData.entrySet()) {
            CellMultiDimensionKey cellMultiKey = entry.getKey();
            CellMultiDimensionKey pureKey = eliminateMeasureCoordinate(cellMultiKey);
            Document recordMap = new Document();

            for (CustomOlapHashMap cell : entry.getValue()) {
                List<Document> mappedList = mapReduce.computeIfAbsent(pureKey, k -> new ArrayList<>());
                String measureField = cell.getField();
                ObjectId prevID = cell.getId();
                if (measureField == null) {
                    throw new Exception(cell.toString().concat(" does not have a \"field\" key."));
                }
                recordMap.append(measureField, cell.getValue());
                if (recordMap.get(MONGO_ID) != null && !recordMap.get(MONGO_ID).equals(prevID)) {
                    throw new Exception("More than one record._id detected on cell " + cellMultiKey);
                }
                if (prevID != null) {
                    recordMap.put(MONGO_ID, prevID);
                }
                if (mappedList.isEmpty()) {
                    mappedList.add(recordMap);
                } else {
                    mappedList.get(mappedList.size() - 1).putAll(recordMap);
                }
            }
        }

        for (Map.Entry<CellMultiDimensionKey, List<Document>> entry : mapReduce.entrySet()) {
            CellMultiDimensionKey dimKey = entry.getKey();
            for (Document recordMapValue : entry.getValue()) {
                Document indexRecord = new Document();
                for (MyField coordinate : dimKey.getCoordinates()) {
                    indexRecord.put(coordinate.getKey(), coordinate.getId());
                }
                indexRecord.put(FORMS, myForm.getKey());
                indexRecord.put(loginFkField, memberId);
                indexRecord.put(PERIOD, periodId);
                indexRecord.put(TEMPLATE, templateId);

                recordMapValue.putAll(indexRecord);
                ObjectId objectID = (ObjectId) recordMapValue.get(MONGO_ID);
                if (objectID == null) {
                    Document index = new Document();
                    for (String key : indexRecord.keySet()) {
                        index.put(key, 1);
                    }
                    mongoDbUtil.createIndex(myForm, index);
                    mongoDbUtil.updateMany(myForm, indexRecord, new Document(recordMapValue));
                } else {
                    mongoDbUtil.updateOne(myForm.getDb(), myForm.getTable(), Filters.eq(MONGO_ID, objectID), recordMapValue);
                }
            }
        }
    }
}
