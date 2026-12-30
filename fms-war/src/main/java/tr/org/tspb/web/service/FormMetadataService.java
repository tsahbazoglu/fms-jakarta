package tr.org.tspb.web.service;

import static tr.org.tspb.constants.ProjectConstants.*;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.bson.Document;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tr.org.tspb.common.services.AppScopeSrvCtrl;
import tr.org.tspb.constants.ProjectConstants;
import tr.org.tspb.datamodel.dao.FmsForm;
import tr.org.tspb.datamodel.dao.MyProject;
import tr.org.tspb.datamodel.gui.DynamicTranslator;
import tr.org.tspb.util.qualifier.KeepOpenQualifier;
import tr.org.tspb.util.tools.MongoDbUtilIntr;
import tr.org.tspb.web.api.ApiException;
import tr.org.tspb.web.api.v1.dto.FormDefinitionDto;
import tr.org.tspb.web.api.v1.dto.FormFieldDto;

/**
 * Stateless, JSF-free service exposing dynamic FMS form definitions and field metadata
 * from {@code CONFIG_DB} with role-based access enforcement.
 */
@ApplicationScoped
public class FormMetadataService {

    private static final Logger LOGGER = LoggerFactory.getLogger(FormMetadataService.class);
    private static final long FORM_DOC_CACHE_TTL_MS = 60_000L;

    private record CachedFormDoc(Document doc, long expiresAtMs) {}

    private final Map<String, CachedFormDoc> formDocCache = new ConcurrentHashMap<>();

    public void clearCache() {
        formDocCache.clear();
    }

    @Inject
    @KeepOpenQualifier
    private MongoDbUtilIntr mongoDbUtil;

    @Inject
    private AppScopeSrvCtrl appScopeSrvCtrl;

    public FormMetadataService() {
    }

    /** Package-private constructor for unit testing. */
    FormMetadataService(MongoDbUtilIntr mongoDbUtil, AppScopeSrvCtrl appScopeSrvCtrl) {
        this.mongoDbUtil = mongoDbUtil;
        this.appScopeSrvCtrl = appScopeSrvCtrl;
    }

    public FormDefinitionDto getFormDefinition(String projectKey, String formKey, Collection<String> roles) {
        if (projectKey == null || projectKey.isBlank() || formKey == null || formKey.isBlank()) {
            throw ApiException.badRequest("missing_form_identifier", "Proje ve form anahtarı zorunludur.");
        }

        Set<String> roleSet = normalizeRoles(roles);
        String cleanProjectKey = projectKey.trim();
        String cleanFormKey = formKey.trim();
        String cacheKey = cleanProjectKey + ":" + cleanFormKey;

        long now = System.currentTimeMillis();
        CachedFormDoc cached = formDocCache.get(cacheKey);
        Document formDoc;
        if (cached != null && cached.expiresAtMs() > now) {
            formDoc = cached.doc();
        } else {
            String configTable = resolveProjectConfigTable(cleanProjectKey);
            try {
                formDoc = mongoDbUtil.findOne(CONFIG_DB, configTable, new Document(FORM_KEY, cleanFormKey));
            } catch (Exception ex) {
                LOGGER.error("Failed to load form definition [{}.{}]", cleanProjectKey, cleanFormKey, ex);
                throw ApiException.internalError(
                        "form_load_failed",
                        "Form tanımı yüklenirken bir hata oluştu.",
                        ex);
            }
            if (formDoc != null) {
                formDocCache.put(cacheKey, new CachedFormDoc(formDoc, now + FORM_DOC_CACHE_TTL_MS));
            }
        }

        if (formDoc == null) {
            throw ApiException.notFound("form_not_found", "İstenen form bulunamadı.");
        }

        enforceFormAccess(formDoc, roleSet);

        MyProject myProject = null;
        try {
            if (appScopeSrvCtrl != null) {
                myProject = appScopeSrvCtrl.getProject(projectKey.trim());
            }
        } catch (Exception ignored) {
            // Best-effort project lookup for $fms_ref resolution
        }

        boolean isArchitect = roleSet.contains(ProjectConstants.ARCHITECT_ROLE);
        return mapForm(projectKey.trim(), formDoc, myProject, roleSet, isArchitect);
    }

    private String resolveProjectConfigTable(String projectKey) {
        try {
            if (appScopeSrvCtrl != null) {
                MyProject project = appScopeSrvCtrl.getProject(projectKey);
                if (project != null && project.getConfigTable() != null) {
                    return project.getConfigTable();
                }
            }
            if (mongoDbUtil != null) {
                Document projectDoc = mongoDbUtil.findOne(CONFIG_DB, CFG_TABLE_PROJECT, new Document(FORM_KEY, projectKey));
                if (projectDoc != null && projectDoc.get(CONFIG_COLLECTIONS) != null) {
                    return projectDoc.get(CONFIG_COLLECTIONS).toString();
                }
            }
        } catch (Exception ex) {
            LOGGER.error("Failed to resolve project [{}]", projectKey, ex);
            throw ApiException.internalError(
                    "project_load_failed",
                    "Proje bilgisi yüklenirken bir hata oluştu.",
                    ex);
        }
        throw ApiException.notFound("project_not_found", "İstenen proje bulunamadı.");
    }

    private void enforceFormAccess(Document formDoc, Set<String> roleSet) {
        Object disabled = formDoc.get(DISABLED);
        if (Boolean.TRUE.equals(disabled)) {
            throw ApiException.forbidden("Bu form şu anda kullanıma kapalıdır.");
        }
        if (disabled instanceof Document disabledDoc) {
            String notOnRole = disabledDoc.getString(NOT_ON_USER_ROLE);
            if (notOnRole == null || !roleSet.contains(notOnRole)) {
                throw ApiException.forbidden("Bu form için erişim yetkiniz bulunmamaktadır.");
            }
        }

        Object accessControl = formDoc.get(ACCESS_CONTROL);
        if (accessControl instanceof Collection<?> allowedRoles && !allowedRoles.isEmpty()) {
            boolean allowed = false;
            for (Object allowedRole : allowedRoles) {
                if (allowedRole != null && roleSet.contains(allowedRole.toString())) {
                    allowed = true;
                    break;
                }
            }
            if (!allowed) {
                throw ApiException.forbidden("Bu form için erişim yetkiniz bulunmamaktadır.");
            }
        }
    }

    private FormDefinitionDto mapForm(
            String projectKey, Document doc, MyProject myProject, Set<String> roleSet, boolean isArchitect) {
        FormDefinitionDto dto = new FormDefinitionDto();
        dto.setProjectKey(projectKey);
        String formKey = asString(doc.get(FORM_KEY));
        dto.setFormKey(formKey);
        dto.setFormCode(isArchitect ? asString(doc.get(FORM)) : null);

        String rawName = asString(doc.get(NAME));
        dto.setRawName(rawName);
        dto.setName(DynamicTranslator.translate(rawName));

        dto.setFormType(asString(doc.get("formType")));
        dto.setDimension(resolveDimension(doc, roleSet));
        dto.setSchemaVersion(asString(doc.get(FmsForm.SCHEMA_VERSION)));
        dto.setDb(asString(doc.get(FORM_DB)));
        Object rawTable = doc.get(COLLECTION) != null ? doc.get(COLLECTION) : doc.get("table");
        dto.setTable(asString(rawTable));
        dto.setPageName(asString(doc.get("page")));
        dto.setUserNote(asString(doc.get("userNote")));
        dto.setConstantNote(asString(doc.get("constantNote")));
        dto.setHistoryRendered(Boolean.TRUE.equals(doc.get("historyRendered")));
        dto.setVersionCollection(asString(doc.get("versionCollection")));
        dto.setLoginFkField(asString(doc.get(LOGIN_FK)));
        dto.setAdminAndViewerRole(myProject != null ? myProject.getAdminAndViewerRole() : null);
        dto.setFields(mapFields(doc.get(FORMFIELDS), myProject, formKey, roleSet));
        return dto;
    }

    private List<FormFieldDto> mapFields(Object rawFields, MyProject myProject, String formKey, Set<String> roleSet) {
        List<FormFieldDto> result = new ArrayList<>();
        if (rawFields instanceof List<?> fieldList) {
            int index = 0;
            for (Object item : fieldList) {
                if (!(item instanceof Document rawFieldDoc)) {
                    continue;
                }
                Document fieldDoc = resolveFieldRef(rawFieldDoc, myProject, formKey);
                String key = asString(fieldDoc.get(FIELD));
                if (key == null || key.isBlank()) {
                    key = asString(fieldDoc.get(FORM_KEY));
                }
                if (key == null || key.isBlank()) {
                    continue;
                }
                result.add(toFormFieldDto(key, fieldDoc, index, roleSet));
                index++;
            }
        } else if (rawFields instanceof Document fieldsDoc) {
            int index = 0;
            for (Map.Entry<String, Object> entry : fieldsDoc.entrySet()) {
                if (!(entry.getValue() instanceof Document rawFieldDoc)) {
                    continue;
                }
                Document fieldDoc = resolveFieldRef(rawFieldDoc, myProject, formKey);
                result.add(toFormFieldDto(entry.getKey(), fieldDoc, index, roleSet));
                index++;
            }
        } else {
            return Collections.emptyList();
        }
        result.sort(Comparator.comparingInt(FormFieldDto::getOrder));
        return result;
    }

    private Document resolveFieldRef(Document rawFieldDoc, MyProject myProject, String formKey) {
        String ref = rawFieldDoc.getString(DOLAR_FMS_REF);
        if (ref == null || myProject == null || myProject.getJsonSchemaDef() == null) {
            return rawFieldDoc;
        }
        try {
            Document refField = myProject.getJsonSchemaDef().get(ref, Document.class);
            if (refField == null) {
                return rawFieldDoc;
            }
            String json = refField.toJson();
            if (formKey != null) {
                json = json.replaceAll("fms_code\\{\\{this_form_key\\}\\}", formKey);
            }
            Document merged = Document.parse(json);
            merged.putAll(rawFieldDoc);
            return merged;
        } catch (Exception ex) {
            LOGGER.warn("Could not resolve $fms_ref [{}] for form [{}]: {}", ref, formKey, ex.getMessage());
            return rawFieldDoc;
        }
    }

    private FormFieldDto toFormFieldDto(String key, Document fieldDoc, int fallbackOrder, Set<String> roleSet) {
        FormFieldDto field = new FormFieldDto();
        field.setKey(key);
        String rawName = asString(fieldDoc.get(NAME));
        field.setRawName(rawName);
        field.setName(DynamicTranslator.translate(rawName));
        String shortName = asString(fieldDoc.get(SHORT_NAME));
        field.setShortName(shortName != null ? DynamicTranslator.translate(shortName) : field.getName());
        field.setComponentType(asString(fieldDoc.get("componentType")));
        field.setValueType(asString(fieldDoc.get("valueType")));
        Integer order = asInteger(fieldDoc.get("order"));
        field.setOrder(order != null ? order : fallbackOrder);
        field.setWidth(asInteger(fieldDoc.get("width")));
        field.setRequired(Boolean.TRUE.equals(fieldDoc.get("required")));
        field.setReadonly(Boolean.TRUE.equals(fieldDoc.get("readonly")));
        field.setRendered(!Boolean.FALSE.equals(fieldDoc.get("rendered")));
        field.setMask(asString(fieldDoc.get("mask")));
        field.setDatePattern(asString(fieldDoc.get("datePattern")));
        field.setDescription(asString(fieldDoc.get("description")));
        field.setFieldNote(asString(fieldDoc.get("fieldNote")));
        field.setNdAxis(asString(fieldDoc.get("ndAxis")));
        field.setNdType(asString(fieldDoc.get("ndType")));
        field.setDefaultValue(fieldDoc.get("defaultValue"));
        extractItemsMetadata(field, fieldDoc.get(ITEMS), roleSet);
        return field;
    }

    private void extractItemsMetadata(FormFieldDto field, Object itemsObj, Set<String> roleSet) {
        if (!(itemsObj instanceof Document itemsDoc)) {
            return;
        }
        String itemType = asString(itemsDoc.get(TYPE));

        // Schema v1.1.0+ static list: items.type == "list", items.list = [{code, name}, ...]
        if ("list".equalsIgnoreCase(itemType) || itemsDoc.get("list") instanceof List<?>) {
            Object rawList = itemsDoc.get("list");
            if (rawList instanceof List<?> listItems) {
                Map<String, String> staticMap = new LinkedHashMap<>();
                for (Object item : listItems) {
                    if (item instanceof Document d) {
                        String code = asString(d.get(CODE));
                        String label = asString(d.get(NAME));
                        if (code != null && label != null) {
                            staticMap.put(code, DynamicTranslator.translate(label));
                        }
                    }
                }
                if (!staticMap.isEmpty()) {
                    field.setStaticOptions(staticMap);
                }
            }
            if ("list".equalsIgnoreCase(itemType)) {
                return;
            }
        }

        // Schema v1.1.0+ ref: items.ref.{db, itemTable, view} OR legacy flat items.{db, collection|table|itemTable, view}
        Document refDoc = itemsDoc.get(FIELD_ITEMS_REF) instanceof Document r ? r : itemsDoc;

        field.setLookupDb(asString(refDoc.get(FORM_DB)));
        Object lookupTable = refDoc.get("itemTable");
        if (lookupTable == null) {
            lookupTable = refDoc.get(COLLECTION);
        }
        if (lookupTable == null) {
            lookupTable = refDoc.get("table");
        }
        field.setLookupCollection(asString(lookupTable));

        Object viewObj = refDoc.get(VIEW);
        if (viewObj instanceof List<?> viewList) {
            List<Map.Entry<String, Integer>> orderedViews = new ArrayList<>();
            int idx = 0;
            for (Object v : viewList) {
                if (v instanceof Document vDoc) {
                    Object permit = vDoc.get("permit");
                    if (permit != null && !isViewPermitted(roleSet, permit)) {
                        continue;
                    }
                    String key = asString(vDoc.get("key"));
                    Integer order = asInteger(vDoc.get(ORDER));
                    if (key != null && !key.isBlank()) {
                        orderedViews.add(Map.entry(key.trim(), order != null ? order : idx));
                    }
                } else if (v != null && !v.toString().isBlank()) {
                    orderedViews.add(Map.entry(v.toString().trim(), idx));
                }
                idx++;
            }
            orderedViews.sort(Comparator.comparingInt(Map.Entry::getValue));
            if (!orderedViews.isEmpty()) {
                List<String> viewFields = new ArrayList<>(orderedViews.size());
                for (Map.Entry<String, Integer> e : orderedViews) {
                    viewFields.add(e.getKey());
                }
                field.setLookupViewFields(viewFields);
            }
        } else if (viewObj instanceof String viewStr && !viewStr.isBlank()) {
            field.setLookupViewFields(Collections.singletonList(viewStr.trim()));
        }
    }

    private Set<String> normalizeRoles(Collection<String> roles) {
        if (roles == null || roles.isEmpty()) {
            return Collections.emptySet();
        }
        Set<String> set = new LinkedHashSet<>();
        for (String r : roles) {
            if (r != null && !r.isBlank()) {
                set.add(r);
            }
        }
        return set;
    }

    private String asString(Object val) {
        return val != null ? val.toString() : null;
    }

    /**
     * Resolves a form's effective dimension for the caller's roles, matching {@code MyForm}'s
     * schema v1.1.0+ ({@code value} / role-based {@code list}) and legacy ({@code Number} / {@code onUserRole}) rules:
     * {@code 0 = page (1D)}, {@code 1 = table (2D)}, {@code 2 = grid/pivot}, {@code 3 = 4D survey}, {@code 10 = bulkload}.
     */
    public static Integer resolveDimension(Document formDoc, Set<String> roleSet) {
        if (formDoc == null) {
            return 1;
        }
        Object dim = formDoc.get(DIMENSION_LOWER_CASE);
        if (dim == null) {
            dim = formDoc.get(FORM_DIMENSION);
        }
        if (dim instanceof Number n) {
            return n.intValue();
        }
        if (dim instanceof String s) {
            Integer mapped = mapDimensionName(s);
            if (mapped != null) {
                return mapped;
            }
        }
        if (dim instanceof Document dimDoc) {
            Object valObj = dimDoc.get(VALUE);
            if (valObj instanceof Number n) {
                return n.intValue();
            }
            if (valObj instanceof String valStr) {
                Integer mapped = mapDimensionName(valStr);
                if (mapped != null) {
                    return mapped;
                }
            }
            Object listObj = dimDoc.get("list");
            if (listObj instanceof List<?> list) {
                Integer resolved = null;
                for (Object item : list) {
                    if (!(item instanceof Document entry)) {
                        continue;
                    }
                    Object rolesObj = entry.get("roles");
                    boolean matches = (rolesObj == null);
                    if (!matches && rolesObj instanceof Collection<?> entryRoles && roleSet != null) {
                        for (Object r : entryRoles) {
                            if (r != null && roleSet.contains(r.toString())) {
                                matches = true;
                                break;
                            }
                        }
                    }
                    if (matches) {
                        Object entryVal = entry.get(VALUE);
                        if (entryVal instanceof Number n) {
                            resolved = n.intValue();
                        } else if (entryVal != null) {
                            Integer mapped = mapDimensionName(entryVal.toString());
                            resolved = mapped != null ? mapped : 0;
                        }
                    }
                }
                if (resolved != null) {
                    return resolved;
                }
            }
            Object onUserRoleObj = dimDoc.get(ON_USER_ROLE);
            if (onUserRoleObj instanceof Document onUserRole && roleSet != null) {
                Integer resolved = null;
                for (String key : onUserRole.keySet()) {
                    if (roleSet.contains(key) && onUserRole.get(key) instanceof Document roleDoc) {
                        Object rv = roleDoc.get(VALUE);
                        if (rv instanceof Number n) {
                            resolved = n.intValue();
                        } else if (rv != null) {
                            resolved = mapDimensionName(rv.toString());
                        }
                    }
                }
                if (resolved != null) {
                    return resolved;
                }
            }
            return 1;
        }
        String schemaVersion = formDoc.getString(FmsForm.SCHEMA_VERSION);
        return (schemaVersion != null && !schemaVersion.isBlank()) ? 1 : 0;
    }

    private static Integer mapDimensionName(String name) {
        if (name == null) {
            return null;
        }
        return switch (name.trim().toLowerCase()) {
            case "page", "0", "1d" -> 0;
            case "table", "1", "2d" -> 1;
            case "grid", "pivot", "2", "3d" -> 2;
            case "3", "4d", "survey" -> 3;
            case "bulkload", "10" -> 10;
            case "out_of_project_pattern" -> 999;
            default -> null;
        };
    }

    private boolean isViewPermitted(Set<String> roleSet, Object permit) {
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

    private Integer asInteger(Object val) {
        return val instanceof Number n ? n.intValue() : null;
    }

    /**
     * Loads the MongoDB {@code fields} subdocument for a form with all {@code $fmsRef}
     * pointers resolved against the project's {@code jsonSchemaDef}, so callers such as
     * {@code PivotResource} can resolve dynamic lookup options via {@code FieldLookupService}.
     */
    public Document getRawFieldsDocument(String projectKey, String formKey) {
        if (mongoDbUtil == null || projectKey == null || formKey == null) {
            return null;
        }
        Document projectDoc = mongoDbUtil.findOne(CONFIG_DB, CFG_TABLE_PROJECT, new Document(FORM_KEY, projectKey));
        if (projectDoc == null || projectDoc.get(CONFIG_COLLECTIONS) == null) {
            return null;
        }
        MyProject myProject = null;
        if (appScopeSrvCtrl != null) {
            try {
                myProject = appScopeSrvCtrl.getProject(projectKey);
            } catch (Exception ex) {
                LOGGER.warn("Could not load MyProject [{}]: {}", projectKey, ex.getMessage());
            }
        }
        Document formDoc = mongoDbUtil.findOne(
                CONFIG_DB,
                projectDoc.get(CONFIG_COLLECTIONS).toString(),
                new Document(FORM_KEY, formKey));
        if (formDoc == null) {
            return null;
        }
        Object rawFields = formDoc.get(FORMFIELDS);
        Document resolved = new Document();
        if (rawFields instanceof Document fieldsDoc) {
            for (Map.Entry<String, Object> entry : fieldsDoc.entrySet()) {
                if (entry.getValue() instanceof Document rawFieldDoc) {
                    resolved.put(entry.getKey(), resolveFieldRef(rawFieldDoc, myProject, formKey));
                }
            }
        } else if (rawFields instanceof List<?> fieldList) {
            for (Object item : fieldList) {
                if (item instanceof Document rawFieldDoc) {
                    Document fieldDoc = resolveFieldRef(rawFieldDoc, myProject, formKey);
                    String key = asString(fieldDoc.get(FIELD));
                    if (key == null || key.isBlank()) {
                        key = asString(fieldDoc.get(FORM_KEY));
                    }
                    if (key != null && !key.isBlank()) {
                        resolved.put(key, fieldDoc);
                    }
                }
            }
        }
        return resolved.isEmpty() ? null : resolved;
    }

    /**
     * Loads the raw MongoDB {@code actions} subdocument for a form (used by email template
     * and action services without coupling REST resources to MongoDB).
     */
    public Document getRawFormActions(String projectKey, String formKey) {
        if (mongoDbUtil == null || projectKey == null || formKey == null) {
            return null;
        }
        Document projectDoc = mongoDbUtil.findOne(CONFIG_DB, CFG_TABLE_PROJECT, new Document(FORM_KEY, projectKey));
        if (projectDoc == null || projectDoc.get(CONFIG_COLLECTIONS) == null) {
            return null;
        }
        Document formDoc = mongoDbUtil.findOne(
                CONFIG_DB,
                projectDoc.get(CONFIG_COLLECTIONS).toString(),
                new Document(FORM_KEY, formKey));
        if (formDoc != null && formDoc.get("actions") instanceof Document actionsDoc) {
            return actionsDoc;
        }
        return null;
    }
}
