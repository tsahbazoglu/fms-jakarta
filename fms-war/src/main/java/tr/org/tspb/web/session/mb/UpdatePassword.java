package tr.org.tspb.web.session.mb;

import jakarta.enterprise.context.SessionScoped;
import jakarta.enterprise.inject.spi.CDI;
import jakarta.faces.application.FacesMessage;
import jakarta.faces.context.FacesContext;
import jakarta.inject.Inject;
import jakarta.inject.Named;
import java.io.Serializable;
import java.util.Properties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tr.org.tspb.common.services.LoginController;
import tr.org.tspb.web.api.ApiException;
import tr.org.tspb.web.context.ApiUserContext;
import tr.org.tspb.web.service.PasswordService;

/**
 * Thin JSF bridge bean delegating password updates to {@link PasswordService}.
 * Keeps UI state and {@link FacesMessage} feedback in the web tier while
 * delegating LDAP logic to the shared headless service.
 *
 * @author Telman Şahbazoğlu
 */
@Named("updatePassword")
@SessionScoped
public class UpdatePassword implements Serializable {

    private static final Logger LOGGER = LoggerFactory.getLogger(UpdatePassword.class);

    public static final String USERS_OU = PasswordService.USERS_OU;

    @Inject
    private PasswordService passwordService;

    @Inject
    private ApiUserContext userContext;

    private String passwordNew;

    public static String createUserDN(String username) {
        return PasswordService.createUserDN(username);
    }

    public Properties getServerProperties() {
        return passwordService.getServerProperties();
    }

    public String update() {
        try {
            String username = resolveUsername();
            passwordService.updatePassword(username, passwordNew);
            this.passwordNew = null;
            addFacesMessage(FacesMessage.SEVERITY_INFO, "Şifreniz başarıyla güncellendi.");
        } catch (ApiException ex) {
            addFacesMessage(FacesMessage.SEVERITY_ERROR, ex.getMessage());
        } catch (Exception ex) {
            LOGGER.error("Unexpected error while updating password via JSF", ex);
            addFacesMessage(FacesMessage.SEVERITY_ERROR, "Şifre güncelleme işlemi sırasında bir hata oluştu.");
        }
        return null;
    }

    private String resolveUsername() {
        if (userContext != null && userContext.isAuthenticated()) {
            return userContext.getUsername();
        }
        LoginController loginMB = CDI.current().select(LoginController.class).get();
        return loginMB != null ? loginMB.getUsername() : null;
    }

    private void addFacesMessage(FacesMessage.Severity severity, String summary) {
        FacesContext fc = FacesContext.getCurrentInstance();
        if (fc != null) {
            fc.addMessage(null, new FacesMessage(severity, summary, null));
        }
    }

    public String getPasswordNew() {
        return passwordNew;
    }

    public void setPasswordNew(String passwordNew) {
        this.passwordNew = passwordNew;
    }
}
