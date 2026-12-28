package tr.org.tspb.web.api.v1.dto;

/**
 * Request payload for {@code POST /api/v1/forms/{projectKey}/{formKey}/records/{id}/workflow/transition}.
 */
public class WorkflowTransitionRequest {

    private String targetState;
    private String trigger;
    private String resultMessage;

    public WorkflowTransitionRequest() {
    }

    public WorkflowTransitionRequest(String targetState, String trigger, String resultMessage) {
        this.targetState = targetState;
        this.trigger = trigger;
        this.resultMessage = resultMessage;
    }

    public String getTargetState() {
        return targetState;
    }

    public void setTargetState(String targetState) {
        this.targetState = targetState;
    }

    public String getTrigger() {
        return trigger;
    }

    public void setTrigger(String trigger) {
        this.trigger = trigger;
    }

    public String getResultMessage() {
        return resultMessage;
    }

    public void setResultMessage(String resultMessage) {
        this.resultMessage = resultMessage;
    }
}
