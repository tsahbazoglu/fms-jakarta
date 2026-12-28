package tr.org.tspb.web.api.v1.dto;

import java.util.List;

/**
 * Headless form definition metadata returned by {@code GET /api/v1/forms/{projectKey}/{formKey}}.
 */
public class FormDefinitionDto {

    private String projectKey;
    private String formKey;
    private String formCode;
    private String name;
    private String rawName;
    private String formType;
    private Integer dimension;
    private String schemaVersion;
    private String db;
    private String table;
    private String pageName;
    private String userNote;
    private String constantNote;
    private boolean historyRendered;
    private String versionCollection;
    private String loginFkField;
    private String adminAndViewerRole;
    private List<FormFieldDto> fields;

    public FormDefinitionDto() {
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

    public String getFormCode() {
        return formCode;
    }

    public void setFormCode(String formCode) {
        this.formCode = formCode;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getRawName() {
        return rawName;
    }

    public void setRawName(String rawName) {
        this.rawName = rawName;
    }

    public String getFormType() {
        return formType;
    }

    public void setFormType(String formType) {
        this.formType = formType;
    }

    public Integer getDimension() {
        return dimension;
    }

    public void setDimension(Integer dimension) {
        this.dimension = dimension;
    }

    public String getSchemaVersion() {
        return schemaVersion;
    }

    public void setSchemaVersion(String schemaVersion) {
        this.schemaVersion = schemaVersion;
    }

    public String getDb() {
        return db;
    }

    public void setDb(String db) {
        this.db = db;
    }

    public String getTable() {
        return table;
    }

    public void setTable(String table) {
        this.table = table;
    }

    public String getPageName() {
        return pageName;
    }

    public void setPageName(String pageName) {
        this.pageName = pageName;
    }

    public String getUserNote() {
        return userNote;
    }

    public void setUserNote(String userNote) {
        this.userNote = userNote;
    }

    public String getConstantNote() {
        return constantNote;
    }

    public void setConstantNote(String constantNote) {
        this.constantNote = constantNote;
    }

    public boolean isHistoryRendered() {
        return historyRendered;
    }

    public void setHistoryRendered(boolean historyRendered) {
        this.historyRendered = historyRendered;
    }

    public String getVersionCollection() {
        return versionCollection;
    }

    public void setVersionCollection(String versionCollection) {
        this.versionCollection = versionCollection;
    }

    public String getLoginFkField() {
        return loginFkField;
    }

    public void setLoginFkField(String loginFkField) {
        this.loginFkField = loginFkField;
    }

    public String getAdminAndViewerRole() {
        return adminAndViewerRole;
    }

    public void setAdminAndViewerRole(String adminAndViewerRole) {
        this.adminAndViewerRole = adminAndViewerRole;
    }

    public List<FormFieldDto> getFields() {
        return fields;
    }

    public void setFields(List<FormFieldDto> fields) {
        this.fields = fields;
    }
}
