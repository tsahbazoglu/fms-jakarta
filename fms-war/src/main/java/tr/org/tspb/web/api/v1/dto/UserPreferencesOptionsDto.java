package tr.org.tspb.web.api.v1.dto;

import java.util.List;

/**
 * Available UI preference options returned by {@code GET /api/v1/preferences/options}.
 */
public class UserPreferencesOptionsDto {

    private List<String> themes;
    private List<String> layouts;
    private List<String> fontSizes;
    private List<String> languages;

    public UserPreferencesOptionsDto() {
    }

    public UserPreferencesOptionsDto(
            List<String> themes,
            List<String> layouts,
            List<String> fontSizes,
            List<String> languages) {
        this.themes = themes;
        this.layouts = layouts;
        this.fontSizes = fontSizes;
        this.languages = languages;
    }

    public List<String> getThemes() {
        return themes;
    }

    public void setThemes(List<String> themes) {
        this.themes = themes;
    }

    public List<String> getLayouts() {
        return layouts;
    }

    public void setLayouts(List<String> layouts) {
        this.layouts = layouts;
    }

    public List<String> getFontSizes() {
        return fontSizes;
    }

    public void setFontSizes(List<String> fontSizes) {
        this.fontSizes = fontSizes;
    }

    public List<String> getLanguages() {
        return languages;
    }

    public void setLanguages(List<String> languages) {
        this.languages = languages;
    }
}
