package tr.org.tspb.web.api.v1.dto;

/**
 * Rendered email preview returned by {@code POST /api/v1/forms/{projectKey}/{formKey}/emails/preview}.
 */
public class EmailPreviewDto {

    private String to;
    private String subject;
    private String content;
    private String deadline;
    private boolean hasAttachment;

    public EmailPreviewDto() {
    }

    public EmailPreviewDto(String to, String subject, String content, String deadline, boolean hasAttachment) {
        this.to = to;
        this.subject = subject;
        this.content = content;
        this.deadline = deadline;
        this.hasAttachment = hasAttachment;
    }

    public String getTo() {
        return to;
    }

    public void setTo(String to) {
        this.to = to;
    }

    public String getSubject() {
        return subject;
    }

    public void setSubject(String subject) {
        this.subject = subject;
    }

    public String getContent() {
        return content;
    }

    public void setContent(String content) {
        this.content = content;
    }

    public String getDeadline() {
        return deadline;
    }

    public void setDeadline(String deadline) {
        this.deadline = deadline;
    }

    public boolean isHasAttachment() {
        return hasAttachment;
    }

    public void setHasAttachment(boolean hasAttachment) {
        this.hasAttachment = hasAttachment;
    }
}
