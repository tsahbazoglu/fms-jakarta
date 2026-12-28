package tr.org.tspb.service;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.bson.Document;
import org.bson.types.ObjectId;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tr.org.tspb.datamodel.dao.FmsFieldItems;
import tr.org.tspb.datamodel.dao.FmsForm;
import tr.org.tspb.datamodel.dao.MyField;
import tr.org.tspb.util.qualifier.KeepOpenQualifier;
import tr.org.tspb.util.tools.MongoDbUtilIntr;

/**
 * Headless, stateless service that copies form records from a source period
 * to a target period while checking active member status and remapping
 * period-dependent reference fields.
 * <p>
 * Shared by both {@code BulkCopyBean} (JSF bridge in {@code table}) and
 * {@code BulkCopyResource} (REST API in {@code fms-war}).
 */
@ApplicationScoped
public class BulkCopyService {

    private static final Logger LOGGER = LoggerFactory.getLogger(BulkCopyService.class);

    public static final String DEFAULT_PERIOD_COLLECTION = "gsy_pys_period";
    public static final String DEFAULT_PERIOD_DB = "gsy_pys_db";
    public static final String DEFAULT_LOGIN_FK_FIELD = "member";

    @Inject
    @KeepOpenQualifier
    private MongoDbUtilIntr mongoDbUtil;

    public BulkCopyService() {
    }

    /** Constructor for unit testing. */
    public BulkCopyService(MongoDbUtilIntr mongoDbUtil) {
        this.mongoDbUtil = mongoDbUtil;
    }

    public static class BulkCopyValidationException extends RuntimeException {
        private final String errorCode;

        public BulkCopyValidationException(String errorCode, String userMessage) {
            super(userMessage);
            this.errorCode = errorCode;
        }

        public String getErrorCode() {
            return errorCode;
        }
    }

    public static class BulkCopyResult {
        private final String targetCollection;
        private final String sourcePeriod;
        private final String targetPeriod;
        private final int copiedCount;
        private final int skippedCount;
        private final boolean emptySource;

        public BulkCopyResult(
                String targetCollection,
                String sourcePeriod,
                String targetPeriod,
                int copiedCount,
                int skippedCount,
                boolean emptySource) {
            this.targetCollection = targetCollection;
            this.sourcePeriod = sourcePeriod;
            this.targetPeriod = targetPeriod;
            this.copiedCount = copiedCount;
            this.skippedCount = skippedCount;
            this.emptySource = emptySource;
        }

        public String getTargetCollection() {
            return targetCollection;
        }

        public String getSourcePeriod() {
            return sourcePeriod;
        }

        public String getTargetPeriod() {
            return targetPeriod;
        }

        public int getCopiedCount() {
            return copiedCount;
        }

        public int getSkippedCount() {
            return skippedCount;
        }

        public boolean isEmptySource() {
            return emptySource;
        }
    }

    public BulkCopyResult copyFormPeriodData(FmsForm myForm, String sourcePeriod, String targetPeriod) {
        if (myForm == null) {
            throw new BulkCopyValidationException("missing_form", "Form tanımı bulunamadı.");
        }

        String targetCollection = myForm.getTable();
        String dbName = myForm.getDb();

        MyField periodField = myForm.getField("period");
        FmsFieldItems periodItems = periodField != null ? periodField.getItemsAsMyItems() : null;
        String periodCollection = periodItems != null && periodItems.getTable() != null
                ? periodItems.getTable()
                : DEFAULT_PERIOD_COLLECTION;
        String periodDbName = periodItems != null && periodItems.getDb() != null
                ? periodItems.getDb()
                : DEFAULT_PERIOD_DB;

        String loginFkField = myForm.getLoginFkField();
        if (loginFkField == null || loginFkField.trim().isEmpty()) {
            loginFkField = DEFAULT_LOGIN_FK_FIELD;
        }

        List<MyField> refFields = resolveReferenceFields(myForm, periodCollection, targetCollection, loginFkField);

        return copyCollectionPeriodData(
                dbName,
                targetCollection,
                periodDbName,
                periodCollection,
                loginFkField,
                refFields,
                sourcePeriod,
                targetPeriod);
    }

    public BulkCopyResult copyCollectionPeriodData(
            String dbName,
            String targetCollection,
            String periodDbName,
            String periodCollection,
            String loginFkField,
            List<MyField> refFields,
            String sourcePeriod,
            String targetPeriod) {

        if (sourcePeriod == null || sourcePeriod.isBlank() || targetPeriod == null || targetPeriod.isBlank()) {
            throw new BulkCopyValidationException("missing_period", "Kaynak ve hedef dönem zorunludur.");
        }
        String src = sourcePeriod.trim();
        String tgt = targetPeriod.trim();
        if (src.equals(tgt)) {
            throw new BulkCopyValidationException("same_period", "Kaynak ve hedef dönem aynı olamaz.");
        }
        if (dbName == null || dbName.isBlank() || targetCollection == null || targetCollection.isBlank()) {
            throw new BulkCopyValidationException("missing_target", "Hedef veritabanı ve koleksiyon tanımlı değil.");
        }

        String effectivePeriodDb = (periodDbName == null || periodDbName.isBlank()) ? DEFAULT_PERIOD_DB : periodDbName;
        String effectivePeriodColl = (periodCollection == null || periodCollection.isBlank())
                ? DEFAULT_PERIOD_COLLECTION
                : periodCollection;
        String effectiveLoginFk = (loginFkField == null || loginFkField.isBlank())
                ? DEFAULT_LOGIN_FK_FIELD
                : loginFkField;
        List<MyField> safeRefFields = refFields != null ? refFields : Collections.emptyList();

        LOGGER.info("Executing bulk copy for {}.{} (period: {}.{}, {} -> {})",
                dbName, targetCollection, effectivePeriodDb, effectivePeriodColl, src, tgt);

        Integer sourcePeriodInt = parseIntegerQuietly(src);
        Integer targetPeriodInt = parseIntegerQuietly(tgt);

        Object sourcePeriodId = resolvePeriodId(src, sourcePeriodInt, effectivePeriodDb, effectivePeriodColl, dbName);
        Object targetPeriodId = resolvePeriodId(tgt, targetPeriodInt, effectivePeriodDb, effectivePeriodColl, dbName);

        if (sourcePeriodId == null) {
            throw new BulkCopyValidationException(
                    "source_period_not_found",
                    "Kaynak dönem '" + src + "' bulunamadı.");
        }
        if (targetPeriodId == null) {
            throw new BulkCopyValidationException(
                    "target_period_not_found",
                    "Hedef dönem '" + tgt + "' bulunamadı.");
        }

        List<Document> sourceDocuments = mongoDbUtil.find(dbName, targetCollection, new Document("period", sourcePeriodId));
        if (sourceDocuments == null || sourceDocuments.isEmpty()) {
            sourceDocuments = mongoDbUtil.find(dbName, targetCollection, new Document("period", src));
        }
        if (sourceDocuments == null || sourceDocuments.isEmpty()) {
            return new BulkCopyResult(targetCollection, src, tgt, 0, 0, true);
        }

        int copied = 0;
        int skipped = 0;

        for (Document doc : sourceDocuments) {
            Object memberId = doc.get(effectiveLoginFk);

            if (!isMemberActive(memberId)) {
                LOGGER.warn("Skipping document id {} because member {} is not active ('001')", doc.get("_id"), memberId);
                skipped++;
                continue;
            }

            Document newDoc = new Document(doc);
            newDoc.remove("_id");
            boolean validRef = true;

            for (MyField refField : safeRefFields) {
                if (!processReferenceField(doc, refField, newDoc, dbName, memberId,
                        sourcePeriodId, sourcePeriodInt, src,
                        targetPeriodId, targetPeriodInt, tgt, effectiveLoginFk)) {
                    validRef = false;
                    break;
                }
            }

            if (!validRef) {
                skipped++;
                continue;
            }

            newDoc.put("period", targetPeriodId);
            mongoDbUtil.insertOne(dbName, targetCollection, newDoc);
            copied++;
        }

        LOGGER.info("Bulk copied {} documents (skipped {}) in {}.{} from {} to {}",
                copied, skipped, dbName, targetCollection, src, tgt);

        return new BulkCopyResult(targetCollection, src, tgt, copied, skipped, false);
    }

    private Object resolvePeriodId(String periodStr, Integer periodInt, String periodDbName, String periodCollection, String defaultDbName) {
        Document periodDoc = null;
        if (periodInt != null) {
            periodDoc = mongoDbUtil.findOne(periodDbName, periodCollection, new Document("value", periodInt));
        }
        if (periodDoc == null) {
            periodDoc = mongoDbUtil.findOne(periodDbName, periodCollection, new Document("value", periodStr));
        }
        if (periodDoc == null && !periodDbName.equals(defaultDbName)) {
            periodDoc = mongoDbUtil.findOne(defaultDbName, periodCollection,
                    new Document("value", periodInt != null ? periodInt : periodStr));
        }
        return periodDoc != null ? periodDoc.get("_id") : null;
    }

    private boolean isMemberActive(Object memberId) {
        if (memberId == null) {
            return true;
        }
        Document activeMemberDoc = mongoDbUtil.findOne("uysdb", "common",
                new Document("_id", memberId).append("status.code", "001"));
        return activeMemberDoc != null;
    }

    private List<MyField> resolveReferenceFields(FmsForm myForm, String periodCollection, String targetCollection, String loginFkField) {
        List<MyField> refFields = new ArrayList<>();
        if (myForm == null || myForm.getFields() == null) {
            return refFields;
        }
        for (MyField field : myForm.getFields().values()) {
            if (field == null || field.getKey() == null) {
                continue;
            }
            String fKey = field.getKey();
            if (fKey.equalsIgnoreCase("period") || fKey.equalsIgnoreCase(loginFkField)) {
                continue;
            }
            FmsFieldItems items = field.getItemsAsMyItems();
            if (items != null && items.getTable() != null && !items.getTable().trim().isEmpty()) {
                String refTable = items.getTable();
                if (!refTable.equalsIgnoreCase(periodCollection) && !refTable.equalsIgnoreCase(targetCollection)) {
                    refFields.add(field);
                }
            }
        }
        return refFields;
    }

    private Document findDocumentWithPeriodFallback(String db, String collection, Document baseFilter, Object periodId, Integer periodInt, String periodStr) {
        Document filter = new Document(baseFilter);
        filter.put("period", periodId);
        Document doc = mongoDbUtil.findOne(db, collection, filter);

        if (doc == null && periodInt != null) {
            Document altFilter = new Document(baseFilter);
            altFilter.put("period", periodInt);
            doc = mongoDbUtil.findOne(db, collection, altFilter);
        }
        if (doc == null && periodStr != null) {
            Document altFilter = new Document(baseFilter);
            altFilter.put("period", periodStr);
            doc = mongoDbUtil.findOne(db, collection, altFilter);
        }
        return doc;
    }

    private boolean processReferenceField(Document doc, MyField refField, Document newDoc, String dbName,
                                          Object memberId, Object sourcePeriodId, Integer sourcePeriodInt, String sourcePeriod,
                                          Object targetPeriodId, Integer targetPeriodInt, String targetPeriod,
                                          String loginFkField) {
        String fieldKey = refField.getKey();
        Object fieldValue = doc.get(fieldKey);
        if (fieldValue == null && refField.getField() != null) {
            fieldValue = doc.get(refField.getField());
        }
        if (fieldValue == null) {
            return true;
        }

        FmsFieldItems items = refField.getItemsAsMyItems();
        String refTable = items.getTable();
        String refDb = items.getDb() != null ? items.getDb() : dbName;

        Document baseSourceFilter = new Document("_id", fieldValue);
        if (memberId != null) {
            baseSourceFilter.append(loginFkField, memberId);
        }
        Document sourceRefDoc = findDocumentWithPeriodFallback(refDb, refTable, baseSourceFilter, sourcePeriodId, sourcePeriodInt, sourcePeriod);

        if (sourceRefDoc == null) {
            Document staticQuery = new Document("_id", fieldValue);
            sourceRefDoc = mongoDbUtil.findOne(refDb, refTable, staticQuery);
            if (sourceRefDoc == null && fieldValue instanceof String s && ObjectId.isValid(s)) {
                staticQuery = new Document("_id", new ObjectId(s));
                sourceRefDoc = mongoDbUtil.findOne(refDb, refTable, staticQuery);
            }
        }

        if (sourceRefDoc != null && sourceRefDoc.get("period") != null) {
            Document targetFilter = new Document();
            if (memberId != null) {
                targetFilter.append(loginFkField, memberId);
            }
            if (sourceRefDoc.get("code") != null) {
                targetFilter.append("code", sourceRefDoc.get("code"));
            } else if (sourceRefDoc.get("key") != null) {
                targetFilter.append("key", sourceRefDoc.get("key"));
            } else if (sourceRefDoc.get("name") != null) {
                targetFilter.append("name", sourceRefDoc.get("name"));
            }

            Document targetRefDoc = findDocumentWithPeriodFallback(refDb, refTable, targetFilter, targetPeriodId, targetPeriodInt, targetPeriod);
            if (targetRefDoc != null) {
                if (targetRefDoc.get("_id") != null) {
                    newDoc.put(fieldKey, targetRefDoc.get("_id"));
                }
                return true;
            }
            LOGGER.warn("Skipping document id {} because ref '{}' in {}.{} has no target period {} entry",
                    doc.get("_id"), fieldKey, refDb, refTable, targetPeriod);
            return false;
        } else if (sourceRefDoc == null) {
            Document targetFilter = new Document();
            if (memberId != null) {
                targetFilter.append(loginFkField, memberId);
            }
            Document targetRefDoc = findDocumentWithPeriodFallback(refDb, refTable, targetFilter, targetPeriodId, targetPeriodInt, targetPeriod);
            if (targetRefDoc != null && targetRefDoc.get("_id") != null) {
                newDoc.put(fieldKey, targetRefDoc.get("_id"));
                return true;
            }
            LOGGER.warn("Skipping document id {} because ref '{}' value {} not found in {}.{}",
                    doc.get("_id"), fieldKey, fieldValue, refDb, refTable);
            return false;
        }

        return true;
    }

    private Integer parseIntegerQuietly(String str) {
        if (str == null) {
            return null;
        }
        try {
            return Integer.parseInt(str);
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
