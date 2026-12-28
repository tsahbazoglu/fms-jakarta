package tr.org.tspb.web.api.v1.dto;

/**
 * Response envelope returned by {@code POST /api/v1/forms/{projectKey}/{formKey}/bulk-copy}.
 */
public class BulkCopyResponse {

    private String status;
    private String projectKey;
    private String formKey;
    private String targetCollection;
    private String sourcePeriod;
    private String targetPeriod;
    private int copiedCount;
    private int skippedCount;
    private String message;

    public BulkCopyResponse() {
    }

    public BulkCopyResponse(
            String status,
            String projectKey,
            String formKey,
            String targetCollection,
            String sourcePeriod,
            String targetPeriod,
            int copiedCount,
            int skippedCount,
            String message) {
        this.status = status;
        this.projectKey = projectKey;
        this.formKey = formKey;
        this.targetCollection = targetCollection;
        this.sourcePeriod = sourcePeriod;
        this.targetPeriod = targetPeriod;
        this.copiedCount = copiedCount;
        this.skippedCount = skippedCount;
        this.message = message;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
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

    public String getTargetCollection() {
        return targetCollection;
    }

    public void setTargetCollection(String targetCollection) {
        this.targetCollection = targetCollection;
    }

    public String getSourcePeriod() {
        return sourcePeriod;
    }

    public void setSourcePeriod(String sourcePeriod) {
        this.sourcePeriod = sourcePeriod;
    }

    public String getTargetPeriod() {
        return targetPeriod;
    }

    public void setTargetPeriod(String targetPeriod) {
        this.targetPeriod = targetPeriod;
    }

    public int getCopiedCount() {
        return copiedCount;
    }

    public void setCopiedCount(int copiedCount) {
        this.copiedCount = copiedCount;
    }

    public int getSkippedCount() {
        return skippedCount;
    }

    public void setSkippedCount(int skippedCount) {
        this.skippedCount = skippedCount;
    }

    public String getMessage() {
        return message;
    }

    public void setMessage(String message) {
        this.message = message;
    }
}
