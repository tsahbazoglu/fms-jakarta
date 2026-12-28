package tr.org.tspb.web.session.mb;

import static tr.org.tspb.constants.ProjectConstants.*;

import jakarta.faces.application.FacesMessage;
import jakarta.faces.context.FacesContext;
import jakarta.faces.model.SelectItem;
import jakarta.inject.Inject;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tr.org.tspb.common.qualifier.MyLoginQualifier;
import tr.org.tspb.common.qualifier.MyQualifier;
import tr.org.tspb.common.qualifier.ViewerController;
import tr.org.tspb.common.services.LoginController;
import tr.org.tspb.util.stereotype.MyController;
import tr.org.tspb.web.api.ApiException;
import tr.org.tspb.web.api.v1.dto.SurveyDefinitionDto;
import tr.org.tspb.web.api.v1.dto.SurveyQuestionDto;
import tr.org.tspb.web.context.ApiUserContext;
import tr.org.tspb.web.service.SurveyService;

/**
 * Thin JSF bridge bean delegating {@code anket_masak} survey loading and saving
 * to {@link SurveyService}.
 *
 * @author Telman Şahbazoğlu
 */
@MyController
@MyQualifier(myEnum = ViewerController.crudFourDim)
public class CrudFourDim implements Serializable {

    private static final long serialVersionUID = 1L;
    private static final Logger LOGGER = LoggerFactory.getLogger(CrudFourDim.class);

    public static final String MB_REFR = "#{crud4dMB}";

    @Inject
    private SurveyService surveyService;

    @Inject
    private ApiUserContext userContext;

    @Inject
    @MyLoginQualifier
    private LoginController loginController;

    private List<String> selectedFormFieldKeySetAsList = new ArrayList<>();
    private Map<String, Map<String, Object>> componentMap = new HashMap<>();
    private Map<String, Object> record = new HashMap<>();

    public Map<String, Map<String, Object>> getComponentMap() {
        return Collections.unmodifiableMap(componentMap);
    }

    public String save() {
        try {
            String username = resolveUsername();
            Map<String, Object> saved = surveyService.saveAnswers(SurveyService.DEFAULT_SURVEY_KEY, username, record);
            this.record = new HashMap<>(saved);
            addFacesMessage(FacesMessage.SEVERITY_INFO, "Kayıt başarıyla tamamlandı.");
        } catch (ApiException ex) {
            addFacesMessage(FacesMessage.SEVERITY_ERROR, ex.getMessage());
        } catch (Exception ex) {
            LOGGER.error("Unexpected error while saving survey answers", ex);
            addFacesMessage(FacesMessage.SEVERITY_ERROR, "Kaydetme işlemi sırasında bir hata oluştu.");
        }
        return null;
    }

    public String draw() {
        try {
            String username = resolveUsername();
            SurveyDefinitionDto survey = surveyService.getSurvey(SurveyService.DEFAULT_SURVEY_KEY, username);

            this.record = survey.getAnswers() != null ? new HashMap<>(survey.getAnswers()) : new HashMap<>();
            this.componentMap = new HashMap<>();
            this.selectedFormFieldKeySetAsList = new ArrayList<>();

            if (survey.getQuestions() != null) {
                for (SurveyQuestionDto q : survey.getQuestions()) {
                    Map<String, Object> map = new HashMap<>();
                    if ("selectOneMenu".equals(q.getComponentType()) && q.getOptions() != null) {
                        List<SelectItem> selectItems = new ArrayList<>();
                        for (Object opt : q.getOptions()) {
                            selectItems.add(new SelectItem(opt));
                        }
                        map.put(ITEMS, selectItems);
                    }
                    selectedFormFieldKeySetAsList.add(q.getCode());
                    map.put(LABEL, q.getLabel());
                    map.put(RENDERED, q.isRendered());
                    map.put(COMPONENTTYPE, q.getComponentType());
                    map.put(STYLE, q.getStyle());
                    componentMap.put(q.getCode(), map);
                }
            }
        } catch (ApiException ex) {
            addFacesMessage(FacesMessage.SEVERITY_ERROR, ex.getMessage());
        } catch (Exception ex) {
            LOGGER.error("Unexpected error while loading survey", ex);
            addFacesMessage(FacesMessage.SEVERITY_ERROR, "Anket bilgileri yüklenirken bir hata oluştu.");
        }
        return null;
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

    public Map<String, Object> getRecord() {
        return Collections.unmodifiableMap(record);
    }

    public void setRecord(Map<String, Object> record) {
        this.record = record;
    }

    public List<String> getSelectedFormFieldKeySetAsList() {
        return Collections.unmodifiableList(selectedFormFieldKeySetAsList);
    }

    public void setSelectedFormFieldKeySetAsList(List<String> selectedFormFieldKeySetAsList) {
        this.selectedFormFieldKeySetAsList = selectedFormFieldKeySetAsList;
    }
}
