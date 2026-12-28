package tr.org.tspb.web.session.mb;

import jakarta.annotation.PostConstruct;
import jakarta.inject.Inject;
import java.io.Serializable;
import java.util.ResourceBundle;
import tr.org.tspb.util.stereotype.MyController;
import tr.org.tspb.web.service.I18nService;

/**
 * Thin JSF bridge bean delegating localized label lookups to {@link I18nService}.
 * Preserves {@code #{fmsLabels.messages}} EL bindings across Facelets templates.
 *
 * @author Telman Şahbazoğlu
 */
@MyController
public class FmsLabels implements Serializable {

    private static final long serialVersionUID = 1L;

    @Inject
    private I18nService i18nService;

    @Inject
    private TemplateThemeHandler themeHandler;

    private transient ResourceBundle messages;

    @PostConstruct
    public void init() {
        this.messages = i18nService.getLabelsBundle(resolveLanguage());
    }

    public ResourceBundle getMessages() {
        if (messages == null) {
            messages = i18nService.getLabelsBundle(resolveLanguage());
        }
        return messages;
    }

    private String resolveLanguage() {
        return (themeHandler != null && themeHandler.getLanguage() != null)
                ? themeHandler.getLanguage()
                : "tr";
    }
}
