package tr.org.tspb.service;

import static tr.org.tspb.constants.ProjectConstants.MONGO_ID;
import static tr.org.tspb.constants.ProjectConstants.OPERATOR_LDAP_UID;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.bson.Document;
import org.bson.types.ObjectId;
import tr.org.tspb.util.qualifier.KeepOpenQualifier;
import tr.org.tspb.util.tools.MongoDbUtilIntr;

/**
 * Headless, stateless service querying archived record version snapshots
 * stored by {@code MongoDbVersion}.
 */
@ApplicationScoped
public class RecordVersionService {

    public static final String DEFAULT_VERSION_DB = "telman_version_db";
    public static final String DEFAULT_VERSION_COLLECTION = "telman_version_collection";
    public static final String MASTER_RECORD = "master_record";
    public static final String MASTER_RECORD_ID = MASTER_RECORD + "." + MONGO_ID;

    @Inject
    @KeepOpenQualifier
    private MongoDbUtilIntr mongoDbUtil;

    public RecordVersionService() {
    }

    /** Constructor for unit testing. */
    public RecordVersionService(MongoDbUtilIntr mongoDbUtil) {
        this.mongoDbUtil = mongoDbUtil;
    }

    public List<Map<String, Object>> listVersions(String db, String versionCollection, ObjectId recordId, int limit) {
        if (recordId == null || mongoDbUtil == null) {
            return Collections.emptyList();
        }
        String effectiveDb = (db == null || db.isBlank()) ? DEFAULT_VERSION_DB : db;
        String effectiveColl = (versionCollection == null || versionCollection.isBlank())
                ? DEFAULT_VERSION_COLLECTION
                : versionCollection;
        int safeLimit = limit <= 0 ? 50 : Math.min(limit, 200);

        Document filter = new Document(MASTER_RECORD_ID, recordId);
        Document sort = new Document("date", -1);
        List<Document> docs = mongoDbUtil.find(effectiveDb, effectiveColl, filter, sort, safeLimit);
        if (docs == null || docs.isEmpty()) {
            return Collections.emptyList();
        }

        List<Map<String, Object>> result = new ArrayList<>(docs.size());
        for (Document doc : docs) {
            Map<String, Object> entry = new LinkedHashMap<>();
            entry.put("versionId", doc.get(MONGO_ID) instanceof ObjectId oid ? oid.toHexString() : doc.get(MONGO_ID));
            entry.put("revision", doc.get("revison"));
            entry.put("date", doc.get("date") instanceof Date d ? d.toInstant().toString() : doc.get("date"));
            entry.put("operator", doc.get(OPERATOR_LDAP_UID));
            entry.put("ip", doc.get("ip"));
            entry.put("recordType", doc.get("record_type"));
            entry.put("snapshot", sanitizeVal(doc.get(MASTER_RECORD)));
            result.add(entry);
        }
        return result;
    }

    private Object sanitizeVal(Object val) {
        if (val == null) return null;
        if (val instanceof ObjectId oid) return oid.toHexString();
        if (val instanceof Date d) return d.toInstant().toString();
        if (val instanceof Document d) {
            Map<String, Object> map = new LinkedHashMap<>();
            for (Map.Entry<String, Object> e : d.entrySet()) {
                map.put(e.getKey(), sanitizeVal(e.getValue()));
            }
            return map;
        }
        if (val instanceof List<?> list) {
            List<Object> out = new ArrayList<>(list.size());
            for (Object item : list) {
                out.add(sanitizeVal(item));
            }
            return out;
        }
        return val;
    }
}
