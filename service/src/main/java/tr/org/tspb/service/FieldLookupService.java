package tr.org.tspb.service;

import static tr.org.tspb.constants.ProjectConstants.*;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import org.bson.Document;
import org.bson.types.ObjectId;
import tr.org.tspb.util.qualifier.KeepOpenQualifier;
import tr.org.tspb.util.tools.MongoDbUtilIntr;

/**
 * Headless, stateless service resolving dropdown / autocomplete lookup options
 * for dynamic FMS form fields from {@code CONFIG_DB} field {@code items} metadata
 * (supporting both legacy flat {@code items} and Schema v1.1.0+ {@code items.list} / {@code items.ref}).
 */
@ApplicationScoped
public class FieldLookupService {

    public static final int DEFAULT_LIMIT = 50;
    public static final int MAX_LIMIT = 500;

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
        return resolveFieldOptions(fieldDoc, defaultDb, search, limit, Collections.emptySet());
    }

    public List<Map<String, Object>> resolveFieldOptions(
            Document fieldDoc,
            String defaultDb,
            String search,
            int limit,
            Collection<String> roles) {
        if (fieldDoc == null) {
            return Collections.emptyList();
        }
        Object itemsObj = fieldDoc.get(ITEMS);
        if (itemsObj == null) {
            return Collections.emptyList();
        }

        int safeLimit = limit <= 0 ? DEFAULT_LIMIT : Math.min(limit, MAX_LIMIT);
        String needle = search != null ? search.trim().toLowerCase() : "";

        // Case 1: Legacy direct list of values
        if (itemsObj instanceof List<?> staticList) {
            return extractStaticListOptions(staticList, needle, safeLimit);
        }

        if (!(itemsObj instanceof Document itemsDoc)) {
            return Collections.emptyList();
        }

        // Case 2: Schema v1.1.0+ static list: items.type == "list" or items.list == [...]
        Object nestedListObj = itemsDoc.get("list");
        if (nestedListObj instanceof List<?> nestedList && !nestedList.isEmpty()) {
            return extractStaticListOptions(nestedList, needle, safeLimit);
        }

        // Case 3: Dynamic MongoDB lookup table (supports both items.ref.{...} and legacy flat items.{...})
        if (mongoDbUtil == null) {
            return Collections.emptyList();
        }

        Document refDoc = itemsDoc.get("ref") instanceof Document r ? r : itemsDoc;

        String db = refDoc.getString(FORM_DB);
        if (db == null || db.isBlank()) {
            db = itemsDoc.getString(FORM_DB);
        }
        if (db == null || db.isBlank()) {
            db = defaultDb;
        }

        String table = firstNonBlank(
                refDoc.getString("itemTable"),
                refDoc.getString("table"),
                refDoc.getString(COLLECTION),
                itemsDoc.getString("itemTable"),
                itemsDoc.getString("table"),
                itemsDoc.getString(COLLECTION));

        if (db == null || db.isBlank() || table == null || table.isBlank()) {
            return Collections.emptyList();
        }

        Set<String> roleSet = roles != null ? new HashSet<>(roles) : Collections.emptySet();
        Document query = resolveQuery(refDoc, itemsDoc, roleSet);

        List<String> viewFields = resolveViewFields(refDoc, roles);
        String primaryLabelField = viewFields.isEmpty() ? NAME : viewFields.get(0);

        if (!needle.isEmpty()) {
            query.append(primaryLabelField, new Document("$regex", Pattern.quote(search.trim())).append("$options", "i"));
        }

        Document sortDoc = resolveSort(refDoc, primaryLabelField, roleSet);

        List<Document> docs = mongoDbUtil.find(db, table, query, sortDoc, safeLimit);
        if (docs == null || docs.isEmpty()) {
            return Collections.emptyList();
        }

        List<Map<String, Object>> result = new ArrayList<>(docs.size());
        for (Document doc : docs) {
            Object idVal = doc.get(MONGO_ID);
            String idStr = idVal instanceof ObjectId oid ? oid.toHexString() : (idVal != null ? idVal.toString() : null);
            String label = buildLabel(doc, viewFields, idStr);

            Map<String, Object> opt = new LinkedHashMap<>();
            opt.put("value", idStr);
            opt.put("label", label);
            if (doc.get(CODE) != null) {
                opt.put("code", doc.get(CODE).toString());
            }
            if (Boolean.TRUE.equals(doc.get("readonly")) || Boolean.TRUE.equals(doc.get("readOnly"))) {
                opt.put("readonly", true);
            }
            result.add(opt);
        }
        return result;
    }

    private List<Map<String, Object>> extractStaticListOptions(List<?> list, String needle, int safeLimit) {
        List<Map<String, Object>> result = new ArrayList<>();
        for (Object item : list) {
            if (item == null) {
                continue;
            }
            String value;
            String label;
            Boolean readonly = null;
            if (item instanceof Document d) {
                Object c = d.get(CODE);
                Object n = d.get(NAME);
                value = c != null ? c.toString() : (n != null ? n.toString() : "");
                label = n != null ? n.toString() : value;
                if (Boolean.TRUE.equals(d.get("readonly")) || Boolean.TRUE.equals(d.get("readOnly"))) {
                    readonly = Boolean.TRUE;
                }
            } else {
                value = item.toString();
                label = value;
            }
            if (!needle.isEmpty() && !label.toLowerCase().contains(needle)) {
                continue;
            }
            Map<String, Object> opt = new LinkedHashMap<>();
            opt.put("value", value);
            opt.put("label", label);
            if (Boolean.TRUE.equals(readonly)) {
                opt.put("readonly", true);
            }
            result.add(opt);
            if (result.size() >= safeLimit) {
                break;
            }
        }
        return result;
    }

    private List<String> resolveViewFields(Document refDoc, Collection<String> roles) {
        Set<String> roleSet = roles != null ? new HashSet<>(roles) : Collections.emptySet();
        Object view = refDoc.get("view");
        if (view instanceof List<?> viewList && !viewList.isEmpty()) {
            List<Map.Entry<String, Integer>> ordered = new ArrayList<>();
            int idx = 0;
            for (Object entry : viewList) {
                if (entry instanceof Document d) {
                    Object permit = d.get("permit");
                    if (permit != null && !isPermitted(roleSet, permit)) {
                        continue;
                    }
                    Object k = d.get("key");
                    Object o = d.get(ORDER);
                    if (k != null && !k.toString().isBlank()) {
                        int ord = o instanceof Number n ? n.intValue() : idx;
                        ordered.add(Map.entry(k.toString().trim(), ord));
                    }
                } else if (entry != null && !entry.toString().isBlank()) {
                    ordered.add(Map.entry(entry.toString().trim(), idx));
                }
                idx++;
            }
            ordered.sort(Comparator.comparingInt(Map.Entry::getValue));
            List<String> keys = new ArrayList<>(ordered.size());
            for (Map.Entry<String, Integer> e : ordered) {
                keys.add(e.getKey());
            }
            if (!keys.isEmpty()) {
                return keys;
            }
        }
        if (view instanceof String s && !s.isBlank()) {
            return Collections.singletonList(s.trim());
        }
        return Collections.singletonList(NAME);
    }

    private boolean isPermitted(Set<String> roleSet, Object permit) {
        if (permit == null) {
            return true;
        }
        if (roleSet == null || roleSet.isEmpty()) {
            return false;
        }
        if (permit instanceof List<?> list) {
            for (Object item : list) {
                if (item != null && roleSet.contains(item.toString().trim())) {
                    return true;
                }
            }
            return false;
        }
        if (permit instanceof String s) {
            for (String token : s.split("[,]+")) {
                if (roleSet.contains(token.trim())) {
                    return true;
                }
            }
        }
        return false;
    }

    private Document resolveQuery(Document refDoc, Document itemsDoc, Set<String> roleSet) {
        Document qDoc = refDoc.get(QUERY) instanceof Document q ? q
                : (itemsDoc.get(QUERY) instanceof Document iq ? iq : null);
        if (qDoc == null || qDoc.isEmpty()) {
            return new Document();
        }
        // Schema v1.1.0+ structured query: { list: [ { key, string-value | number-value | array-value | ... } ] }
        if (qDoc.get("list") instanceof List<?> listItems) {
            Document result = new Document();
            for (Object item : listItems) {
                if (!(item instanceof Document d)) {
                    continue;
                }
                if (d.get("roles") != null && !isPermitted(roleSet, d.get("roles"))) {
                    continue;
                }
                String key = d.getString("key");
                if (key == null || key.isBlank()) {
                    continue;
                }
                if (d.get("string-value") != null) {
                    result.put(key, d.get("string-value"));
                } else if (d.get("number-value") != null) {
                    result.put(key, d.get("number-value"));
                } else if (d.get("array-value") instanceof List<?> strList) {
                    result.put(key, new Document(DOLAR_IN, strList));
                } else if (d.get("array-number") instanceof List<?> numList) {
                    result.put(key, new Document(DOLAR_IN, numList));
                } else if (d.get("boolean-value") != null) {
                    result.put(key, d.get("boolean-value"));
                } else if (d.get("value") != null) {
                    result.put(key, d.get("value"));
                }
            }
            return result;
        }
        // Skip script-only query definitions ({ func: "..." }) rather than sending "func" to MongoDB
        if (qDoc.containsKey("func")) {
            return new Document();
        }
        return new Document(qDoc);
    }

    private Document resolveSort(Document refDoc, String primaryLabelField, Set<String> roleSet) {
        Object sortObj = refDoc.get("sort");
        if (sortObj instanceof Document sDoc && !sDoc.isEmpty()) {
            // Schema v1.1.0+ structured sort: { list: [ { key, value: 1|-1, roles? } ] }
            if (sDoc.get("list") instanceof List<?> listItems) {
                Document resolved = new Document();
                for (Object item : listItems) {
                    if (!(item instanceof Document d)) {
                        continue;
                    }
                    if (d.get("roles") != null && !isPermitted(roleSet, d.get("roles"))) {
                        continue;
                    }
                    String key = d.getString("key");
                    Object val = d.get("value");
                    if (key != null && !key.isBlank() && val instanceof Number n) {
                        resolved.put(key, n.intValue() < 0 ? -1 : 1);
                    }
                }
                if (!resolved.isEmpty()) {
                    return resolved;
                }
            } else if (!sDoc.containsKey("func")) {
                // Legacy flat sort document: verify all values are numeric 1 / -1
                Document validated = new Document();
                for (Map.Entry<String, Object> e : sDoc.entrySet()) {
                    if (e.getValue() instanceof Number n) {
                        validated.put(e.getKey(), n.intValue() < 0 ? -1 : 1);
                    }
                }
                if (!validated.isEmpty()) {
                    return validated;
                }
            }
        }
        return new Document(ORDER, 1).append(primaryLabelField, 1);
    }

    private String buildLabel(Document doc, List<String> viewFields, String fallback) {
        List<String> parts = new ArrayList<>();
        for (String vf : viewFields) {
            Object v = doc.get(vf);
            if (v != null && !v.toString().isBlank()) {
                parts.add(v.toString().trim());
            }
        }
        if (!parts.isEmpty()) {
            return String.join(" / ", parts);
        }
        Object nameVal = doc.get(NAME);
        if (nameVal != null && !nameVal.toString().isBlank()) {
            return nameVal.toString().trim();
        }
        return fallback != null ? fallback : "";
    }

    private static String firstNonBlank(String... candidates) {
        for (String c : candidates) {
            if (c != null && !c.isBlank()) {
                return c.trim();
            }
        }
        return null;
    }
}
