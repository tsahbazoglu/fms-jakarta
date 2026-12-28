package tr.org.tspb.web.api.v1.dto;

/**
 * Request payload for {@code POST /api/v1/forms/{projectKey}/{formKey}/bulk-copy}.
 */
public class BulkCopyRequest {

    private String sourcePeriod;
    private String targetPeriod;
    private String periodDb;
    private String periodCollection;
    private String loginFkField;

    public BulkCopyRequest() {
    }

    public BulkCopyRequest(String sourcePeriod, String targetPeriod) {
        this.sourcePeriod = sourcePeriod;
        this.targetPeriod = targetPeriod;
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

    public String getPeriodDb() {
        return periodDb;
    }

    public void setPeriodDb(String periodDb) {
        this.periodDb = periodDb;
    }

    public String getPeriodCollection() {
        return periodCollection;
    }

    public void setPeriodCollection(String periodCollection) {
        this.periodCollection = periodCollection;
    }

    public String getLoginFkField() {
        return loginFkField;
    }

    public void setLoginFkField(String loginFkField) {
        this.loginFkField = loginFkField;
    }
}
