package tr.org.tspb.web.api.v1.dto;

/**
 * Request payload for resetting an LDAP user's password via
 * {@code POST /api/v1/admin/users/{uid}/reset-password}.
 */
public class LdapPasswordResetRequest {

    private String newPassword;

    public String getNewPassword() {
        return newPassword;
    }

    public void setNewPassword(String newPassword) {
        this.newPassword = newPassword;
    }
}
