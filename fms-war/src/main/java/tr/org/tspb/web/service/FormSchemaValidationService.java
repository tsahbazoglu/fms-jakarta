package tr.org.tspb.web.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.enterprise.context.ApplicationScoped;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.bson.Document;
import org.everit.json.schema.Schema;
import org.everit.json.schema.ValidationException;
import org.everit.json.schema.loader.SchemaLoader;
import org.json.JSONException;
import org.json.JSONObject;
import org.json.JSONTokener;
import tr.org.tspb.constants.exceptions.FieldConfigException;
import tr.org.tspb.datamodel.dao.FmsForm;
import tr.org.tspb.datamodel.dao.MyField;
import tr.org.tspb.web.api.ApiException;
import tr.org.tspb.web.api.v1.dto.SchemaValidationResultDto;
import tr.org.tspb.web.jsonschema.JSONSchemaTest;

/**
 * Application-scoped, JSF-free service that compiles FMS JSON Schemas once
 * and validates form, named-query, field, items, and ajax definitions.
 * <p>
 * Shared by both {@code FormSchemaResource} (REST API) and {@code MainFrame} (JSF bridge).
 */
@ApplicationScoped
public class FormSchemaValidationService {

    public static final String TYPE_FORM = "form";
    public static final String TYPE_NAMED_QUERIES = "named-queries";
    public static final String TYPE_FIELD = "field";
    public static final String TYPE_FIELD_ITEMS = "field-items";
    public static final String TYPE_FIELD_AJAX = "field-ajax";

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    private final Map<String, JSONObject> rawSchemas;
    private final Map<String, Schema> compiledSchemas;

    public FormSchemaValidationService() {
        Map<String, JSONObject> raw = new LinkedHashMap<>();
        raw.put(TYPE_FORM, loadSchemaJson("fms-form-schema.json"));
        raw.put(TYPE_NAMED_QUERIES, loadSchemaJson("fms-form-myNamedQueries.json"));
        raw.put(TYPE_FIELD, loadSchemaJson("fms-field-schema.json"));
        raw.put(TYPE_FIELD_ITEMS, loadSchemaJson("fms-field-items-schema.json"));
        raw.put(TYPE_FIELD_AJAX, loadSchemaJson("fms-field-ajax-schema.json"));
        this.rawSchemas = Collections.unmodifiableMap(raw);

        Map<String, Schema> compiled = new LinkedHashMap<>();
        for (Map.Entry<String, JSONObject> entry : raw.entrySet()) {
            compiled.put(entry.getKey(), SchemaLoader.load(entry.getValue()));
        }
        this.compiledSchemas = Collections.unmodifiableMap(compiled);
    }

    public List<String> getSupportedTypes() {
        return List.copyOf(compiledSchemas.keySet());
    }

    public String getRawSchema(String type) {
        JSONObject schemaObj = rawSchemas.get(normalizeType(type));
        if (schemaObj == null) {
            throw ApiException.notFound("schema_not_found", "İstenen şema tipi bulunamadı.");
        }
        return schemaObj.toString();
    }

    public SchemaValidationResultDto validateJson(String type, String rawJson) {
        String normalizedType = normalizeType(type);
        Schema schema = compiledSchemas.get(normalizedType);
        if (schema == null) {
            throw ApiException.notFound("schema_not_found", "İstenen şema tipi bulunamadı.");
        }
        if (rawJson == null || rawJson.isBlank()) {
            throw ApiException.badRequest("empty_payload", "Doğrulanacak JSON verisi boş olamaz.");
        }

        JSONObject subject;
        try {
            subject = new JSONObject(new JSONTokener(rawJson));
        } catch (JSONException ex) {
            throw ApiException.badRequest("invalid_json", "Geçersiz JSON formatı.");
        }

        try {
            schema.validate(subject);
            return SchemaValidationResultDto.ok(normalizedType);
        } catch (ValidationException vex) {
            List<String> errors = new ArrayList<>();
            collectMessages(vex, errors);
            return SchemaValidationResultDto.failed(normalizedType, errors);
        }
    }

    /**
     * Validates an entire {@link FmsForm} (root document, {@code myNamedQueries},
     * and every {@link MyField} with its nested {@code items} and {@code ajax} docs).
     */
    public void verifyForm(FmsForm myFormXs) throws FieldConfigException {
        if (myFormXs == null) {
            return;
        }
        Document fmsForm = myFormXs.getDbo();
        if (fmsForm != null) {
            JSONObject jsonFmsForm = new JSONObject(new JSONTokener(fmsForm.toJson()));
            try {
                compiledSchemas.get(TYPE_FORM).validate(jsonFmsForm);
            } catch (Exception ex) {
                throw new RuntimeException("fmsForm:".concat(ex.getMessage()), ex);
            }

            Document myNamedQueries = fmsForm.get("myNamedQueries", Document.class);
            if (myNamedQueries != null) {
                JSONObject jsonSubject = new JSONObject(new JSONTokener(myNamedQueries.toJson()));
                try {
                    compiledSchemas.get(TYPE_NAMED_QUERIES).validate(jsonSubject);
                } catch (Exception ex) {
                    throw new RuntimeException("myNamedQueries:".concat(ex.getMessage()), ex);
                }
            }
        }

        for (MyField myField : myFormXs.getFieldsAsList()) {
            JSONObject jsonMyField = new JSONObject(new JSONTokener(myField.getDbo().toJson()));
            String prettyJson = null;
            try {
                prettyJson = OBJECT_MAPPER.writerWithDefaultPrettyPrinter()
                        .writeValueAsString(myField.getDbo());

                compiledSchemas.get(TYPE_FIELD).validate(jsonMyField);

                Document itemsDoc = myField.getDbo().get("items", Document.class);
                if (itemsDoc != null) {
                    JSONObject jsonMyFieldItems = new JSONObject(new JSONTokener(itemsDoc.toJson()));
                    compiledSchemas.get(TYPE_FIELD_ITEMS).validate(jsonMyFieldItems);
                }

                Document ajaxDoc = myField.getDbo().get("ajax", Document.class);
                if (ajaxDoc != null) {
                    JSONObject jsonMyFieldAjax = new JSONObject(new JSONTokener(ajaxDoc.toJson()));
                    compiledSchemas.get(TYPE_FIELD_AJAX).validate(jsonMyFieldAjax);
                }
            } catch (Exception ex) {
                throw new FieldConfigException(ex.getMessage(), prettyJson);
            }
        }
    }

    private JSONObject loadSchemaJson(String resourceName) {
        InputStream is = JSONSchemaTest.class.getResourceAsStream(resourceName);
        if (is == null) {
            throw new IllegalStateException("Missing JSON schema resource: " + resourceName);
        }
        return new JSONObject(new JSONTokener(is));
    }

    private String normalizeType(String type) {
        return type == null ? "" : type.trim().toLowerCase();
    }

    private void collectMessages(ValidationException vex, List<String> target) {
        List<ValidationException> causes = vex.getCausingExceptions();
        if (causes == null || causes.isEmpty()) {
            target.add(vex.getMessage());
            return;
        }
        for (ValidationException cause : causes) {
            collectMessages(cause, target);
        }
    }
}
