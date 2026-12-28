package tr.org.tspb.web.api.v1.dto;

import java.util.Map;

/**
 * Request payload for {@code POST /api/v1/forms/{projectKey}/{formKey}/emails/preview}.
 */
public class EmailPreviewRequest {

    private String emailType;
    private Map<String, Object> record;

    public EmailPreviewRequest() {
    }

    public String getEmailType() {
        return emailType;
    }

    public void setEmailType(String emailType) {
        this.emailType = emailType;
    }

    public Map<String, Object> getRecord() {
        return record;
    }

    public void setRecord(Map<String, Object> record) {
        this.record = record;
    }
}
