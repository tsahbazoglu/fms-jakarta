package tr.org.tspb.web.session.mb;

import jakarta.annotation.PostConstruct;
import jakarta.enterprise.context.SessionScoped;
import jakarta.faces.application.FacesMessage;
import jakarta.faces.context.FacesContext;
import jakarta.inject.Inject;
import jakarta.inject.Named;
import java.io.Serializable;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tr.org.tspb.common.qualifier.MyLoginQualifier;
import tr.org.tspb.common.services.LoginController;
import tr.org.tspb.web.api.ApiException;
import tr.org.tspb.web.api.v1.dto.UserPreferencesDto;
import tr.org.tspb.web.context.ApiUserContext;
import tr.org.tspb.web.service.UserPreferencesService;

/**
 * Thin JSF bridge bean delegating UI preferences persistence and options
 * to {@link UserPreferencesService}.
 *
 * @author Telman Şahbazoğlu
 */
@Named
@SessionScoped
public class TemplateThemeHandler implements Serializable {

    private static final long serialVersionUID = 1L;
    private static final Logger LOGGER = LoggerFactory.getLogger(TemplateThemeHandler.class);

    private String theme = UserPreferencesService.DEFAULT_THEME;
    private String layout = UserPreferencesService.DEFAULT_LAYOUT;
    private String fontSize = UserPreferencesService.DEFAULT_FONT_SIZE;
    private String language = UserPreferencesService.DEFAULT_LANGUAGE;

    @Inject
    private UserPreferencesService preferencesService;

    @Inject
    private ApiUserContext userContext;

    @Inject
    @MyLoginQualifier
    private LoginController loginController;

    @PostConstruct
    public void init() {
        String username = resolveUsername();
        if (username == null || username.isBlank()) {
            return;
        }
        try {
            applyDto(preferencesService.getPreferences(username));
        } catch (ApiException ex) {
            LOGGER.warn("Could not load preferences during session init for [{}]: {}", username, ex.getMessage());
        }
    }

    private void savePreferences() {
        String username = resolveUsername();
        if (username == null || username.isBlank()) {
            return;
        }
        try {
            UserPreferencesDto updated = preferencesService.updatePreferences(
                    username,
                    new UserPreferencesDto(this.theme, this.layout, this.fontSize, null, this.language));
            applyDto(updated);
        } catch (ApiException ex) {
            addFacesMessage(FacesMessage.SEVERITY_ERROR, ex.getMessage());
        } catch (Exception ex) {
            LOGGER.error("Unexpected error while saving preferences for [{}]", username, ex);
            addFacesMessage(FacesMessage.SEVERITY_ERROR, "Kullanıcı tercihleri kaydedilirken bir hata oluştu.");
        }
    }

    private void applyDto(UserPreferencesDto dto) {
        if (dto == null) {
            return;
        }
        this.theme = dto.getTheme();
        this.layout = dto.getLayout();
        this.fontSize = dto.getFontSize();
        this.language = dto.getLanguage();
    }

    private String resolveUsername() {
        if (userContext != null && userContext.isAuthenticated()) {
            return userContext.getUsername();
        }
        if (loginController != null && loginController.getLoggedUserDetail() != null) {
            return loginController.getLoggedUserDetail().getUsername();
        }
        return null;
    }

    private void addFacesMessage(FacesMessage.Severity severity, String summary) {
        FacesContext fc = FacesContext.getCurrentInstance();
        if (fc != null) {
            fc.addMessage(null, new FacesMessage(severity, summary, null));
        }
    }

    public void changeContract(String contract) {
        this.theme = contract;
        savePreferences();
    }

    public void changeLayout(String layout) {
        this.layout = layout;
        savePreferences();
    }

    public void changeFontSize(String fontSize) {
        this.fontSize = fontSize;
        savePreferences();
    }

    public void changeLanguage(String language) {
        this.language = language;
        savePreferences();
    }

    public String getLanguage() {
        return language != null ? language : UserPreferencesService.DEFAULT_LANGUAGE;
    }

    public void setLanguage(String language) {
        this.language = language;
    }

    public List<String> getLanguages() {
        return preferencesService.getLanguages();
    }

    public String getTheme() {
        return theme;
    }

    public void setTheme(String theme) {
        this.theme = theme;
    }

    public String getLayout() {
        return layout;
    }

    public void setLayout(String layout) {
        this.layout = layout;
    }

    public String getFontSize() {
        return fontSize;
    }

    public void setFontSize(String fontSize) {
        this.fontSize = fontSize;
    }

    public String getFontSizePx() {
        return preferencesService.resolveFontSizePx(this.fontSize);
    }

    public List<String> getFontSizes() {
        return preferencesService.getFontSizes();
    }

    public List<String> getThemes() {
        return preferencesService.getThemes();
    }
}
