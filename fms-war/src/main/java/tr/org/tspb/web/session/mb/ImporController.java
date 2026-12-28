package tr.org.tspb.web.session.mb;

import jakarta.faces.application.FacesMessage;
import jakarta.faces.context.FacesContext;
import jakarta.inject.Inject;
import java.io.InputStream;
import java.io.Serializable;
import java.text.MessageFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.primefaces.event.FileUploadEvent;
import org.primefaces.model.file.UploadedFile;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tr.org.tspb.common.services.AppScopeSrvCtrl;
import tr.org.tspb.datamodel.custom.TuikData;
import tr.org.tspb.datamodel.dao.FmsForm;
import tr.org.tspb.service.FormService;
import tr.org.tspb.util.stereotype.MyController;
import tr.org.tspb.web.api.ApiException;
import tr.org.tspb.web.service.TuikImportService;

/**
 * Thin JSF bridge bean delegating {@code imimTuik} XLSX parsing and persistence
 * to {@link TuikImportService}.
 *
 * @author Telman Şahbazoğlu
 */
@MyController
public class ImporController implements Serializable {

    private static final long serialVersionUID = 1L;
    private static final Logger LOGGER = LoggerFactory.getLogger(ImporController.class);

    @Inject
    private TuikImportService tuikImportService;

    @Inject
    private AppScopeSrvCtrl uysApplicationMB;

    @Inject
    private FormService formService;

    private UploadedFile uploadedFile;
    private List<TuikData> listOfToBeUpsert = new ArrayList<>();

    public void uploadImportDataMB(FileUploadEvent event) {
        uysApplicationMB.initKpbMemberCache();
        listOfToBeUpsert = new ArrayList<>();
        uploadedFile = event.getFile();

        FmsForm myForm = formService != null ? formService.getMyForm() : null;
        if (myForm == null || !TuikImportService.IMIM_TUIK_FORM_KEY.equals(myForm.getKey())) {
            return;
        }

        try (InputStream is = uploadedFile.getInputStream()) {
            listOfToBeUpsert = tuikImportService.parseXlsx(is);
            addMessage(null, "Dosya başarıyla okundu.", listOfToBeUpsert.size() + " kayıt hazırlandı.",
                    FacesMessage.SEVERITY_INFO);
        } catch (ApiException ex) {
            showNOKMessage(ex.getMessage());
        } catch (Exception ex) {
            LOGGER.error("Unexpected error while uploading import data", ex);
            showNOKMessage("Dosya yükleme işlemi sırasında bir hata oluştu.");
        }
    }

    public String writeToDb() {
        FmsForm myForm = formService != null ? formService.getMyForm() : null;
        if (myForm == null || !TuikImportService.IMIM_TUIK_FORM_KEY.equals(myForm.getKey())) {
            return null;
        }
        try {
            tuikImportService.importRecords(
                    myForm.getDb(),
                    myForm.getTable(),
                    myForm.getKey(),
                    listOfToBeUpsert,
                    false);
            addMessage(null, "Kayıtlar başarıyla aktarıldı.", null, FacesMessage.SEVERITY_INFO);
        } catch (ApiException ex) {
            showNOKMessage(ex.getMessage());
        } catch (Exception ex) {
            LOGGER.error("Unexpected error while writing imimTuik records to DB", ex);
            showNOKMessage("Kaydetme işlemi sırasında bir hata oluştu.");
        }
        return null;
    }

    protected void showNOKMessage(String nokMessage) {
        addMessage(null,
                MessageFormat.format("{0}", nokMessage),
                nokMessage,
                FacesMessage.SEVERITY_ERROR);
    }

    protected void addMessage(String componentId, String summary, String message, FacesMessage.Severity severity) {
        FacesContext fc = FacesContext.getCurrentInstance();
        if (fc != null) {
            fc.addMessage(componentId, new FacesMessage(severity, summary, message));
        }
    }

    public AppScopeSrvCtrl getUysApplicationMB() {
        return uysApplicationMB;
    }

    public void setUysApplicationMB(AppScopeSrvCtrl uysApplicationMB) {
        this.uysApplicationMB = uysApplicationMB;
    }

    public String getImportTextFormat() {
        return formService.getMyForm() == null ? "no structure" : formService.getMyForm().getImportTextFormat();
    }

    public List<TuikData> getListOfToBeUpsert() {
        return Collections.unmodifiableList(listOfToBeUpsert);
    }

    public void setListOfToBeUpsert(List<TuikData> listOfToBeUpsert) {
        this.listOfToBeUpsert = listOfToBeUpsert;
    }

    public UploadedFile getUploadedFile() {
        return uploadedFile;
    }

    public void setUploadedFile(UploadedFile uploadedFile) {
        this.uploadedFile = uploadedFile;
    }
}
