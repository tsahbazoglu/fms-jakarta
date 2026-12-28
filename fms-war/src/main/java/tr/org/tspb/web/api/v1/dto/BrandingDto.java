package tr.org.tspb.web.api.v1.dto;

/**
 * Public application branding and UI configuration metadata.
 * Intentionally excludes credentials, secrets, and internal server paths.
 */
public class BrandingDto {

    private String companyTitle;
    private String titleAcronym;
    private String logoLarge;
    private String logoSmall;
    private String icon;
    private String copyrightInfo;
    private String welcomePageContent;
    private String esignType;

    public BrandingDto() {
    }

    public BrandingDto(
            String companyTitle,
            String titleAcronym,
            String logoLarge,
            String logoSmall,
            String icon,
            String copyrightInfo,
            String welcomePageContent,
            String esignType) {
        this.companyTitle = companyTitle;
        this.titleAcronym = titleAcronym;
        this.logoLarge = logoLarge;
        this.logoSmall = logoSmall;
        this.icon = icon;
        this.copyrightInfo = copyrightInfo;
        this.welcomePageContent = welcomePageContent;
        this.esignType = esignType;
    }

    public String getCompanyTitle() {
        return companyTitle;
    }

    public void setCompanyTitle(String companyTitle) {
        this.companyTitle = companyTitle;
    }

    public String getTitleAcronym() {
        return titleAcronym;
    }

    public void setTitleAcronym(String titleAcronym) {
        this.titleAcronym = titleAcronym;
    }

    public String getLogoLarge() {
        return logoLarge;
    }

    public void setLogoLarge(String logoLarge) {
        this.logoLarge = logoLarge;
    }

    public String getLogoSmall() {
        return logoSmall;
    }

    public void setLogoSmall(String logoSmall) {
        this.logoSmall = logoSmall;
    }

    public String getIcon() {
        return icon;
    }

    public void setIcon(String icon) {
        this.icon = icon;
    }

    public String getCopyrightInfo() {
        return copyrightInfo;
    }

    public void setCopyrightInfo(String copyrightInfo) {
        this.copyrightInfo = copyrightInfo;
    }

    public String getWelcomePageContent() {
        return welcomePageContent;
    }

    public void setWelcomePageContent(String welcomePageContent) {
        this.welcomePageContent = welcomePageContent;
    }

    public String getEsignType() {
        return esignType;
    }

    public void setEsignType(String esignType) {
        this.esignType = esignType;
    }
}
