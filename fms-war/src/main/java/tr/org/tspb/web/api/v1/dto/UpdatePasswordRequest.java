package tr.org.tspb.web.api.v1.dto;

/**
 * Request payload for {@code PUT /api/v1/account/password}.
 */
public class UpdatePasswordRequest {

    private String newPassword;

    public UpdatePasswordRequest() {
    }

    public UpdatePasswordRequest(String newPassword) {
        this.newPassword = newPassword;
    }

    public String getNewPassword() {
        return newPassword;
    }

    public void setNewPassword(String newPassword) {
        this.newPassword = newPassword;
    }
}
