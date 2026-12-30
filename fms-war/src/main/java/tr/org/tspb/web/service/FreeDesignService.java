package tr.org.tspb.web.service;

import static tr.org.tspb.constants.ProjectConstants.MONGO_ID;

import com.mongodb.client.model.Filters;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.HashSet;
import org.bson.Document;
import org.bson.types.ObjectId;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tr.org.tspb.datamodel.uys.freedesign.MyLicense;
import tr.org.tspb.util.qualifier.KeepOpenQualifier;
import tr.org.tspb.util.tools.MongoDbUtilIntr;
import tr.org.tspb.web.api.ApiException;
import tr.org.tspb.web.api.v1.dto.FormDefinitionDto;
import tr.org.tspb.web.api.v1.dto.FreeFormRecordDto;
import tr.org.tspb.web.api.v1.dto.PagedRecordsDto;

/**
 * Stateless, JSF-free service for free-designer records ({@code common} + {@code license})
 * and their GridFS attachments.
 * <p>
 * Shared by both {@code FreeDesignResource} (REST API) and {@code FreeDesigner} (JSF bridge).
 */
@ApplicationScoped
public class FreeDesignService {

    private static final Logger LOGGER = LoggerFactory.getLogger(FreeDesignService.class);

    public static final String FIELD_GROUP = "field_group";
    public static final String FIELD_GROUP_COMMON = "common";
    public static final String FIELD_GROUP_LICENSE = "license";
    public static final String JOIN_ID = "joinId";
    public static final String UPLOAD_GRIDFS_DB = "ion_uploaded_files";

    @Inject
    @KeepOpenQualifier
    private MongoDbUtilIntr mongoDbUtil;

    @Inject
    private FormMetadataService formMetadataService;

    @Inject
    private FormDataService formDataService;

    public FreeDesignService() {
    }

    /** Package-private constructor for unit testing. */
    FreeDesignService(
            MongoDbUtilIntr mongoDbUtil,
            FormMetadataService formMetadataService,
            FormDataService formDataService) {
        this.mongoDbUtil = mongoDbUtil;
        this.formMetadataService = formMetadataService;
        this.formDataService = formDataService;
    }

    public PagedRecordsDto listCommonRecords(
            String projectKey,
            String formKey,
            Collection<String> roles,
            int skip,
            int limit) {
        FormDefinitionDto form = resolveAuthorizedForm(projectKey, formKey, roles);

        int safeSkip = Math.max(0, skip);
        int safeLimit = limit <= 0 ? FormDataService.DEFAULT_LIMIT : Math.min(limit, FormDataService.MAX_LIMIT);

        Document filter = new Document(FIELD_GROUP, FIELD_GROUP_COMMON);
        try {
            long total = mongoDbUtil.count(form.getDb(), form.getTable(), filter);
            List<Document> docs = mongoDbUtil.findSkipLimit(form.getDb(), form.getTable(), filter, safeSkip, safeLimit);

            List<Map<String, Object>> items = new ArrayList<>();
            if (docs != null) {
                for (Document doc : docs) {
                    items.add(formDataService.sanitizeDocument(doc));
                }
            }
            return new PagedRecordsDto(form.getProjectKey(), form.getFormKey(), safeSkip, safeLimit, total, items);
        } catch (Exception ex) {
            LOGGER.error("Failed to list free-design common records for [{}.{}]", projectKey, formKey, ex);
            throw ApiException.internalError(
                    "free_records_load_failed",
                    "Kayıtlar yüklenirken bir hata oluştu.",
                    ex);
        }
    }

    public FreeFormRecordDto getRecordWithLicenses(
            String projectKey,
            String formKey,
            String recordId,
            Collection<String> roles) {
        if (recordId == null || !ObjectId.isValid(recordId.trim())) {
            throw ApiException.badRequest("invalid_record_id", "Geçersiz kayıt kimliği.");
        }

        FormDefinitionDto form = resolveAuthorizedForm(projectKey, formKey, roles);
        ObjectId oid = new ObjectId(recordId.trim());

        try {
            Document commonDoc = mongoDbUtil.findOne(form.getDb(), form.getTable(), new Document(MONGO_ID, oid));
            if (commonDoc == null) {
                throw ApiException.notFound("record_not_found", "İstenen kayıt bulunamadı.");
            }

            List<Map<String, Object>> licenses = new ArrayList<>();
            Object joinId = commonDoc.get(JOIN_ID);
            if (joinId != null) {
                Document licenseFilter = new Document(FIELD_GROUP, FIELD_GROUP_LICENSE).append(JOIN_ID, joinId);
                List<Document> licenseDocs = mongoDbUtil.find(form.getDb(), form.getTable(), licenseFilter);
                if (licenseDocs != null) {
                    for (Document lDoc : licenseDocs) {
                        licenses.add(formDataService.sanitizeDocument(lDoc));
                    }
                }
            }

            return new FreeFormRecordDto(
                    oid.toHexString(),
                    form.getProjectKey(),
                    form.getFormKey(),
                    formDataService.sanitizeDocument(commonDoc),
                    licenses);
        } catch (ApiException ex) {
            throw ex;
        } catch (Exception ex) {
            LOGGER.error("Failed to load free-design record [{}] for [{}.{}]", recordId, projectKey, formKey, ex);
            throw ApiException.internalError(
                    "free_record_load_failed",
                    "Kayıt yüklenirken bir hata oluştu.",
                    ex);
        }
    }

    public void deleteAttachment(String fileId) {
        if (fileId == null || !ObjectId.isValid(fileId.trim())) {
            throw ApiException.badRequest("invalid_file_id", "Geçersiz dosya kimliği.");
        }
        try {
            mongoDbUtil.removeFile(UPLOAD_GRIDFS_DB, new ObjectId(fileId.trim()));
            LOGGER.info("Removed GridFS attachment [{}] from {}", fileId, UPLOAD_GRIDFS_DB);
        } catch (Exception ex) {
            LOGGER.error("Failed to remove GridFS attachment [{}]", fileId, ex);
            throw ApiException.internalError(
                    "attachment_delete_failed",
                    "Dosya silme işlemi sırasında bir hata oluştu.",
                    ex);
        }
    }

    public FreeFormRecordDto getCurrentUserRecord(
            String projectKey,
            String formKey,
            Collection<String> roles,
            String memberLookupKey) {
        FormDefinitionDto form = resolveAuthorizedForm(projectKey, formKey, roles);
        Set<String> roleSet = roles != null ? new HashSet<>(roles) : Collections.emptySet();
        boolean isPyUser = roleSet.contains("pyuser");

        List<ObjectId> eligibleMemberIds = formDataService.resolveEligibleMemberIds(memberLookupKey);
        ObjectId primaryMemberId = eligibleMemberIds.isEmpty() ? null : eligibleMemberIds.get(0);

        Document commonFilter = new Document(FIELD_GROUP, FIELD_GROUP_COMMON);
        Document licenseFilter = new Document(FIELD_GROUP, FIELD_GROUP_LICENSE);
        if (primaryMemberId != null) {
            commonFilter.append("member", primaryMemberId);
            licenseFilter.append("member", primaryMemberId);
        }

        try {
            Document commonDoc = mongoDbUtil.findOne(form.getDb(), form.getTable(), commonFilter);
            Map<String, Object> sanitizedCommon = new LinkedHashMap<>();
            String recordId = null;
            if (commonDoc != null) {
                Object oidObj = commonDoc.get(MONGO_ID);
                if (oidObj instanceof ObjectId oid) {
                    recordId = oid.toHexString();
                }
                sanitizedCommon = formDataService.sanitizeDocument(commonDoc);
                formDataService.enrichForeignKeyLabels(
                        form,
                        Collections.singletonList(commonDoc),
                        Collections.singletonList(sanitizedCommon));
            } else if (primaryMemberId != null) {
                Document stub = new Document("member", primaryMemberId);
                sanitizedCommon.put("member", primaryMemberId.toHexString());
                formDataService.enrichForeignKeyLabels(
                        form,
                        Collections.singletonList(stub),
                        Collections.singletonList(sanitizedCommon));
            }

            List<Document> savedLicenseDocs = mongoDbUtil.find(form.getDb(), form.getTable(), licenseFilter);
            Map<String, Document> savedByCode = new HashMap<>();
            if (savedLicenseDocs != null) {
                for (Document lDoc : savedLicenseDocs) {
                    Object code = lDoc.get(MyLicense.LICENSE_KEY);
                    if (code != null) {
                        savedByCode.put(code.toString(), lDoc);
                    }
                }
            }

            Map<String, MyLicense> catalog = isPyUser
                    ? MyLicense.getLicenceParentPys()
                    : MyLicense.getLicenceParent();
            List<MyLicense> ordered = new ArrayList<>(catalog.values());
            ordered.sort(Comparator.comparingInt(MyLicense::getOrderno));

            List<Map<String, Object>> licenseRows = new ArrayList<>(ordered.size());
            for (MyLicense tpl : ordered) {
                MyLicense wrapped = new MyLicense(tpl, roleSet);
                Document saved = savedByCode.get(wrapped.getLicenseCode());

                boolean inVal = saved != null && Boolean.TRUE.equals(saved.get(MyLicense.IN_KEY));
                boolean outVal = saved != null && Boolean.TRUE.equals(saved.get(MyLicense.OUT_KEY));
                boolean inoutVal = saved != null && Boolean.TRUE.equals(saved.get(MyLicense.IN_OUT_KEY));

                Map<String, Object> row = new LinkedHashMap<>();
                row.put("licenseCode", wrapped.getLicenseCode());
                row.put("licenseName", wrapped.getLicenseName());
                row.put("orderno", wrapped.getOrderno());
                row.put("style", wrapped.getStyle());
                row.put("in", inVal);
                row.put("out", outVal);
                row.put("inout", inoutVal);
                row.put("renderedIn", Boolean.TRUE.equals(wrapped.getRenderedIn()));
                row.put("renderedOut", Boolean.TRUE.equals(wrapped.getRenderedOut()));
                row.put("renderedInOut", Boolean.TRUE.equals(wrapped.getRenderedInOut()));
                row.put("readonlyIn", Boolean.TRUE.equals(wrapped.getReadonlyIn()));
                row.put("readonlyOut", Boolean.TRUE.equals(wrapped.getReadonlyOut()));
                row.put("readonlyInOut", Boolean.TRUE.equals(wrapped.getReadonlyInOut()));
                row.put("saveToDb", Boolean.TRUE.equals(wrapped.getSaveToDb()));
                licenseRows.add(row);
            }

            FreeFormRecordDto dto = new FreeFormRecordDto(
                    recordId, form.getProjectKey(), form.getFormKey(), sanitizedCommon, licenseRows);
            dto.setRenderedInOut(isPyUser);
            return dto;
        } catch (ApiException ex) {
            throw ex;
        } catch (Exception ex) {
            LOGGER.error("Failed to load current free-design record for [{}.{}]", projectKey, formKey, ex);
            throw ApiException.internalError(
                    "free_record_load_failed",
                    "Yetki belgesi formu yüklenirken bir hata oluştu.",
                    ex);
        }
    }

    public FreeFormRecordDto saveCurrentUserRecord(
            String projectKey,
            String formKey,
            Collection<String> roles,
            String memberLookupKey,
            String username,
            FreeFormRecordDto payload) {
        FormDefinitionDto form = resolveAuthorizedForm(projectKey, formKey, roles);
        List<ObjectId> eligibleMemberIds = formDataService.resolveEligibleMemberIds(memberLookupKey);
        if (eligibleMemberIds.isEmpty()) {
            throw ApiException.forbidden("Kurum bilgisi tespit edilemedi.");
        }
        ObjectId memberId = eligibleMemberIds.get(0);
        int joinId = (int) (Math.random() * 1_000_000);
        Date now = new Date();

        try {
            if (payload != null && payload.getLicenses() != null) {
                for (Map<String, Object> lic : payload.getLicenses()) {
                    if (!Boolean.TRUE.equals(lic.get("saveToDb"))) {
                        continue;
                    }
                    String licenseCode = lic.get("licenseCode") != null ? String.valueOf(lic.get("licenseCode")) : null;
                    if (licenseCode == null || licenseCode.isBlank()) {
                        continue;
                    }
                    Document search = new Document()
                            .append("form", form.getTable())
                            .append("member", memberId)
                            .append(MyLicense.LICENSE_KEY, licenseCode)
                            .append(FIELD_GROUP, FIELD_GROUP_LICENSE);
                    Document doc = new Document()
                            .append("form", form.getTable())
                            .append("member", memberId)
                            .append(MyLicense.LICENSE_KEY, licenseCode)
                            .append(FIELD_GROUP, FIELD_GROUP_LICENSE)
                            .append(MyLicense.IN_KEY, Boolean.TRUE.equals(lic.get("in")))
                            .append(MyLicense.OUT_KEY, Boolean.TRUE.equals(lic.get("out")))
                            .append(MyLicense.IN_OUT_KEY, Boolean.TRUE.equals(lic.get("inout")))
                            .append(JOIN_ID, joinId)
                            .append("adminMetaData", new Document("updateUser", username).append("updateDate", now));
                    mongoDbUtil.upsertOne(form.getDb(), form.getTable(), search, doc);
                }
            }

            Document commonSearch = new Document()
                    .append("form", form.getTable())
                    .append("member", memberId)
                    .append(FIELD_GROUP, FIELD_GROUP_COMMON);
            Document commonDoc = new Document()
                    .append("form", form.getTable())
                    .append("member", memberId)
                    .append(FIELD_GROUP, FIELD_GROUP_COMMON)
                    .append(JOIN_ID, joinId)
                    .append("adminMetaData", new Document("updateUser", username).append("updateDate", now));
            if (payload != null && payload.getCommon() != null) {
                for (Map.Entry<String, Object> entry : payload.getCommon().entrySet()) {
                    String k = entry.getKey();
                    if (k == null || MONGO_ID.equals(k) || "id".equals(k) || k.endsWith("_label")
                            || FIELD_GROUP.equals(k) || "form".equals(k) || "member".equals(k)) {
                        continue;
                    }
                    Object v = entry.getValue();
                    if (v instanceof String s && ObjectId.isValid(s)) {
                        commonDoc.put(k, new ObjectId(s));
                    } else {
                        commonDoc.put(k, v);
                    }
                }
            }
            mongoDbUtil.upsertOne(form.getDb(), form.getTable(), commonSearch, commonDoc);

            return getCurrentUserRecord(projectKey, formKey, roles, memberLookupKey);
        } catch (ApiException ex) {
            throw ex;
        } catch (Exception ex) {
            LOGGER.error("Failed to save free-design record for [{}.{}]", projectKey, formKey, ex);
            throw ApiException.internalError(
                    "free_record_save_failed",
                    "Kaydetme işlemi sırasında bir hata oluştu.",
                    ex);
        }
    }

    public List<Document> searchCommonMembers(String query, int limit) {
        if (query != null && !query.isEmpty()) {
            List<Document> docs = mongoDbUtil.find(
                    "uysdb",
                    "common",
                    Filters.regex("name", query.toUpperCase(new Locale("tr", "TR")), "i"),
                    null,
                    limit);
            return docs != null ? docs : Collections.emptyList();
        }
        List<Document> docs = mongoDbUtil.find("uysdb", "common", new Document(), null, limit);
        return docs != null ? docs : Collections.emptyList();
    }

    private FormDefinitionDto resolveAuthorizedForm(String projectKey, String formKey, Collection<String> roles) {
        FormDefinitionDto form = formMetadataService.getFormDefinition(projectKey, formKey, roles);
        if (form.getDb() == null || form.getDb().isBlank()
                || form.getTable() == null || form.getTable().isBlank()) {
            throw ApiException.badRequest("form_storage_unconfigured", "Form veri kaynağı tanımlı değil.");
        }
        return form;
    }
}
