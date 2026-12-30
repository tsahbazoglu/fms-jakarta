package tr.org.tspb.web.api.v1.dto;

import java.util.List;
import java.util.Map;

/**
 * Free-designer record DTO combining the {@code common} document and its
 * linked {@code license} child records.
 */
public class FreeFormRecordDto {

    private String id;
    private String projectKey;
    private String formKey;
    private Map<String, Object> common;
    private List<Map<String, Object>> licenses;
    private boolean renderedInOut;

    public FreeFormRecordDto() {
    }

    public FreeFormRecordDto(
            String id,
            String projectKey,
            String formKey,
            Map<String, Object> common,
            List<Map<String, Object>> licenses) {
        this.id = id;
        this.projectKey = projectKey;
        this.formKey = formKey;
        this.common = common;
        this.licenses = licenses;
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getProjectKey() {
        return projectKey;
    }

    public void setProjectKey(String projectKey) {
        this.projectKey = projectKey;
    }

    public String getFormKey() {
        return formKey;
    }

    public void setFormKey(String formKey) {
        this.formKey = formKey;
    }

    public Map<String, Object> getCommon() {
        return common;
    }

    public void setCommon(Map<String, Object> common) {
        this.common = common;
    }

    public List<Map<String, Object>> getLicenses() {
        return licenses;
    }

    public void setLicenses(List<Map<String, Object>> licenses) {
        this.licenses = licenses;
    }

    public boolean isRenderedInOut() {
        return renderedInOut;
    }

    public void setRenderedInOut(boolean renderedInOut) {
        this.renderedInOut = renderedInOut;
    }
}
