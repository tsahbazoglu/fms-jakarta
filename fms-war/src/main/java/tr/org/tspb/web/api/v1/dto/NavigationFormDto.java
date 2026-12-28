package tr.org.tspb.web.api.v1.dto;

/**
 * Form summary entry inside a navigation module.
 */
public class NavigationFormDto {

    private String formKey;
    private String projectKey;
    private String value;
    private String label;
    private String rawLabel;
    private String formCode;
    private Integer dimension;
    private String formType;

    public NavigationFormDto() {
    }

    public NavigationFormDto(
            String formKey,
            String projectKey,
            String value,
            String label,
            String rawLabel,
            String formCode) {
        this(formKey, projectKey, value, label, rawLabel, formCode, null, null);
    }

    public NavigationFormDto(
            String formKey,
            String projectKey,
            String value,
            String label,
            String rawLabel,
            String formCode,
            Integer dimension,
            String formType) {
        this.formKey = formKey;
        this.projectKey = projectKey;
        this.value = value;
        this.label = label;
        this.rawLabel = rawLabel;
        this.formCode = formCode;
        this.dimension = dimension;
        this.formType = formType;
    }

    public String getFormKey() {
        return formKey;
    }

    public void setFormKey(String formKey) {
        this.formKey = formKey;
    }

    public String getProjectKey() {
        return projectKey;
    }

    public void setProjectKey(String projectKey) {
        this.projectKey = projectKey;
    }

    public String getValue() {
        return value;
    }

    public void setValue(String value) {
        this.value = value;
    }

    public String getLabel() {
        return label;
    }

    public void setLabel(String label) {
        this.label = label;
    }

    public String getRawLabel() {
        return rawLabel;
    }

    public void setRawLabel(String rawLabel) {
        this.rawLabel = rawLabel;
    }

    public String getFormCode() {
        return formCode;
    }

    public void setFormCode(String formCode) {
        this.formCode = formCode;
    }

    public Integer getDimension() {
        return dimension;
    }

    public void setDimension(Integer dimension) {
        this.dimension = dimension;
    }

    public String getFormType() {
        return formType;
    }

    public void setFormType(String formType) {
        this.formType = formType;
    }
}
