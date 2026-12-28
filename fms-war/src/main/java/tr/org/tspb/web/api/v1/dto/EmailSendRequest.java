package tr.org.tspb.web.api.v1.dto;

/**
 * Request payload for {@code POST /api/v1/forms/{projectKey}/{formKey}/emails/send}.
 */
public class EmailSendRequest {

    private String to;
    private String subject;
    private String content;

    public EmailSendRequest() {
    }

    public EmailSendRequest(String to, String subject, String content) {
        this.to = to;
        this.subject = subject;
        this.content = content;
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
}
