package tr.org.tspb.table;

import static tr.org.tspb.constants.ProjectConstants.MESSAGE_DIALOG;

import jakarta.annotation.PostConstruct;
import jakarta.inject.Inject;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;
import org.bson.Document;
import org.bson.types.ObjectId;
import tr.org.tspb.common.qualifier.MyLoginQualifier;
import tr.org.tspb.common.services.LoginController;
import tr.org.tspb.service.MasakRiskService;
import tr.org.tspb.util.service.DlgCtrl;
import tr.org.tspb.util.stereotype.MyController;

/**
 * Thin JSF bridge bean delegating MASAK risk/measure catalog loading and persistence
 * to {@link MasakRiskService}.
 *
 * @author Telman Şahbazoğlu
 */
@MyController
public class MasakMB implements Serializable {

    private static final long serialVersionUID = 1L;

    private List<Risk> risks;
    private List<Tedbir> tedbirs = new ArrayList<>();
    private Risk selectedRisk;

    @Inject
    private MasakRiskService masakRiskService;

    @Inject
    @MyLoginQualifier
    private LoginController loginController;

    @Inject
    protected DlgCtrl dialogController;

    @PostConstruct
    private void init() {
        risks = new ArrayList<>();
        for (MasakRiskService.RiskCatalogItem item : masakRiskService.getRiskCatalog()) {
            risks.add(item.isCategoryHeader()
                    ? new Risk(item.getCode(), item.getDescription(), true)
                    : new Risk(item.getCode(), item.getDescription()));
        }

        tedbirs = new ArrayList<>();
        for (MasakRiskService.MeasureCatalogItem item : masakRiskService.getMeasureCatalog()) {
            tedbirs.add(new Tedbir(item.getCode(), item.getDescription()));
        }
    }

    public void risklerigetir() {
        resetRisks();
        ObjectId memberId = loginController.getLoggedUserDetail().getDbo().getObjectId();
        List<Document> docs = masakRiskService.findSubmittedRisks(memberId);
        initRisksFromDB(docs);
    }

    void initRisksFromDB(List<Document> riskDocs) {
        if (riskDocs == null || riskDocs.isEmpty()) {
            return;
        }
        for (Risk risk : risks) {
            for (Document document : riskDocs) {
                if (risk.getCode().equals(document.getString(MasakRiskService.FIELD_RISK_CODE))) {
                    risk.setExist(true);
                }
            }
        }
    }

    public void tedbirlerigetir() {
        resetTedbirler();
        selectedRisk.setTedbirs(tedbirs);
        ObjectId memberId = loginController.getLoggedUserDetail().getDbo().getObjectId();
        Document doc = masakRiskService.findRiskDetail(memberId, selectedRisk.getCode());
        if (doc != null) {
            selectedRisk.initDataFromDB(doc);
        }
    }

    public String save() {
        ObjectId loggedUserId = loginController.getLoggedUserDetail().getDbo().getObjectId();
        MasakRiskService.SaveRiskResult result = masakRiskService.saveRisk(loggedUserId, selectedRisk.toDocument());

        if (result.isCompleted()) {
            dialogController.showPopupInfo(result.getMessage(), MESSAGE_DIALOG);
        } else {
            dialogController.showPopupError(result.getMessage());
        }
        return null;
    }

    public List<Risk> getRisks() {
        return risks;
    }

    public void setRisks(List<Risk> risks) {
        this.risks = risks;
    }

    public Risk getSelectedRisk() {
        return selectedRisk;
    }

    public void setSelectedRisk(Risk selectedRisk) {
        this.selectedRisk = selectedRisk;
    }

    private void resetTedbirler() {
        for (Tedbir tedbir : tedbirs) {
            tedbir.setCheck(false);
            tedbir.setKontrolTipi(null);
            tedbir.setUygulamaYonetimi(null);
        }
    }

    private void resetRisks() {
        for (Risk risk : risks) {
            risk.setExist(false);
            risk.setObjectId(null);
        }
    }
}
