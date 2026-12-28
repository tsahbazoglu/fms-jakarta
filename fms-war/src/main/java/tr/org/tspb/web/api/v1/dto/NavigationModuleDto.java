package tr.org.tspb.web.api.v1.dto;

import java.util.List;

/**
 * Navigation module DTO containing its authorized forms.
 */
public class NavigationModuleDto {

    private String moduleKey;
    private String projectKey;
    private String name;
    private String rawName;
    private int menuOrder;
    private List<NavigationFormDto> forms;

    public NavigationModuleDto() {
    }

    public NavigationModuleDto(
            String moduleKey,
            String projectKey,
            String name,
            String rawName,
            int menuOrder,
            List<NavigationFormDto> forms) {
        this.moduleKey = moduleKey;
        this.projectKey = projectKey;
        this.name = name;
        this.rawName = rawName;
        this.menuOrder = menuOrder;
        this.forms = forms;
    }

    public String getModuleKey() {
        return moduleKey;
    }

    public void setModuleKey(String moduleKey) {
        this.moduleKey = moduleKey;
    }

    public String getProjectKey() {
        return projectKey;
    }

    public void setProjectKey(String projectKey) {
        this.projectKey = projectKey;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getRawName() {
        return rawName;
    }

    public void setRawName(String rawName) {
        this.rawName = rawName;
    }

    public int getMenuOrder() {
        return menuOrder;
    }

    public void setMenuOrder(int menuOrder) {
        this.menuOrder = menuOrder;
    }

    public List<NavigationFormDto> getForms() {
        return forms;
    }

    public void setForms(List<NavigationFormDto> forms) {
        this.forms = forms;
    }
}
