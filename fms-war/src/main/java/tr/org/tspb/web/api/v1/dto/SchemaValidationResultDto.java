package tr.org.tspb.web.api.v1.dto;

import java.util.Collections;
import java.util.List;

/**
 * Result of validating a JSON payload against an FMS JSON Schema.
 */
public class SchemaValidationResultDto {

    private boolean valid;
    private String schemaType;
    private List<String> errors;

    public SchemaValidationResultDto() {
    }

    public SchemaValidationResultDto(boolean valid, String schemaType, List<String> errors) {
        this.valid = valid;
        this.schemaType = schemaType;
        this.errors = errors != null ? errors : Collections.emptyList();
    }

    public static SchemaValidationResultDto ok(String schemaType) {
        return new SchemaValidationResultDto(true, schemaType, Collections.emptyList());
    }

    public static SchemaValidationResultDto failed(String schemaType, List<String> errors) {
        return new SchemaValidationResultDto(false, schemaType, errors);
    }

    public boolean isValid() {
        return valid;
    }

    public void setValid(boolean valid) {
        this.valid = valid;
    }

    public String getSchemaType() {
        return schemaType;
    }

    public void setSchemaType(String schemaType) {
        this.schemaType = schemaType;
    }

    public List<String> getErrors() {
        return errors;
    }

    public void setErrors(List<String> errors) {
        this.errors = errors;
    }
}
