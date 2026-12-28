package tr.org.tspb.web.api.v1.dto;

import java.util.List;

/**
 * Single question definition inside a {@link SurveyDefinitionDto}.
 */
public class SurveyQuestionDto {

    private String code;
    private String label;
    private String componentType;
    private String style;
    private boolean rendered;
    private List<Object> options;

    public SurveyQuestionDto() {
    }

    public SurveyQuestionDto(
            String code,
            String label,
            String componentType,
            String style,
            boolean rendered,
            List<Object> options) {
        this.code = code;
        this.label = label;
        this.componentType = componentType;
        this.style = style;
        this.rendered = rendered;
        this.options = options;
    }

    public String getCode() {
        return code;
    }

    public void setCode(String code) {
        this.code = code;
    }

    public String getLabel() {
        return label;
    }

    public void setLabel(String label) {
        this.label = label;
    }

    public String getComponentType() {
        return componentType;
    }

    public void setComponentType(String componentType) {
        this.componentType = componentType;
    }

    public String getStyle() {
        return style;
    }

    public void setStyle(String style) {
        this.style = style;
    }

    public boolean isRendered() {
        return rendered;
    }

    public void setRendered(boolean rendered) {
        this.rendered = rendered;
    }

    public List<Object> getOptions() {
        return options;
    }

    public void setOptions(List<Object> options) {
        this.options = options;
    }
}
