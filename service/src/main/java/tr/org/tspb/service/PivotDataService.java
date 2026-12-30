package tr.org.tspb.service;

import static tr.org.tspb.constants.ProjectConstants.FORMS;
import static tr.org.tspb.constants.ProjectConstants.MONGO_ID;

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
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tr.org.tspb.util.qualifier.KeepOpenQualifier;
import tr.org.tspb.util.tools.MongoDbUtilIntr;

/**
 * Headless, stateless service for querying and batch-saving N-dimensional pivot matrix cells.
 */
@ApplicationScoped
public class PivotDataService {

    private static final Logger LOGGER = LoggerFactory.getLogger(PivotDataService.class);

    @Inject
    @KeepOpenQualifier
    private MongoDbUtilIntr mongoDbUtil;

    public PivotDataService() {
    }

    /** Constructor for unit testing. */
    public PivotDataService(MongoDbUtilIntr mongoDbUtil) {
        this.mongoDbUtil = mongoDbUtil;
    }

    public Map<String, Object> queryMatrix(
            String db,
            String table,
            String formKey,
            List<String> xFields,
            List<String> yFields,
            List<String> zFields,
            List<String> measureFields,
            Map<String, Object> zFilter) {

        Document filter = buildBaseFilter(formKey, zFilter);
        List<Document> docs = mongoDbUtil != null ? mongoDbUtil.find(db, table, filter) : Collections.emptyList();

        List<Map<String, Object>> cells = new ArrayList<>();
        if (docs != null) {
            for (Document doc : docs) {
                cells.add(sanitizeDoc(doc));
            }
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("formKey", formKey);
        result.put("xFields", xFields);
        result.put("yFields", yFields);
        result.put("zFields", zFields);
        result.put("measureFields", measureFields);
        result.put("totalCells", cells.size());
        result.put("cells", cells);
        return result;
    }

    public int saveCells(
            String db,
            String table,
            String formKey,
            Map<String, Object> zFilter,
            List<String> coordinateFields,
            List<Map<String, Object>> cells,
            String username) {
        if (cells == null || cells.isEmpty()) {
            throw new IllegalArgumentException("At least one pivot cell is required");
        }

        Date now = new Date();
        Document baseFilter = buildBaseFilter(formKey, zFilter);
        int saved = 0;

        for (Map<String, Object> cell : cells) {
            if (cell == null || cell.isEmpty()) {
                continue;
            }
            Document search = new Document(baseFilter);
            Document record = new Document(baseFilter);

            for (Map.Entry<String, Object> entry : cell.entrySet()) {
                String k = entry.getKey();
                if (k == null || MONGO_ID.equals(k) || k.endsWith("_label") || "updatedAt".equals(k) || "updatedBy".equals(k)) {
                    continue;
                }
                record.put(k, convertIdIfHex(k, entry.getValue()));
            }
            if (coordinateFields != null) {
                for (String coord : coordinateFields) {
                    if (record.containsKey(coord)) {
                        search.put(coord, record.get(coord));
                    }
                }
            }
            if (username != null && !username.isBlank()) {
                record.put("updatedBy", username);
                record.put("operatorLdapUid", username);
            }
            record.put("updatedAt", now);
            record.put("upsertDate", now);

            LOGGER.info("Upserting pivot cell into {}.{} search={} keys={}", db, table, search, record.keySet());
            mongoDbUtil.upsertOne(db, table, search, record);
            saved++;
        }

        LOGGER.info("Saved {} pivot cells into {}.{} for form [{}]", saved, db, table, formKey);
        return saved;
    }

    private Document buildBaseFilter(String formKey, Map<String, Object> zFilter) {
        Document filter = new Document();
        if (formKey != null && !formKey.isBlank()) {
            filter.put(FORMS, formKey);
        }
        if (zFilter != null) {
            for (Map.Entry<String, Object> entry : zFilter.entrySet()) {
                if (entry.getKey() != null && entry.getValue() != null) {
                    filter.put(entry.getKey(), convertIdIfHex(entry.getKey(), entry.getValue()));
                }
            }
        }
        return filter;
    }

    private Object convertIdIfHex(String key, Object value) {
        if (value instanceof String s && ObjectId.isValid(s) && s.length() == 24) {
            return new ObjectId(s);
        }
        return value;
    }

    private Map<String, Object> sanitizeDoc(Document doc) {
        Map<String, Object> map = new LinkedHashMap<>();
        for (Map.Entry<String, Object> e : doc.entrySet()) {
            Object v = e.getValue();
            if (v instanceof ObjectId oid) {
                map.put(e.getKey(), oid.toHexString());
            } else if (v instanceof Date d) {
                map.put(e.getKey(), d.toInstant().toString());
            } else if (v instanceof Document nested) {
                map.put(e.getKey(), sanitizeDoc(nested));
            } else {
                map.put(e.getKey(), v);
            }
        }
        return map;
    }
}
