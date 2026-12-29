package tr.org.tspb.pivot.simple.ctrl;

import tr.org.tspb.util.service.DlgCtrl;
import tr.org.tspb.common.services.LoginController;
import static tr.org.tspb.constants.ProjectConstants.*;
import tr.org.tspb.common.qualifier.ViewerController;
import tr.org.tspb.common.qualifier.MyQualifier;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import jakarta.inject.Inject;
import org.bson.Document;
import org.bson.types.ObjectId;
import tr.org.tspb.util.stereotype.MyController;
import tr.org.tspb.common.qualifier.MyLoginQualifier;
import tr.org.tspb.datamodel.dao.FmsForm;
import tr.org.tspb.common.services.AppScopeSrvCtrl;
import tr.org.tspb.pivot.simple.datamodel.ItemProvider;
import tr.org.tspb.pivot.simple.datamodel.PivotRecord;
import tr.org.tspb.service.FilterService;
import tr.org.tspb.service.PivotEngineService;

/**
 *
 * @author Telman Şahbazoğlu
 */
@MyController
@MyQualifier(myEnum = ViewerController.simplePivotCtrl)
public class SimplePivotCtrl extends SimplePivotCtrlAdmin {

    @Inject
    @MyLoginQualifier
    private LoginController loginController;

    @Inject
    private DlgCtrl dialogController;

    @Inject
    private PivotEngineService pivotEngineService;

    @Inject
    private AppScopeSrvCtrl appScopeSrvCtrl;

    @Inject
    private FilterService filterService;

    private List<String> selectedFormMessages;
    private Map<String, Boolean> actionsMap;
    protected Set<String> roles;
    private PivotRecord pivotRecord;

    public void init(FmsForm myForm) {

        String role = "lmalskdvm";

        if (loginController.isUserInRole("akuser")) {
            role = "AK";
        } else if (loginController.isUserInRole("pyuser")) {
            role = "PYŞ";
        } else {
            role = "YO";
        }

        this.itemProvider = new ItemProvider(pivotEngineService.getMongoDbUtil(), role, myForm);

        this.myForm = myForm;
        this.roles = loginController.getRolesAsSet();

        if (loginController.isUserInRole(myForm.getMyProject().
                getAdminAndViewerRole())) {
            refreshLazy();
        } else {
            this.pivotRecord = findOne();
        }

        this.actionsMap = new HashMap();

        if (loginController.isUserInRole(myForm.getMyProject().
                getAdminAndViewerRole())) {
            this.actionsMap.put(ACTION_SAVE, Boolean.FALSE);
        } else if (loginController.isUserInRole(myForm.getMyProject().
                getUserRole())) {
            this.actionsMap.put(ACTION_SAVE, Boolean.TRUE);
        }

        selectedFormMessages = createFormMsg(myForm);

    }

    public String save() {
        ObjectId loginID = loginController.getLoggedUserDetail().
                getDbo().
                getObjectId();

        boolean saved = pivotEngineService.saveSimplePivotRecord(
                myForm,
                loginID,
                pivotRecord.getObjectId(),
                pivotRecord.getMember(),
                pivotRecord.toDocument());

        if (!saved) {
            dialogController.showPopupError("Hata Oluştu");
        } else if (pivotRecord.ok()) {
            dialogController.showPopupInfo2(
                    tr.org.tspb.converter.props.MessageBundleLoader.getMessage("bilgilendirme"),
                    tr.org.tspb.converter.props.MessageBundleLoader.getMessage("yanitlariniz.kaydedildi.anket.tamamlandi"));
        } else {
            dialogController.showPopupError(
                    tr.org.tspb.converter.props.MessageBundleLoader.getMessage("yanitlariniz.kaydedildi.eksikler.mevcut.anket.tamamlanmadi"));
        }

        return null;
    }

    public LoginController getLoginMB() {
        return loginController;
    }

    public void setLoginMB(LoginController loginMB) {
        this.loginController = loginMB;
    }

    public FmsForm getSelectedForm() {
        return myForm;
    }

    public void setSelectedForm(FmsForm selectedForm) {
        this.myForm = selectedForm;
    }

    public PivotRecord getPivotRecord() {
        return pivotRecord;
    }

    public void setPivotRecord(PivotRecord pivotRecord) {
        this.pivotRecord = pivotRecord;
    }

    public PivotRecord findOne() {
        return PivotRecord.toObject(itemProvider,
                pivotEngineService.findSimplePivotRecord(
                        myForm,
                        loginController.getLoggedUserDetail().getDbo().getObjectId()));
    }

    public Map getActionsMap() {
        return Collections.unmodifiableMap(this.actionsMap);
    }

    public List<String> getSelectedFormFieldKeySetAsList() {
        List<String> list = new ArrayList<>();
        for (String key : myForm.getFieldsKeySet()) {
            if (loginController.isUserInRole(myForm.getField(key).
                    getAccesscontrol())) {
                list.add(key);
            }
        }
        Collections.sort(list, new Comparator<String>() {
            @Override
            public int compare(String t, String t1) {
                String nameCurrent = myForm.getField(t).
                        getOrder().
                        toString();
                String nameNext = myForm.getField(t1).
                        getOrder().
                        toString();
                return nameNext.compareTo(nameCurrent);
            }
        });
        return list;
    }

    public List<String> getSelectedFormMessages() {
        return selectedFormMessages;
    }

    /**
     * @return the itemProvider
     */
    public ItemProvider getItemProvider() {
        return itemProvider;
    }

    public List<String> createFormMsg(FmsForm myForm) {
        return pivotEngineService.createFormMessages(myForm, filterService.getTableFilterCurrent());
    }

}
