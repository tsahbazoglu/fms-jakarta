package tr.org.tspb.web.api.v1.dto;

import java.util.List;
import java.util.Map;

/**
 * Survey definition + current user's saved answers.
 */
public class SurveyDefinitionDto {

    private String surveyKey;
    private List<SurveyQuestionDto> questions;
    private Map<String, Object> answers;

    public SurveyDefinitionDto() {
    }

    public SurveyDefinitionDto(
            String surveyKey,
            List<SurveyQuestionDto> questions,
            Map<String, Object> answers) {
        this.surveyKey = surveyKey;
        this.questions = questions;
        this.answers = answers;
    }

    public String getSurveyKey() {
        return surveyKey;
    }

    public void setSurveyKey(String surveyKey) {
        this.surveyKey = surveyKey;
    }

    public List<SurveyQuestionDto> getQuestions() {
        return questions;
    }

    public void setQuestions(List<SurveyQuestionDto> questions) {
        this.questions = questions;
    }

    public Map<String, Object> getAnswers() {
        return answers;
    }

    public void setAnswers(Map<String, Object> answers) {
        this.answers = answers;
    }
}
