package tr.org.tspb.web.service;

import static tr.org.tspb.constants.ProjectConstants.FORMS;
import static tr.org.tspb.constants.ProjectConstants.MONGO_ID;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Date;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.bson.Document;
import org.bson.types.ObjectId;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tr.org.tspb.util.qualifier.KeepOpenQualifier;
import tr.org.tspb.util.tools.MongoDbUtilIntr;
import tr.org.tspb.web.api.ApiException;
import tr.org.tspb.web.api.v1.dto.FormDefinitionDto;
import tr.org.tspb.web.api.v1.dto.FormFieldDto;
import tr.org.tspb.web.api.v1.dto.PagedRecordsDto;

/**
 * Stateless, JSF-free service for reading paginated dynamic form records from MongoDB
 * after enforcing form-level role authorization via {@link FormMetadataService}.
 */
@ApplicationScoped
public class FormDataService {

    private static final Logger LOGGER = LoggerFactory.getLogger(FormDataService.class);

    public static final int DEFAULT_LIMIT = 50;
    public static final int MAX_LIMIT = 200;

    @Inject
    @KeepOpenQualifier
    private MongoDbUtilIntr mongoDbUtil;

    @Inject
    private FormMetadataService formMetadataService;

    public FormDataService() {
    }

    /** Package-private constructor for unit testing. */
    FormDataService(MongoDbUtilIntr mongoDbUtil, FormMetadataService formMetadataService) {
        this.mongoDbUtil = mongoDbUtil;
        this.formMetadataService = formMetadataService;
    }

    public PagedRecordsDto listRecords(
            String projectKey,
            String formKey,
            Collection<String> roles,
            int skip,
            int limit) {
        FormDefinitionDto form = resolveAuthorizedForm(projectKey, formKey, roles);

        int safeSkip = Math.max(0, skip);
        int safeLimit = limit <= 0 ? DEFAULT_LIMIT : Math.min(limit, MAX_LIMIT);

        Document filter = new Document();
        try {
            long total = mongoDbUtil.count(form.getDb(), form.getTable(), filter);
            List<Document> docs = mongoDbUtil.findSkipLimit(form.getDb(), form.getTable(), filter, safeSkip, safeLimit);

            List<Map<String, Object>> items = new ArrayList<>();
            if (docs != null) {
                for (Document doc : docs) {
                    items.add(sanitizeDocument(doc));
                }
            }
            return new PagedRecordsDto(form.getProjectKey(), form.getFormKey(), safeSkip, safeLimit, total, items);
        } catch (ApiException ex) {
            throw ex;
        } catch (Exception ex) {
            LOGGER.error("Failed to list records for [{}.{}] ({}.{})",
                    projectKey, formKey, form.getDb(), form.getTable(), ex);
            throw ApiException.internalError(
                    "records_load_failed",
                    "Kayıtlar yüklenirken bir hata oluştu.",
                    ex);
        }
    }

    public Map<String, Object> getRecordById(
            String projectKey,
            String formKey,
            String recordId,
            Collection<String> roles) {
        if (recordId == null || !ObjectId.isValid(recordId.trim())) {
            throw ApiException.badRequest("invalid_record_id", "Geçersiz kayıt kimliği.");
        }

        FormDefinitionDto form = resolveAuthorizedForm(projectKey, formKey, roles);

        Document doc;
        try {
            doc = mongoDbUtil.findOne(
                    form.getDb(),
                    form.getTable(),
                    new Document(MONGO_ID, new ObjectId(recordId.trim())));
        } catch (Exception ex) {
            LOGGER.error("Failed to load record [{}] for [{}.{}]", recordId, projectKey, formKey, ex);
            throw ApiException.internalError(
                    "record_load_failed",
                    "Kayıt yüklenirken bir hata oluştu.",
                    ex);
        }

        if (doc == null) {
            throw ApiException.notFound("record_not_found", "İstenen kayıt bulunamadı.");
        }
        return sanitizeDocument(doc);
    }

    public Map<String, Object> createRecord(
            String projectKey,
            String formKey,
            Map<String, Object> payload,
            String username,
            Collection<String> roles) {
        if (payload == null || payload.isEmpty()) {
            throw ApiException.badRequest("empty_payload", "Kayıt verisi boş olamaz.");
        }

        FormDefinitionDto form = resolveAuthorizedForm(projectKey, formKey, roles);
        validateRequiredFields(form, payload);

        ObjectId newId = new ObjectId();
        Date now = new Date();
        Document doc = new Document();
        for (Map.Entry<String, Object> entry : payload.entrySet()) {
            if (!MONGO_ID.equals(entry.getKey())) {
                doc.append(entry.getKey(), entry.getValue());
            }
        }
        doc.append(MONGO_ID, newId);
        doc.putIfAbsent(FORMS, form.getFormKey());
        doc.append("createdBy", username);
        doc.append("createdAt", now);
        doc.append("updatedBy", username);
        doc.append("updatedAt", now);

        try {
            mongoDbUtil.insertOne(form.getDb(), form.getTable(), doc);
            LOGGER.info("Created record [{}] in {}.{} by [{}]", newId.toHexString(), form.getDb(), form.getTable(), username);
            return sanitizeDocument(doc);
        } catch (Exception ex) {
            LOGGER.error("Failed to create record in {}.{}", form.getDb(), form.getTable(), ex);
            throw ApiException.internalError(
                    "record_create_failed",
                    "Kaydetme işlemi sırasında bir hata oluştu.",
                    ex);
        }
    }

    public Map<String, Object> updateRecord(
            String projectKey,
            String formKey,
            String recordId,
            Map<String, Object> payload,
            String username,
            Collection<String> roles) {
        if (recordId == null || !ObjectId.isValid(recordId.trim())) {
            throw ApiException.badRequest("invalid_record_id", "Geçersiz kayıt kimliği.");
        }
        if (payload == null || payload.isEmpty()) {
            throw ApiException.badRequest("empty_payload", "Güncellenecek veri boş olamaz.");
        }

        FormDefinitionDto form = resolveAuthorizedForm(projectKey, formKey, roles);
        ObjectId oid = new ObjectId(recordId.trim());
        Document filter = new Document(MONGO_ID, oid);

        Document existing;
        try {
            existing = mongoDbUtil.findOne(form.getDb(), form.getTable(), filter);
        } catch (Exception ex) {
            LOGGER.error("Failed to check existing record [{}] in {}.{}", recordId, form.getDb(), form.getTable(), ex);
            throw ApiException.internalError(
                    "record_update_failed",
                    "Güncelleme işlemi sırasında bir hata oluştu.",
                    ex);
        }
        if (existing == null) {
            throw ApiException.notFound("record_not_found", "Güncellenecek kayıt bulunamadı.");
        }

        Set<String> readonlyKeys = collectReadonlyKeys(form);
        Document changes = new Document();
        for (Map.Entry<String, Object> entry : payload.entrySet()) {
            String key = entry.getKey();
            if (MONGO_ID.equals(key) || "createdBy".equals(key) || "createdAt".equals(key) || readonlyKeys.contains(key)) {
                continue;
            }
            changes.append(key, entry.getValue());
        }
        if (changes.isEmpty()) {
            throw ApiException.badRequest("no_updatable_fields", "Güncellenebilir alan bulunamadı.");
        }

        Date now = new Date();
        changes.append("updatedBy", username);
        changes.append("updatedAt", now);

        try {
            mongoDbUtil.updateOne(form.getDb(), form.getTable(), filter, changes);
            LOGGER.info("Updated record [{}] in {}.{} by [{}]", oid.toHexString(), form.getDb(), form.getTable(), username);
            Document merged = new Document(existing);
            merged.putAll(changes);
            return sanitizeDocument(merged);
        } catch (Exception ex) {
            LOGGER.error("Failed to update record [{}] in {}.{}", recordId, form.getDb(), form.getTable(), ex);
            throw ApiException.internalError(
                    "record_update_failed",
                    "Güncelleme işlemi sırasında bir hata oluştu.",
                    ex);
        }
    }

    public void deleteRecord(
            String projectKey,
            String formKey,
            String recordId,
            Collection<String> roles) {
        if (recordId == null || !ObjectId.isValid(recordId.trim())) {
            throw ApiException.badRequest("invalid_record_id", "Geçersiz kayıt kimliği.");
        }

        FormDefinitionDto form = resolveAuthorizedForm(projectKey, formKey, roles);
        ObjectId oid = new ObjectId(recordId.trim());
        Document filter = new Document(MONGO_ID, oid);

        try {
            Document existing = mongoDbUtil.findOne(form.getDb(), form.getTable(), filter);
            if (existing == null) {
                throw ApiException.notFound("record_not_found", "Silinecek kayıt bulunamadı.");
            }
            mongoDbUtil.deleteOne(form.getDb(), form.getTable(), filter);
            LOGGER.info("Deleted record [{}] from {}.{}", oid.toHexString(), form.getDb(), form.getTable());
        } catch (ApiException ex) {
            throw ex;
        } catch (Exception ex) {
            LOGGER.error("Failed to delete record [{}] from {}.{}", recordId, form.getDb(), form.getTable(), ex);
            throw ApiException.internalError(
                    "record_delete_failed",
                    "Silme işlemi sırasında bir hata oluştu.",
                    ex);
        }
    }

    private void validateRequiredFields(FormDefinitionDto form, Map<String, Object> payload) {
        if (form.getFields() == null) {
            return;
        }
        for (FormFieldDto field : form.getFields()) {
            if (!field.isRequired() || !field.isRendered() || field.isReadonly()) {
                continue;
            }
            Object val = payload.get(field.getKey());
            if (val == null || (val instanceof String s && s.isBlank())) {
                String label = field.getName() != null ? field.getName() : field.getKey();
                throw ApiException.badRequest("missing_required_field", "Zorunlu alan eksik: " + label);
            }
        }
    }

    private Set<String> collectReadonlyKeys(FormDefinitionDto form) {
        Set<String> keys = new HashSet<>();
        if (form.getFields() != null) {
            for (FormFieldDto field : form.getFields()) {
                if (field.isReadonly() && field.getKey() != null) {
                    keys.add(field.getKey());
                }
            }
        }
        return keys;
    }

    private FormDefinitionDto resolveAuthorizedForm(String projectKey, String formKey, Collection<String> roles) {
        FormDefinitionDto form = formMetadataService.getFormDefinition(projectKey, formKey, roles);
        if (form.getDb() == null || form.getDb().isBlank()
                || form.getTable() == null || form.getTable().isBlank()) {
            throw ApiException.badRequest("form_storage_unconfigured", "Form veri kaynağı tanımlı değil.");
        }
        return form;
    }

    /**
     * Converts a BSON {@link Document} into a JSON-serializable map
     * ({@link ObjectId} -> hex string, {@link Date} -> ISO-8601 string).
     */
    Map<String, Object> sanitizeDocument(Document doc) {
        if (doc == null) {
            return Collections.emptyMap();
        }
        Map<String, Object> out = new LinkedHashMap<>();
        for (Map.Entry<String, Object> entry : doc.entrySet()) {
            out.put(entry.getKey(), sanitizeValue(entry.getValue()));
        }
        return out;
    }

    private Object sanitizeValue(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof ObjectId oid) {
            return oid.toHexString();
        }
        if (value instanceof Date date) {
            return date.toInstant().toString();
        }
        if (value instanceof Document nested) {
            return sanitizeDocument(nested);
        }
        if (value instanceof List<?> list) {
            List<Object> sanitized = new ArrayList<>(list.size());
            for (Object item : list) {
                sanitized.add(sanitizeValue(item));
            }
            return sanitized;
        }
        return value;
    }
}
