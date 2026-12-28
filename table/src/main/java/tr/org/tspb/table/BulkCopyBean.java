package tr.org.tspb.table;

import jakarta.annotation.PostConstruct;
import jakarta.faces.application.FacesMessage;
import jakarta.faces.context.FacesContext;
import jakarta.faces.view.ViewScoped;
import jakarta.inject.Inject;
import jakarta.inject.Named;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tr.org.tspb.converter.props.MessageBundleLoader;
import tr.org.tspb.datamodel.dao.FmsForm;
import tr.org.tspb.service.BulkCopyService;
import tr.org.tspb.service.FormService;

/**
 * Thin JSF bridge bean delegating period-to-period bulk copy logic
 * to {@link BulkCopyService}.
 */
@Named
@ViewScoped
public class BulkCopyBean implements Serializable {

    private static final long serialVersionUID = 1L;
    private static final Logger logger = LoggerFactory.getLogger(BulkCopyBean.class);

    @Inject
    private FormService formService;

    @Inject
    private BulkCopyService bulkCopyService;

    private String sourcePeriod;
    private String targetPeriod;
    private List<PeriodItem> periodList;

    @PostConstruct
    public void init() {
        periodList = new ArrayList<>();
        periodList.add(new PeriodItem("2026-03", "202603"));
        periodList.add(new PeriodItem("2026-06", "202606"));
        periodList.add(new PeriodItem("2026-09", "202609"));
        periodList.add(new PeriodItem("2026-12", "202612"));
    }

    public void copyData() {
        FacesContext context = FacesContext.getCurrentInstance();

        if (sourcePeriod != null && sourcePeriod.equals(targetPeriod)) {
            addFacesMessage(context, FacesMessage.SEVERITY_ERROR, "Hata",
                    MessageBundleLoader.getMessage("kaynak.ve.hedef.donem.ayni"));
            return;
        }

        FmsForm myForm = getFormDefinition();
        if (myForm == null) {
            addFacesMessage(context, FacesMessage.SEVERITY_ERROR, "Hata",
                    MessageBundleLoader.getMessage("form.tanimi.formservice.bulunamadi"));
            logger.error("FormService or getMyForm() is null during bulk copy execution.");
            return;
        }

        try {
            BulkCopyService.BulkCopyResult result = bulkCopyService.copyFormPeriodData(
                    myForm, sourcePeriod, targetPeriod);

            if (result.isEmptySource()) {
                addFacesMessage(context, FacesMessage.SEVERITY_WARN,
                        MessageBundleLoader.getMessage("uyari"),
                        MessageBundleLoader.getMessage("kaynak.donemde")
                                + sourcePeriod
                                + MessageBundleLoader.getMessage("kopyalanacak.veri.bulunamadi"));
                return;
            }

            String msgDetail = result.getTargetCollection() + " koleksiyonu için "
                    + result.getCopiedCount() + " adet veri ("
                    + result.getSourcePeriod() + " -> " + result.getTargetPeriod() + ") kopyalandı.";
            if (result.getSkippedCount() > 0) {
                msgDetail += " (" + result.getSkippedCount()
                        + " adet kayıt üye durumu aktif olmadığı veya ilişkili alan verisi hedef dönemde bulunamadığı için kopyalanmadı)";
            }

            addFacesMessage(context, FacesMessage.SEVERITY_INFO,
                    MessageBundleLoader.getMessage("basarili"), msgDetail);
        } catch (BulkCopyService.BulkCopyValidationException ex) {
            logger.warn("Bulk copy validation failed: {}", ex.getMessage());
            addFacesMessage(context, FacesMessage.SEVERITY_ERROR, "Hata", ex.getMessage());
        } catch (Exception e) {
            logger.error("Error during bulk copy execution for collection {}", myForm.getTable(), e);
            addFacesMessage(context, FacesMessage.SEVERITY_ERROR,
                    MessageBundleLoader.getMessage("sistem.hatasi"),
                    "Kopyalama işlemi sırasında bir hata oluştu.");
        }
    }

    private void addFacesMessage(FacesContext context, FacesMessage.Severity severity, String summary, String detail) {
        if (context != null) {
            context.addMessage(null, new FacesMessage(severity, summary, detail));
        }
    }

    public FmsForm getFormDefinition() {
        return formService != null ? formService.getMyForm() : null;
    }

    public String getTargetCollection() {
        FmsForm myForm = getFormDefinition();
        return myForm != null ? myForm.getTable() : null;
    }

    public String getSourcePeriod() {
        return sourcePeriod;
    }

    public void setSourcePeriod(String sourcePeriod) {
        this.sourcePeriod = sourcePeriod;
    }

    public String getTargetPeriod() {
        return targetPeriod;
    }

    public void setTargetPeriod(String targetPeriod) {
        this.targetPeriod = targetPeriod;
    }

    public List<PeriodItem> getPeriodList() {
        return periodList;
    }

    public void setPeriodList(List<PeriodItem> periodList) {
        this.periodList = periodList;
    }

    public static class PeriodItem implements Serializable {
        private static final long serialVersionUID = 1L;

        private String label;
        private String value;

        public PeriodItem(String label, String value) {
            this.label = label;
            this.value = value;
        }

        public String getLabel() {
            return label;
        }

        public void setLabel(String label) {
            this.label = label;
        }

        public String getValue() {
            return value;
        }

        public void setValue(String value) {
            this.value = value;
        }
    }
}
