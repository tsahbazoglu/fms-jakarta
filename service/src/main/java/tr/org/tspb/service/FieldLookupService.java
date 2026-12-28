package tr.org.tspb.service;

import static tr.org.tspb.constants.ProjectConstants.*;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import org.bson.Document;
import org.bson.types.ObjectId;
import tr.org.tspb.util.qualifier.KeepOpenQualifier;
import tr.org.tspb.util.tools.MongoDbUtilIntr;

/**
 * Headless, stateless service resolving dropdown / autocomplete lookup options
 * for dynamic FMS form fields from {@code CONFIG_DB} field {@code items} metadata.
 */
@ApplicationScoped
public class FieldLookupService {

    public static final int DEFAULT_LIMIT = 50;
    public static final int MAX_LIMIT = 200;

    @Inject
    @KeepOpenQualifier
    private MongoDbUtilIntr mongoDbUtil;

    public FieldLookupService() {
    }

    /** Constructor for unit testing. */
    public FieldLookupService(MongoDbUtilIntr mongoDbUtil) {
        this.mongoDbUtil = mongoDbUtil;
    }

    public List<Map<String, Object>> resolveFieldOptions(
            Document fieldDoc,
            String defaultDb,
            String search,
            int limit) {
        if (fieldDoc == null) {
            return Collections.emptyList();
        }
        Object itemsObj = fieldDoc.get(ITEMS);
        if (itemsObj == null) {
            return Collections.emptyList();
        }

        int safeLimit = limit <= 0 ? DEFAULT_LIMIT : Math.min(limit, MAX_LIMIT);

        // Case 1: Static list of values
        if (itemsObj instanceof List<?> staticList) {
            List<Map<String, Object>> result = new ArrayList<>();
            String needle = search != null ? search.trim().toLowerCase() : "";
            for (Object item : staticList) {
                if (item == null) continue;
                String label = item.toString();
                if (!needle.isEmpty() && !label.toLowerCase().contains(needle)) {
                    continue;
                }
                Map<String, Object> opt = new LinkedHashMap<>();
                opt.put("value", item);
                opt.put("label", label);
                result.add(opt);
                if (result.size() >= safeLimit) break;
            }
            return result;
        }

        // Case 2: Dynamic MongoDB lookup table
        if (itemsObj instanceof Document itemsDoc && mongoDbUtil != null) {
            String db = itemsDoc.getString(FORM_DB);
            if (db == null || db.isBlank()) {
                db = defaultDb;
            }
            String table = itemsDoc.getString("table");
            if (table == null || table.isBlank()) {
                table = itemsDoc.getString(COLLECTION);
            }
            if (db == null || db.isBlank() || table == null || table.isBlank()) {
                return Collections.emptyList();
            }

            Document query = new Document();
            if (itemsDoc.get(QUERY) instanceof Document qDoc) {
                query.putAll(qDoc);
            }

            String labelField = resolveLabelField(itemsDoc);
            if (search != null && !search.isBlank()) {
                query.append(labelField, new Document("$regex", Pattern.quote(search.trim())).append("$options", "i"));
            }

            List<Document> docs = mongoDbUtil.find(db, table, query, new Document(labelField, 1), safeLimit);
            if (docs == null || docs.isEmpty()) {
                return Collections.emptyList();
            }

            List<Map<String, Object>> result = new ArrayList<>(docs.size());
            for (Document doc : docs) {
                Object idVal = doc.get(MONGO_ID);
                String idStr = idVal instanceof ObjectId oid ? oid.toHexString() : (idVal != null ? idVal.toString() : null);
                Object labelVal = doc.get(labelField);
                if (labelVal == null) {
                    labelVal = doc.get(NAME);
                }
                Map<String, Object> opt = new LinkedHashMap<>();
                opt.put("value", idStr);
                opt.put("label", labelVal != null ? labelVal.toString() : idStr);
                result.add(opt);
            }
            return result;
        }

        return Collections.emptyList();
    }

    private String resolveLabelField(Document itemsDoc) {
        Object view = itemsDoc.get("view");
        if (view instanceof List<?> viewList && !viewList.isEmpty() && viewList.get(0) != null) {
            return viewList.get(0).toString();
        }
        if (view instanceof String s && !s.isBlank()) {
            return s;
        }
        return NAME;
    }
}
