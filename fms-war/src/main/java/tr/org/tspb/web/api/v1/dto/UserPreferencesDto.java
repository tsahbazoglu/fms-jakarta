package tr.org.tspb.web.api.v1.dto;

/**
 * User UI preferences DTO shared between {@code UserPreferencesResource} and {@code TemplateThemeHandler}.
 */
public class UserPreferencesDto {

    private String theme;
    private String layout;
    private String fontSize;
    private String fontSizePx;
    private String language;

    public UserPreferencesDto() {
    }

    public UserPreferencesDto(String theme, String layout, String fontSize, String fontSizePx, String language) {
        this.theme = theme;
        this.layout = layout;
        this.fontSize = fontSize;
        this.fontSizePx = fontSizePx;
        this.language = language;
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
        return fontSizePx;
    }

    public void setFontSizePx(String fontSizePx) {
        this.fontSizePx = fontSizePx;
    }

    public String getLanguage() {
        return language;
    }

    public void setLanguage(String language) {
        this.language = language;
    }
}
