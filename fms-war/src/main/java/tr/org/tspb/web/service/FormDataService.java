package tr.org.tspb.web.service;

import static tr.org.tspb.constants.ProjectConstants.ARCHITECT_ROLE;
import static tr.org.tspb.constants.ProjectConstants.CONFIG_DB;
import static tr.org.tspb.constants.ProjectConstants.DELEGATED_MEMBER_FIELD_NAME;
import static tr.org.tspb.constants.ProjectConstants.DELEGATE_DB_NAME;
import static tr.org.tspb.constants.ProjectConstants.DELEGATE_TABLE_NAME;
import static tr.org.tspb.constants.ProjectConstants.DELEGATING_MEMBER_FIELD_NAME;
import static tr.org.tspb.constants.ProjectConstants.FORMS;
import static tr.org.tspb.constants.ProjectConstants.FORM_KEY;
import static tr.org.tspb.constants.ProjectConstants.MONGO_ID;
import static tr.org.tspb.constants.ProjectConstants.NAME;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Date;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.bson.Document;
import org.bson.types.ObjectId;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tr.org.tspb.datamodel.dao.TagLogin;
import tr.org.tspb.service.TableQueryService;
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

    private static final long PROPERTIES_CACHE_TTL_MS = 300_000L;
    private static final long MEMBER_CACHE_TTL_MS = 60_000L;
    private static final long FK_LABEL_CACHE_TTL_MS = 60_000L;

    private record CachedValue<T>(T value, long expiresAtMs) {}

    private volatile CachedValue<Document> productPropsCache;
    private final Map<String, CachedValue<List<ObjectId>>> eligibleMembersCache = new ConcurrentHashMap<>();
    private final Map<String, CachedValue<String>> fkLabelCache = new ConcurrentHashMap<>();

    public void clearCaches() {
        productPropsCache = null;
        eligibleMembersCache.clear();
        fkLabelCache.clear();
    }

    @Inject
    @KeepOpenQualifier
    private MongoDbUtilIntr mongoDbUtil;

    @Inject
    private FormMetadataService formMetadataService;

    @Inject
    private TableQueryService tableQueryService;

    public FormDataService() {
    }

    /** Package-private constructor for unit testing. */
    FormDataService(MongoDbUtilIntr mongoDbUtil, FormMetadataService formMetadataService) {
        this.mongoDbUtil = mongoDbUtil;
        this.formMetadataService = formMetadataService;
        this.tableQueryService = new TableQueryService(mongoDbUtil);
    }

    public PagedRecordsDto listRecords(
            String projectKey,
            String formKey,
            Collection<String> roles,
            int skip,
            int limit) {
        return listRecords(projectKey, formKey, roles, null, skip, limit);
    }

    public PagedRecordsDto listRecords(
            String projectKey,
            String formKey,
            Collection<String> roles,
            String memberLookupKey,
            int skip,
            int limit) {
        FormDefinitionDto form = resolveAuthorizedForm(projectKey, formKey, roles);

        int safeSkip = Math.max(0, skip);
        int safeLimit = limit <= 0 ? DEFAULT_LIMIT : Math.min(limit, MAX_LIMIT);

        Document filter = new Document();
        if (!applyMemberScope(filter, form, roles, memberLookupKey)) {
            return new PagedRecordsDto(form.getProjectKey(), form.getFormKey(), safeSkip, safeLimit, 0L, Collections.emptyList());
        }
        try {
            TableQueryService querySvc = tableQueryService != null ? tableQueryService : new TableQueryService(mongoDbUtil);
            long total = querySvc.countRecords(form.getDb(), form.getTable(), filter);
            List<Document> docs = querySvc.findRecordsPaged(form.getDb(), form.getTable(), filter, safeSkip, safeLimit);

            List<Map<String, Object>> items = new ArrayList<>();
            if (docs != null) {
                for (Document doc : docs) {
                    items.add(sanitizeDocument(doc));
                }
                enrichForeignKeyLabels(form, docs, items);
                querySvc.enrichOwnershipSummaryIfApplicable(form.getFormCode(), form.getLoginFkField(), items);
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
        return getRecordById(projectKey, formKey, recordId, roles, null);
    }

    public Map<String, Object> getRecordById(
            String projectKey,
            String formKey,
            String recordId,
            Collection<String> roles,
            String memberLookupKey) {
        if (recordId == null || !ObjectId.isValid(recordId.trim())) {
            throw ApiException.badRequest("invalid_record_id", "Geçersiz kayıt kimliği.");
        }

        FormDefinitionDto form = resolveAuthorizedForm(projectKey, formKey, roles);

        Document filter = new Document(MONGO_ID, new ObjectId(recordId.trim()));
        if (!applyMemberScope(filter, form, roles, memberLookupKey)) {
            throw ApiException.notFound("record_not_found", "İstenen kayıt bulunamadı.");
        }

        Document doc;
        try {
            doc = mongoDbUtil.findOne(form.getDb(), form.getTable(), filter);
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
        Map<String, Object> sanitized = sanitizeDocument(doc);
        enrichForeignKeyLabels(form, Collections.singletonList(doc), Collections.singletonList(sanitized));
        return sanitized;
    }

    public Map<String, Object> createRecord(
            String projectKey,
            String formKey,
            Map<String, Object> payload,
            String username,
            Collection<String> roles) {
        return createRecord(projectKey, formKey, payload, username, null, roles);
    }

    public Map<String, Object> createRecord(
            String projectKey,
            String formKey,
            Map<String, Object> payload,
            String username,
            String memberLookupKey,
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
        if (requiresMemberScope(form, roles)) {
            ObjectId memberId = resolveMemberObjectId(memberLookupKey);
            if (memberId == null) {
                throw ApiException.forbidden("Bu işlem için kurum kaydınız bulunamadı.");
            }
            doc.put(form.getLoginFkField(), memberId);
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
        return updateRecord(projectKey, formKey, recordId, payload, username, null, roles);
    }

    public Map<String, Object> updateRecord(
            String projectKey,
            String formKey,
            String recordId,
            Map<String, Object> payload,
            String username,
            String memberLookupKey,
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
        if (!applyMemberScope(filter, form, roles, memberLookupKey)) {
            throw ApiException.notFound("record_not_found", "Güncellenecek kayıt bulunamadı.");
        }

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
        deleteRecord(projectKey, formKey, recordId, roles, null);
    }

    public void deleteRecord(
            String projectKey,
            String formKey,
            String recordId,
            Collection<String> roles,
            String memberLookupKey) {
        if (recordId == null || !ObjectId.isValid(recordId.trim())) {
            throw ApiException.badRequest("invalid_record_id", "Geçersiz kayıt kimliği.");
        }

        FormDefinitionDto form = resolveAuthorizedForm(projectKey, formKey, roles);
        ObjectId oid = new ObjectId(recordId.trim());
        Document filter = new Document(MONGO_ID, oid);
        if (!applyMemberScope(filter, form, roles, memberLookupKey)) {
            throw ApiException.notFound("record_not_found", "Silinecek kayıt bulunamadı.");
        }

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

    private boolean requiresMemberScope(FormDefinitionDto form, Collection<String> roles) {
        if (form.getLoginFkField() == null || form.getLoginFkField().isBlank()) {
            return false;
        }
        return !isAdminOrViewer(form, roles);
    }

    private boolean isAdminOrViewer(FormDefinitionDto form, Collection<String> roles) {
        if (roles == null || roles.isEmpty()) {
            return false;
        }
        if (roles.contains(ARCHITECT_ROLE)) {
            return true;
        }
        String adminAndViewer = form.getAdminAndViewerRole();
        if (adminAndViewer != null && !adminAndViewer.isBlank()) {
            for (String candidate : adminAndViewer.split(",")) {
                String trimmed = candidate.trim();
                if (!trimmed.isEmpty() && roles.contains(trimmed)) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * Applies row-level member scoping for non-admin/non-viewer users.
     *
     * @return {@code false} if the caller has no eligible member IDs (so no records may be returned)
     */
    private boolean applyMemberScope(
            Document filter,
            FormDefinitionDto form,
            Collection<String> roles,
            String memberLookupKey) {
        if (!requiresMemberScope(form, roles)) {
            return true;
        }
        if (memberLookupKey == null || memberLookupKey.isBlank()) {
            return false;
        }
        List<ObjectId> eligibleIds = resolveEligibleMemberIds(memberLookupKey);
        if (eligibleIds.isEmpty()) {
            return false;
        }
        filter.append(form.getLoginFkField(), new Document("$in", eligibleIds));
        return true;
    }

    public List<ObjectId> resolveEligibleMemberIds(String memberLookupKey) {
        String key = memberLookupKey.trim();
        long now = System.currentTimeMillis();
        CachedValue<List<ObjectId>> cached = eligibleMembersCache.get(key);
        if (cached != null && cached.expiresAtMs() > now) {
            return cached.value();
        }

        ObjectId ownId = resolveMemberObjectId(key);
        if (ownId == null) {
            return Collections.emptyList();
        }
        List<ObjectId> ids = new ArrayList<>();
        ids.add(ownId);

        try {
            Document props = loadProductProperties();
            if (props != null) {
                String delegateDb = props.getString(DELEGATE_DB_NAME);
                if (delegateDb == null || delegateDb.isBlank()) {
                    delegateDb = "uysdb";
                }
                String delegateTable = props.getString(DELEGATE_TABLE_NAME);
                if (delegateTable == null || delegateTable.isBlank()) {
                    delegateTable = "member_eimza_info";
                }
                String delegatedField = props.getString(DELEGATED_MEMBER_FIELD_NAME);
                String delegatingField = props.getString(DELEGATING_MEMBER_FIELD_NAME);
                if (delegatedField != null && delegatingField != null) {
                    List<Document> delegations = mongoDbUtil.find(
                            delegateDb,
                            delegateTable,
                            new Document("status", "000").append(delegatedField, ownId));
                    if (delegations != null) {
                        for (Document d : delegations) {
                            ObjectId delegatingId = d.getObjectId(delegatingField);
                            if (delegatingId != null && !ids.contains(delegatingId)) {
                                ids.add(delegatingId);
                            }
                        }
                    }
                }
            }
        } catch (Exception ex) {
            LOGGER.warn("Could not resolve delegations for member [{}]: {}", memberLookupKey, ex.getMessage());
        }
        List<ObjectId> immutable = Collections.unmodifiableList(ids);
        eligibleMembersCache.put(key, new CachedValue<>(immutable, now + MEMBER_CACHE_TTL_MS));
        return immutable;
    }

    private ObjectId resolveMemberObjectId(String memberLookupKey) {
        if (mongoDbUtil == null || memberLookupKey == null || memberLookupKey.isBlank()) {
            return null;
        }
        try {
            Document memberDoc = mongoDbUtil.findUserOne(memberLookupKey.trim());
            if (memberDoc != null && memberDoc.getObjectId(MONGO_ID) != null) {
                return memberDoc.getObjectId(MONGO_ID);
            }
            Document props = loadProductProperties();
            if (props != null && props.get("LOGIN") instanceof Document loginDoc) {
                TagLogin tagLogin = new TagLogin(loginDoc);
                if (tagLogin.getDb() != null && tagLogin.getTable() != null && tagLogin.getUsernanmeField() != null) {
                    Document fallback = mongoDbUtil.findOne(
                            tagLogin.getDb(),
                            tagLogin.getTable(),
                            new Document(tagLogin.getUsernanmeField(), memberLookupKey.trim()));
                    if (fallback != null) {
                        return fallback.getObjectId(MONGO_ID);
                    }
                }
            }
        } catch (Exception ex) {
            LOGGER.warn("Could not resolve member ObjectId for [{}]: {}", memberLookupKey, ex.getMessage());
        }
        return null;
    }

    private Document loadProductProperties() {
        if (mongoDbUtil == null) {
            return null;
        }
        long now = System.currentTimeMillis();
        CachedValue<Document> cached = productPropsCache;
        if (cached != null && cached.expiresAtMs() > now) {
            return cached.value();
        }
        Document props = mongoDbUtil.findOne(CONFIG_DB, "properties", new Document(FORM_KEY, "product"));
        if (props != null) {
            productPropsCache = new CachedValue<>(props, now + PROPERTIES_CACHE_TTL_MS);
        }
        return props;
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
     * Universal, component-type-aware display enrichment at the service layer:
     * <ul>
     *   <li>DB-backed lookup fields ({@code items.type = "ref"} / {@code lookupCollection}): batch-resolves
     *       {@link ObjectId} references in one {@code $in} query per field into {@code <fieldKey>_label}.</li>
     *   <li>Static option fields ({@code items.type = "list"} / {@code staticOptions}): maps stored codes
     *       to their translated display labels.</li>
     *   <li>{@code inputDate} / {@code calendar} fields: formats {@link Date} values using {@code datePattern}.</li>
     *   <li>{@code selectBooleanCheckbox} fields: formats booleans as {@code Evet} / {@code Hayır}.</li>
     * </ul>
     */
    public void enrichForeignKeyLabels(
            FormDefinitionDto form,
            List<Document> rawDocs,
            List<Map<String, Object>> sanitizedItems) {
        if (form.getFields() == null || rawDocs.isEmpty()) {
            return;
        }
        for (FormFieldDto field : form.getFields()) {
            String fieldKey = field.getKey();
            if (fieldKey == null || fieldKey.isBlank()) {
                continue;
            }
            String compType = field.getComponentType() != null ? field.getComponentType().toLowerCase() : "";

            // 1. Static code -> label lookup (items.type == "list")
            Map<String, String> staticOptions = field.getStaticOptions();
            if (staticOptions != null && !staticOptions.isEmpty()) {
                for (int i = 0; i < rawDocs.size() && i < sanitizedItems.size(); i++) {
                    Object val = rawDocs.get(i).get(fieldKey);
                    if (val instanceof List<?> list) {
                        List<String> labels = new ArrayList<>();
                        for (Object item : list) {
                            if (item != null) {
                                labels.add(staticOptions.getOrDefault(item.toString(), item.toString()));
                            }
                        }
                        if (!labels.isEmpty()) {
                            sanitizedItems.get(i).put(fieldKey + "_label", String.join(", ", labels));
                        }
                    } else if (val != null) {
                        String mapped = staticOptions.get(val.toString());
                        if (mapped != null) {
                            sanitizedItems.get(i).put(fieldKey + "_label", mapped);
                        }
                    }
                }
                continue;
            }

            // 2. Boolean checkbox formatting
            if (compType.contains("boolean") || compType.contains("checkbox")) {
                for (int i = 0; i < rawDocs.size() && i < sanitizedItems.size(); i++) {
                    Object val = rawDocs.get(i).get(fieldKey);
                    if (val instanceof Boolean b) {
                        sanitizedItems.get(i).put(fieldKey + "_label", b ? "Evet" : "Hayır");
                    }
                }
                continue;
            }

            // 3. Date / Calendar formatting
            if (compType.contains("date") || compType.contains("calendar")) {
                String pattern = (field.getDatePattern() != null && !field.getDatePattern().isBlank())
                        ? field.getDatePattern()
                        : "dd.MM.yyyy";
                SimpleDateFormat sdf;
                try {
                    sdf = new SimpleDateFormat(pattern);
                } catch (IllegalArgumentException ex) {
                    sdf = new SimpleDateFormat("dd.MM.yyyy");
                }
                for (int i = 0; i < rawDocs.size() && i < sanitizedItems.size(); i++) {
                    Object val = rawDocs.get(i).get(fieldKey);
                    if (val instanceof Date d) {
                        sanitizedItems.get(i).put(fieldKey + "_label", sdf.format(d));
                    }
                }
                continue;
            }

            // 4. DB-backed FK lookup (items.type == "ref" or legacy items.{db, itemTable|collection|table})
            String lookupCollection = field.getLookupCollection();
            if (mongoDbUtil == null || lookupCollection == null || lookupCollection.isBlank()) {
                continue;
            }
            String lookupDb = (field.getLookupDb() != null && !field.getLookupDb().isBlank())
                    ? field.getLookupDb()
                    : form.getDb();
            if (lookupDb == null || lookupDb.isBlank()) {
                continue;
            }

            Set<ObjectId> distinctIds = new HashSet<>();
            for (Document doc : rawDocs) {
                Object val = doc.get(fieldKey);
                if (val instanceof ObjectId oid) {
                    distinctIds.add(oid);
                } else if (val instanceof List<?> list) {
                    for (Object item : list) {
                        if (item instanceof ObjectId oid) {
                            distinctIds.add(oid);
                        }
                    }
                }
            }
            if (distinctIds.isEmpty()) {
                continue;
            }

            Map<String, String> idToLabel = new LinkedHashMap<>();
            List<ObjectId> uncachedIds = new ArrayList<>();
            long now = System.currentTimeMillis();
            String cachePrefix = lookupDb + ":" + lookupCollection + ":";

            for (ObjectId oid : distinctIds) {
                String hex = oid.toHexString();
                CachedValue<String> cached = fkLabelCache.get(cachePrefix + hex);
                if (cached != null && cached.expiresAtMs() > now) {
                    idToLabel.put(hex, cached.value());
                } else {
                    uncachedIds.add(oid);
                }
            }

            if (!uncachedIds.isEmpty()) {
                try {
                    List<Document> refDocs = mongoDbUtil.find(
                            lookupDb,
                            lookupCollection,
                            new Document(MONGO_ID, new Document("$in", uncachedIds)));
                    if (refDocs != null) {
                        for (Document refDoc : refDocs) {
                            ObjectId oid = refDoc.getObjectId(MONGO_ID);
                            if (oid != null) {
                                String label = formatLookupLabel(refDoc, field.getLookupViewFields());
                                if (label != null && !label.isBlank()) {
                                    String hex = oid.toHexString();
                                    idToLabel.put(hex, label);
                                    fkLabelCache.put(cachePrefix + hex, new CachedValue<>(label, now + FK_LABEL_CACHE_TTL_MS));
                                }
                            }
                        }
                    }
                } catch (Exception ex) {
                    LOGGER.warn("Could not resolve FK labels for field [{}] from {}.{}: {}",
                            fieldKey, lookupDb, lookupCollection, ex.getMessage());
                }
            }

            if (idToLabel.isEmpty()) {
                continue;
            }

            for (int i = 0; i < rawDocs.size() && i < sanitizedItems.size(); i++) {
                Object val = rawDocs.get(i).get(fieldKey);
                if (val instanceof ObjectId oid) {
                    String label = idToLabel.get(oid.toHexString());
                    if (label != null) {
                        sanitizedItems.get(i).put(fieldKey + "_label", label);
                    }
                } else if (val instanceof List<?> list) {
                    List<String> labels = new ArrayList<>();
                    for (Object item : list) {
                        if (item instanceof ObjectId oid) {
                            String label = idToLabel.get(oid.toHexString());
                            labels.add(label != null ? label : oid.toHexString());
                        }
                    }
                    if (!labels.isEmpty()) {
                        sanitizedItems.get(i).put(fieldKey + "_label", String.join(", ", labels));
                    }
                }
            }
        }
    }

    private String formatLookupLabel(Document refDoc, List<String> viewFields) {
        if (viewFields != null && !viewFields.isEmpty()) {
            List<String> parts = new ArrayList<>();
            for (String vf : viewFields) {
                Object v = refDoc.get(vf);
                if (v != null && !v.toString().isBlank()) {
                    parts.add(v.toString().trim());
                }
            }
            if (!parts.isEmpty()) {
                return String.join(" - ", parts);
            }
        }
        for (String fallback : new String[]{NAME, "title", "label", "code"}) {
            Object v = refDoc.get(fallback);
            if (v != null && !v.toString().isBlank()) {
                return v.toString().trim();
            }
        }
        return null;
    }

    /**
     * Enriches already-sanitized record maps (where {@link ObjectId}s are 24-char hex strings)
     * with human-readable {@code <fieldKey>_label} entries via {@link #enrichForeignKeyLabels}.
     */
    public void enrichSanitizedForeignKeyLabels(
            FormDefinitionDto form,
            List<Map<String, Object>> sanitizedItems) {
        if (form == null || sanitizedItems == null || sanitizedItems.isEmpty()) {
            return;
        }
        List<Document> syntheticDocs = new ArrayList<>(sanitizedItems.size());
        for (Map<String, Object> item : sanitizedItems) {
            Document d = new Document();
            if (item != null) {
                for (Map.Entry<String, Object> e : item.entrySet()) {
                    Object v = e.getValue();
                    if (v instanceof String s && s.length() == 24 && ObjectId.isValid(s)) {
                        d.put(e.getKey(), new ObjectId(s));
                    } else {
                        d.put(e.getKey(), v);
                    }
                }
            }
            syntheticDocs.add(d);
        }
        enrichForeignKeyLabels(form, syntheticDocs, sanitizedItems);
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
