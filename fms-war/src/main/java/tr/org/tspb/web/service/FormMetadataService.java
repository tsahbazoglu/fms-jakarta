package tr.org.tspb.web.service;

import static tr.org.tspb.constants.ProjectConstants.*;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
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
        String configTable = resolveProjectConfigTable(projectKey.trim());

        Document formDoc;
        try {
            formDoc = mongoDbUtil.findOne(CONFIG_DB, configTable, new Document(FORM_KEY, formKey.trim()));
        } catch (Exception ex) {
            LOGGER.error("Failed to load form definition [{}.{}]", projectKey, formKey, ex);
            throw ApiException.internalError(
                    "form_load_failed",
                    "Form tanımı yüklenirken bir hata oluştu.",
                    ex);
        }

        if (formDoc == null) {
            throw ApiException.notFound("form_not_found", "İstenen form bulunamadı.");
        }

        enforceFormAccess(formDoc, roleSet);

        boolean isArchitect = roleSet.contains(ProjectConstants.ARCHITECT_ROLE);
        return mapForm(projectKey.trim(), formDoc, isArchitect);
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

    private FormDefinitionDto mapForm(String projectKey, Document doc, boolean isArchitect) {
        FormDefinitionDto dto = new FormDefinitionDto();
        dto.setProjectKey(projectKey);
        dto.setFormKey(asString(doc.get(FORM_KEY)));
        dto.setFormCode(isArchitect ? asString(doc.get(FORM)) : null);

        String rawName = asString(doc.get(NAME));
        dto.setRawName(rawName);
        dto.setName(DynamicTranslator.translate(rawName));

        dto.setFormType(asString(doc.get("formType")));
        Object dim = doc.get(DIMENSION_LOWER_CASE) != null ? doc.get(DIMENSION_LOWER_CASE) : doc.get(FORM_DIMENSION);
        dto.setDimension(asInteger(dim));
        dto.setSchemaVersion(asString(doc.get(FmsForm.SCHEMA_VERSION)));
        dto.setDb(asString(doc.get(FORM_DB)));
        dto.setTable(asString(doc.get("table")));
        dto.setPageName(asString(doc.get("page")));
        dto.setUserNote(asString(doc.get("userNote")));
        dto.setConstantNote(asString(doc.get("constantNote")));
        dto.setHistoryRendered(Boolean.TRUE.equals(doc.get("historyRendered")));
        dto.setVersionCollection(asString(doc.get("versionCollection")));
        dto.setFields(mapFields(doc.get(FORMFIELDS)));
        return dto;
    }

    private List<FormFieldDto> mapFields(Object rawFields) {
        if (!(rawFields instanceof Document fieldsDoc)) {
            return Collections.emptyList();
        }
        List<FormFieldDto> result = new ArrayList<>();
        for (Map.Entry<String, Object> entry : fieldsDoc.entrySet()) {
            if (!(entry.getValue() instanceof Document fieldDoc)) {
                continue;
            }
            FormFieldDto field = new FormFieldDto();
            field.setKey(entry.getKey());
            String rawName = asString(fieldDoc.get(NAME));
            field.setRawName(rawName);
            field.setName(DynamicTranslator.translate(rawName));
            field.setShortName(DynamicTranslator.translate(asString(fieldDoc.get("shortName"))));
            field.setComponentType(asString(fieldDoc.get("componentType")));
            field.setValueType(asString(fieldDoc.get("valueType")));
            Integer order = asInteger(fieldDoc.get("order"));
            field.setOrder(order != null ? order : Integer.MAX_VALUE);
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
            result.add(field);
        }
        result.sort(Comparator.comparingInt(FormFieldDto::getOrder));
        return result;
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

    private Integer asInteger(Object val) {
        return val instanceof Number n ? n.intValue() : null;
    }
}
