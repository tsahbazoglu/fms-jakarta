package tr.org.tspb.web.api.v1.dto;

/**
 * Single row in an {@code imimTuik} import batch.
 */
public class TuikRowDto {

    private String ldapUID;
    private double periodValue;
    private double genelYonetimGiderleri;
    private double personelGiderleri;
    private double calisanSayisi;

    public TuikRowDto() {
    }

    public TuikRowDto(
            String ldapUID,
            double periodValue,
            double genelYonetimGiderleri,
            double personelGiderleri,
            double calisanSayisi) {
        this.ldapUID = ldapUID;
        this.periodValue = periodValue;
        this.genelYonetimGiderleri = genelYonetimGiderleri;
        this.personelGiderleri = personelGiderleri;
        this.calisanSayisi = calisanSayisi;
    }

    public String getLdapUID() {
        return ldapUID;
    }

    public void setLdapUID(String ldapUID) {
        this.ldapUID = ldapUID;
    }

    public double getPeriodValue() {
        return periodValue;
    }

    public void setPeriodValue(double periodValue) {
        this.periodValue = periodValue;
    }

    public double getGenelYonetimGiderleri() {
        return genelYonetimGiderleri;
    }

    public void setGenelYonetimGiderleri(double genelYonetimGiderleri) {
        this.genelYonetimGiderleri = genelYonetimGiderleri;
    }

    public double getPersonelGiderleri() {
        return personelGiderleri;
    }

    public void setPersonelGiderleri(double personelGiderleri) {
        this.personelGiderleri = personelGiderleri;
    }

    public double getCalisanSayisi() {
        return calisanSayisi;
    }

    public void setCalisanSayisi(double calisanSayisi) {
        this.calisanSayisi = calisanSayisi;
    }
}
