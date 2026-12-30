package tr.org.tspb.web.service;

import static tr.org.tspb.constants.ProjectConstants.MEASURE;
import static tr.org.tspb.constants.ProjectConstants.X_IKS;
import static tr.org.tspb.constants.ProjectConstants.Y_IGREK;
import static tr.org.tspb.constants.ProjectConstants.Z_ZET;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.bson.Document;
import org.bson.types.ObjectId;
import tr.org.tspb.service.FieldLookupService;
import tr.org.tspb.service.PivotDataService;
import tr.org.tspb.web.api.ApiException;
import tr.org.tspb.web.api.v1.dto.FormDefinitionDto;
import tr.org.tspb.web.api.v1.dto.FormFieldDto;

/**
 * Stateless, JSF-free application service orchestrating N-dimensional pivot matrix queries
 * and batch saves: axis classification ({@code X-IKS}, {@code Y-IGREK}, {@code Z-ZET},
 * {@code MEASURE}), dynamic axis option resolution, automatic member/period scoping,
 * and foreign-key label enrichment.
 */
@ApplicationScoped
public class PivotMatrixService {

    @Inject
    private FormMetadataService formMetadataService;

    @Inject
    private PivotDataService pivotDataService;

    @Inject
    private FormDataService formDataService;

    @Inject
    private FieldLookupService fieldLookupService;

    public PivotMatrixService() {
    }

    /** Constructor for unit testing. */
    public PivotMatrixService(
            FormMetadataService formMetadataService,
            PivotDataService pivotDataService,
            FormDataService formDataService,
            FieldLookupService fieldLookupService) {
        this.formMetadataService = formMetadataService;
        this.pivotDataService = pivotDataService;
        this.formDataService = formDataService;
        this.fieldLookupService = fieldLookupService;
    }

    @SuppressWarnings("unchecked")
    public Map<String, Object> queryMatrix(
            String projectKey,
            String formKey,
            Collection<String> roles,
            String memberLookupKey,
            Map<String, Object> requestedZFilter) {
        FormDefinitionDto form = resolveAuthorizedForm(projectKey, formKey, roles);

        List<String> xFields = new ArrayList<>();
        List<String> yFields = new ArrayList<>();
        List<String> zFields = new ArrayList<>();
        List<String> measureFields = new ArrayList<>();
        classifyAxes(form, xFields, yFields, zFields, measureFields);

        Set<String> measureSet = new LinkedHashSet<>(measureFields);
        List<String> xMeasures = new ArrayList<>();
        List<String> xDimensions = new ArrayList<>();
        for (String xf : xFields) {
            if (measureSet.contains(xf)) {
                xMeasures.add(xf);
            } else {
                xDimensions.add(xf);
            }
        }
        List<String> yMeasures = new ArrayList<>();
        List<String> yDimensions = new ArrayList<>();
        for (String yf : yFields) {
            if (measureSet.contains(yf)) {
                yMeasures.add(yf);
            } else {
                yDimensions.add(yf);
            }
        }

        Document rawFieldsDoc = formMetadataService != null
                ? formMetadataService.getRawFieldsDocument(projectKey, form.getFormKey())
                : null;
        Set<String> roleSet = roles != null ? new LinkedHashSet<>(roles) : Collections.emptySet();
        Map<String, List<Map<String, Object>>> zOptions = resolveAxisOptions(rawFieldsDoc, form.getDb(), zFields, 200, roleSet);
        Map<String, List<Map<String, Object>>> xOptions = resolveAxisOptions(rawFieldsDoc, form.getDb(), xDimensions, 200, roleSet);
        Map<String, List<Map<String, Object>>> yOptions = resolveAxisOptions(rawFieldsDoc, form.getDb(), yDimensions, 500, roleSet);

        Map<String, Object> effectiveZFilter = new LinkedHashMap<>();
        if (requestedZFilter != null) {
            for (Map.Entry<String, Object> e : requestedZFilter.entrySet()) {
                if (e.getKey() != null && e.getValue() != null && !String.valueOf(e.getValue()).isBlank()) {
                    effectiveZFilter.put(e.getKey(), e.getValue());
                }
            }
        }

        // Auto-scope loginFkField (e.g. "member") to caller's institution even if rendered=false
        String loginFk = resolveLoginFkField(form, zFields);
        if (loginFk != null && !effectiveZFilter.containsKey(loginFk) && formDataService != null) {
            List<ObjectId> eligible = formDataService.resolveEligibleMemberIds(memberLookupKey);
            if (!eligible.isEmpty()) {
                effectiveZFilter.put(loginFk, eligible.get(0).toHexString());
            }
        }

        // Default period / periodFilter to the first available option if not yet specified
        for (String pf : List.of("period", "periodFilter")) {
            if (zFields.contains(pf) && !effectiveZFilter.containsKey(pf)) {
                List<Map<String, Object>> opts = zOptions.get(pf);
                if (opts != null && !opts.isEmpty() && opts.get(0).get("value") != null) {
                    effectiveZFilter.put(pf, String.valueOf(opts.get(0).get("value")));
                }
            }
        }

        Map<String, Object> result = pivotDataService.queryMatrix(
                form.getDb(), form.getTable(), form.getFormKey(),
                xFields, yFields, zFields, measureFields, effectiveZFilter);

        if (formDataService != null && result.get("cells") instanceof List<?> rawCells) {
            formDataService.enrichSanitizedForeignKeyLabels(form, (List<Map<String, Object>>) rawCells);
        }

        result.put("effectiveZFilter", effectiveZFilter);
        result.put("zOptions", zOptions);
        result.put("xOptions", xOptions);
        result.put("yOptions", yOptions);
        result.put("xMeasures", xMeasures);
        result.put("yMeasures", yMeasures);
        result.put("xDimensions", xDimensions);
        result.put("yDimensions", yDimensions);
        return result;
    }

    public int saveCells(
            String projectKey,
            String formKey,
            Collection<String> roles,
            String memberLookupKey,
            String username,
            Map<String, Object> requestedZFilter,
            List<Map<String, Object>> cells) {
        FormDefinitionDto form = resolveAuthorizedForm(projectKey, formKey, roles);
        if (cells == null || cells.isEmpty()) {
            throw ApiException.badRequest("empty_cells", "Kaydedilecek hücre verisi boş olamaz.");
        }

        List<String> xFields = new ArrayList<>();
        List<String> yFields = new ArrayList<>();
        List<String> zFields = new ArrayList<>();
        List<String> measureFields = new ArrayList<>();
        classifyAxes(form, xFields, yFields, zFields, measureFields);

        Set<String> measureSet = new LinkedHashSet<>(measureFields);
        List<String> coords = new ArrayList<>();
        for (String xf : xFields) {
            if (!measureSet.contains(xf)) {
                coords.add(xf);
            }
        }
        for (String yf : yFields) {
            if (!measureSet.contains(yf)) {
                coords.add(yf);
            }
        }

        Map<String, Object> effectiveZFilter = new LinkedHashMap<>();
        if (requestedZFilter != null) {
            effectiveZFilter.putAll(requestedZFilter);
        }
        String loginFk = resolveLoginFkField(form, zFields);
        if (loginFk != null && !effectiveZFilter.containsKey(loginFk) && formDataService != null) {
            List<ObjectId> eligible = formDataService.resolveEligibleMemberIds(memberLookupKey);
            if (!eligible.isEmpty()) {
                effectiveZFilter.put(loginFk, eligible.get(0).toHexString());
            }
        }

        return pivotDataService.saveCells(
                form.getDb(), form.getTable(), form.getFormKey(),
                effectiveZFilter, coords, cells, username);
    }

    private Map<String, List<Map<String, Object>>> resolveAxisOptions(
            Document rawFieldsDoc,
            String defaultDb,
            List<String> fieldKeys,
            int limit,
            Set<String> roles) {
        Map<String, List<Map<String, Object>>> map = new LinkedHashMap<>();
        if (rawFieldsDoc == null || fieldLookupService == null || fieldKeys == null) {
            return map;
        }
        for (String fk : fieldKeys) {
            Document fieldDoc = rawFieldsDoc.get(fk, Document.class);
            if (fieldDoc != null) {
                try {
                    List<Map<String, Object>> opts = fieldLookupService.resolveFieldOptions(
                            fieldDoc, defaultDb, null, limit, roles);
                    if (opts != null && !opts.isEmpty()) {
                        map.put(fk, opts);
                    }
                } catch (Exception ignored) {
                    // Best-effort lookup enrichment
                }
            }
        }
        return map;
    }

    private void classifyAxes(
            FormDefinitionDto form,
            List<String> xFields,
            List<String> yFields,
            List<String> zFields,
            List<String> measureFields) {
        if (form.getFields() == null) {
            return;
        }
        for (FormFieldDto f : form.getFields()) {
            if (!f.isRendered()) {
                continue;
            }
            String axis = f.getNdAxis();
            String ndType = f.getNdType();
            if (MEASURE.equalsIgnoreCase(ndType)) {
                measureFields.add(f.getKey());
            }
            if (X_IKS.equalsIgnoreCase(axis) || "x".equalsIgnoreCase(axis)) {
                xFields.add(f.getKey());
            } else if (Y_IGREK.equalsIgnoreCase(axis) || "y".equalsIgnoreCase(axis)) {
                yFields.add(f.getKey());
            } else if (Z_ZET.equalsIgnoreCase(axis) || "z".equalsIgnoreCase(axis)) {
                zFields.add(f.getKey());
            }
        }
    }

    private String resolveLoginFkField(FormDefinitionDto form, List<String> zFields) {
        if (form != null && form.getLoginFkField() != null && !form.getLoginFkField().isBlank()) {
            return form.getLoginFkField().trim();
        }
        if (zFields != null && zFields.contains("member")) {
            return "member";
        }
        if (form != null && form.getFields() != null) {
            for (FormFieldDto f : form.getFields()) {
                if ("member".equals(f.getKey())) {
                    return "member";
                }
            }
        }
        return null;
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
