package tr.org.tspb.pivot.ctrl;

import tr.org.tspb.pivot.datamodel.PivotDataModelHandson;
import tr.org.tspb.pivot.datamodel.PivotDataModelReadonly;
import tr.org.tspb.pivot.datamodel.PivotDataModel;
import tr.org.tspb.service.PivotEngineService;
import tr.org.tspb.service.RepositoryService;

import static tr.org.tspb.constants.ProjectConstants.ADMIN_QUERY;
import static tr.org.tspb.constants.ProjectConstants.QUERY;

import tr.org.tspb.constants.exceptions.NullNotExpectedException;
import tr.org.tspb.common.util.CustomOlapHashMap;
import tr.org.tspb.common.qualifier.ViewerController;
import tr.org.tspb.common.qualifier.MyQualifier;
import java.util.*;
import jakarta.enterprise.event.Event;
import jakarta.faces.event.AjaxBehaviorEvent;
import jakarta.inject.Inject;
import org.bson.types.ObjectId;
import tr.org.tspb.pivot.event.PivotDataModelChangeEvent;
import tr.org.tspb.util.stereotype.MyController;
import org.bson.Document;
import tr.org.tspb.common.pojo.CellMultiDimensionKey;
import tr.org.tspb.common.services.LoginController;

import static tr.org.tspb.constants.ProjectConstants.FORMS;
import static tr.org.tspb.constants.ProjectConstants.MESSAGE_DIALOG;
import static tr.org.tspb.constants.ProjectConstants.PERIOD;
import static tr.org.tspb.constants.ProjectConstants.VALUE;

import tr.org.tspb.datamodel.dao.MyField;
import tr.org.tspb.datamodel.dao.FmsForm;
import tr.org.tspb.datamodel.dao.MyActions;
import tr.org.tspb.datamodel.dao.MyMap;
import tr.org.tspb.datamodel.dao.TagEvent;
import tr.org.tspb.constants.exceptions.FormConfigException;
import tr.org.tspb.constants.exceptions.MongoOrmFailedException;
import tr.org.tspb.constants.exceptions.MoreThenOneInListException;
import tr.org.tspb.constants.exceptions.UserException;
import tr.org.tspb.factory.cp.OgmCreatorIntr;
import tr.org.tspb.factory.qualifier.OgmCreatorQualifier;
import tr.org.tspb.datamodel.pojo.MyConstraintFormula;
import tr.org.tspb.outsider.intr.EsignDoor;
import tr.org.tspb.service.DownloadService;

/**
 *
 * @author Telman Şahbazoğlu
 */
@MyController
@MyQualifier(myEnum = ViewerController.crudPivot)
public class PivotModifierCtrl extends PivotImpl {

    @Inject
    @OgmCreatorQualifier
    private OgmCreatorIntr ogmCreator;

    @Inject
    private EsignDoor esignDoor;

    @Inject
    private Event<PivotDataModelChangeEvent> pivotDataModelChangeEvent;

    private List<MyConstraintFormula> successList;
    private List<MyConstraintFormula> failList = new ArrayList<>();

    private static final String LICENSE = "license";
    private static final String DATA_STATUS = "dataStatus";
    private static final String SECINIZ = " seçiniz";
    List<String> selectedFormMessages;

    private PivotDataModel pivotDataModelEdit;
    private PivotDataModel pivotDataModelRead;

    private boolean editable = false;

    protected Map<CellMultiDimensionKey, List<CustomOlapHashMap>> pivotData;

    @Inject
    private RepositoryService repositoryService;

    @Inject
    private DownloadService downloadService;

    @Inject
    private PivotEngineService pivotEngineService;

    public String saveObject() throws Exception {
        FmsForm myForm = formService.getMyForm();
        filterService.createPivotFilterCurrentOnGuiChange();
        calcService.createPivotCalcData(pivotData, true, true, myForm, getFilter());

        Map<String, Object> autosetSourceValues = new HashMap<>();
        for (MyField myField : myForm.getAutosetFields()) {
            autosetSourceValues.put(myField.getField(), getSearchObjectValue(myField.getField()));
        }

        pivotEngineService.persistPivotCells(
                myForm,
                pivotData,
                autosetSourceValues,
                loginController.getLoggedUserDetail().getUsername(),
                loginController.isUserInRole(myForm.getMyProject().getAdminRole()),
                loginController.getLoggedUserDetail().getDbo().getObjectId());

        repositoryService.runEventPostSave(new Document(getFilter()), myForm, null);
        refreshPivotData();
        return null;
    }

    public String deleteObject(LoginController loginMB, FmsForm myForm,
                               MyMap crudObject) throws Exception {
        pivotEngineService.deletePivotRecords(myForm, getFilter());
        refreshPivotData();
        return null;
    }

    public boolean isEditable() {
        return editable;
    }

    public void setEditable(boolean editable) {
        this.editable = editable;
    }

    public void cleanPivotData() {
        pivotData = new HashMap<>();
    }

    public void refreshPivotData() throws NullNotExpectedException,
            MongoOrmFailedException,
            MoreThenOneInListException, UserException, FormConfigException {

        dataService.cleanMapReduce(getFilter());
        pivotData = dataService.createPivotData(formService.getMyForm(),
                getFilter(),
                getIksDimension(), getIgrekDimension(), getMapOfMeasureField());

        calcService.applyCalcCoordinates(pivotData, formService.getMyForm(),
                getFilter());

        cellControl = ctrlService.createPivotCtrlData(getFilter());

        createPivotDataModel();

        if (formService.getMyForm().
                getSnapshotCollection() != null && false) {
            snapshotMapMultiDimension = dataService.createPivotDataSnapshot(
                    formService.getMyForm(), getFilter(),
                    getIksDimension(), getIgrekDimension(),
                    getMapOfMeasureField());
            calcService.provideSnapshotCalculatedValues(
                    snapshotMapMultiDimension, pivotData, formService.
                            getMyForm(), getFilter());
            snapshotNullHandler = pivotEngineService.findSnapshotNullHandler(
                    formService.getMyForm(), getFilter());
        }

    }

    public String showEimza22() {

        Document dBObject = new Document();
        dBObject.put(FORMS, formService.getMyForm().
                getForm());
        dBObject.put(formService.getMyForm().
                getLoginFkField(), getSearchObjectValue(formService.getMyForm().
                getLoginFkField()));

        if (formService.getMyForm().
                getField(PERIOD) != null) {
            dBObject.put(PERIOD, getSearchObjectValue(PERIOD));
        }

        List<Map> list = repositoryService
                .list(formService.getMyForm().
                        getDb(), formService.getMyForm().
                        getTable(), dBObject);

        if (list.isEmpty()) {
            dialogController.showPopupWarning(
                    "İmzalanacak Kayıtlı Veriniz Tespit Edilemedi.",
                    "2d_dialogControlAndSave");
        } else {
            pivotEngineService.sortEimzaByLicenseOrder(list);
            esignDoor.initAndShowEsignDlg(list, formService.getMyForm(),
                    "eimzaDialogND", null);
        }

        return null;
    }

    public Boolean getSelectedFormUserNote() {
        return formService.getMyForm() != null //
                && formService.getMyForm().
                getUserNote() != null //
                && !formService.getMyForm().
                getUserNote().
                isEmpty();
    }

    public void resetActions() {
        MyActions myActions = ogmCreator
                .getMyActions(formService.getMyForm(), loginController.
                                getRoleMap(),
                        new Document(filterService.getGuiFilterCurrent()),
                        loginController.getLoggedUserDetail());
        formService.getMyForm().
                initActions(myActions);
    }

    public void valueChangeListenerZet(AjaxBehaviorEvent event) {
        try {
            filterService.createPivotFilterCurrentOnGuiChange();
            createDimensionIksIgrek(formService.getMyForm());
            refreshPivotData();
            resetActions();
            setEditable(formService.getMyForm().
                    getMyActions().
                    isSave());
        } catch (NullNotExpectedException | MongoOrmFailedException
                 | MoreThenOneInListException | UserException
                 | FormConfigException ex) {
            logger.error("error occured", ex);
            dialogController.showPopupInfo(ex.getMessage(), MESSAGE_DIALOG);
        }
    }

    public void createPivotDataModel() {

        pivotDataModelEdit = new PivotDataModelHandson(
                formService.getMyForm().
                        getHandsonColWidths(),
                formService.getMyForm().
                        getHandsonRowHeaderWidth(),
                getIksDimension(),
                getIgrekDimension(),
                pivotData,
                cellControl);

        pivotDataModelRead = new PivotDataModelReadonly(
                formService.getMyForm().
                        getHandsonColWidths(),
                formService.getMyForm().
                        getHandsonRowHeaderWidth(),
                getIksDimension(),
                getIgrekDimension(),
                pivotData,
                snapshotMapMultiDimension,
                cellControl,
                snapshotNullHandler);

        List<Object> nestedHeaders = pivotEngineService.buildNestedHeadersIfApplicable(
                formService.getMyForm().getKey());
        if (!nestedHeaders.isEmpty()) {
            ((PivotDataModelReadonly) pivotDataModelRead).setNestedHeaders(nestedHeaders);
        }

        if (pivotDataModelChangeEvent != null) {
            pivotDataModelChangeEvent.fire(new PivotDataModelChangeEvent());
        }
    }

    public Map<String, String> drawGUI() throws Exception {

        FmsForm myForm = formService.getMyForm();

        createDimensionZet(myForm, false);

        createDimensionIksIgrek(myForm);

        accesControlLevel2();

        setEditable(myForm.getMyActions().isSave());

        selectedFormMessages = createFormMsg(myForm);

        TagEvent trigger = myForm.getEventFormSelection();
        if (trigger != null && TagEvent.TagEventType.showWarnErrPopup.equals(
                trigger.getType())) {
            dialogController.showPopupInfoWithOk(trigger.getMsg(),
                    MESSAGE_DIALOG);
        }

        refreshPivotData();

        return null;
    }

    public void accesControlLevel2() {
        String message = pivotEngineService.evaluateLevelTwoAccess(
                formService.getMyForm(),
                getFilter(),
                role -> loginController.isUserInRole(role));
        if (message != null) {
            dialogController.showPopupInfo(message, MESSAGE_DIALOG);
        }
    }

    public String showAllNote() {
        if (formService.getMyForm() != null) {
            String text = formService.getMyForm().
                    getUserNote();
            if (text != null) {
                dialogController.showPopupInfo(text, MESSAGE_DIALOG);
            }
        }
        return null;
    }

    public List findList(FmsForm myForm, Document searcheDBObject) throws
            Exception {
        for (String key : new HashSet<>(searcheDBObject.keySet())) {
            if (myForm.getField(key) == null) {
                searcheDBObject.remove(PERIOD);
            }
        }
        return repositoryService.findList(myForm, searcheDBObject, 1000);
    }

    public String getReportWebOzetPath() {
        return baseService.getProperties().
                getTmpDownloadPath();
    }

    public String downloadCsvFile() {
        downloadService
                .downloadCsvFilePivot(getIksDimension(), getIgrekDimension(),
                        pivotData, pivotViewerController.getPivotData());
        return null;
    }

    public void cleanData() {
        for (CellMultiDimensionKey cellMultiDimensionKey : pivotData.keySet()) {
            List<CustomOlapHashMap> customOlapHaspMaps = pivotData.get(
                    cellMultiDimensionKey);
            for (CustomOlapHashMap customOlapHaspMap : customOlapHaspMaps) {
                customOlapHaspMap.resetValue();
            }
        }
        pivotDataModelEdit = new PivotDataModelHandson(
                formService.getMyForm().
                        getHandsonColWidths(),
                formService.getMyForm().
                        getHandsonRowHeaderWidth(),
                getIksDimension(),
                getIgrekDimension(),
                pivotData,
                cellControl);
    }

    public void submitRowData(AjaxBehaviorEvent event) {
        try {
            if ("001".equals(event.getComponent().
                    getAttributes().
                    get(VALUE))) {
                cleanData();
                setEditable(false);
            } else if ("000".equals(rowObject.get(DATA_STATUS))) {
                refreshPivotData();
                setEditable(formService.getMyForm().
                        getMyActions().
                        isSave());
            } else {
                setEditable(false);
                dialogController.showPopupError(
                        "\"Bildirime konu veri bulunuyor mu?\" alanı zorunlu alandır");
            }
        } catch (Exception ex) {
            logger.error("error occured", ex);
        }
    }

    public String provideCrossCheck() {
        FmsForm myForm = formService.getMyForm();
        if (myForm.getFieldsRowKeys() != null && !myForm.getFieldsRowKeys().isEmpty()) {
            try {
                boolean shouldRefresh = pivotEngineService.saveRowStatusAndClearIfNeeded(
                        myForm,
                        rowObject,
                        getFilter(),
                        loginController.isUserInRole(myForm.getMyProject().getAdminRole()),
                        loginController.getLoggedUserDetail().getDbo().getObjectId(),
                        getSearchObjectValue(myForm.getLoginFkField()));
                if (shouldRefresh) {
                    refreshPivotData();
                }
            } catch (UserException ex) {
                dialogController.showPopupError(ex.getMessage());
            } catch (Exception ex) {
                logger.error("error occured", ex);
                dialogController.showPopupError("Kaydetme işlemi sırasında bir hata oluştu.");
            }
            return null;
        }

        try {
            String data = pivotDataModelEdit.getJsonDataToModel();
            pivotEngineService.applyHandsonMatrixValues(
                    myForm, data, getIksDimension(), getIgrekDimension(), pivotData);
            pivotDataModelEdit.setJsonDataToModel("");

            saveObject();

            Map<String, List<MyConstraintFormula>> map = ctrlService.
                    constraintCrossCheckVersionTwo(getFilter(), pivotData);

            successList = map.get("successList");
            failList = map.get("failList");

            dialogController.showPopupWarning("", "dialogControlAndSave");
        } catch (UserException ex) {
            logger.error("error occured", ex);
            dialogController.showPopup(ex.getTitle(), ex.getMessage(),
                    MESSAGE_DIALOG);
        } catch (Exception ex) {
            logger.error("error occured", ex);
            dialogController.showPopupError("Kaydetme işlemi sırasında bir hata oluştu.");
        }
        return null;
    }

    public String doNotSave() {

        try {
            loginController.logout();
        } catch (Exception ex) {
            logger.error("error occured", ex);
            dialogController.showPopupError("Oturum kapatılırken bir hata oluştu.");
        }
        return null;
    }

    public String getQuery() {
        if (loginController.isUserInRole(formService.getMyForm().
                getMyProject().
                getAdminAndViewerRole())) {
            return ADMIN_QUERY;
        }
        return QUERY;
    }

    public String sendForm() {
        try {

            Document filter = new Document(filterService.getGuiFilterCurrent());

            String successMessage = repositoryService
                    .sendForm(formService.getMyForm(),
                            (ObjectId) getSearchObjectValue(PERIOD), filter,
                            null);

            informAndReset(successMessage);
        } catch (Exception ex) {
            dialogController
                    .showPopupInfo(formService.getMyForm().
                                    getMyActions().
                                    getSendFormAction().
                                    getEnableResult().
                                    getFailMessage(),
                            MESSAGE_DIALOG);
        }
        return null;
    }

    public void informAndReset(String successMessage) {
        resetActions();
        dialogController.showPopupInfo(successMessage, MESSAGE_DIALOG);
    }

    /* **************************  GETTER/SETTER  *************************** */

    public List<MyConstraintFormula> getFailList() {
        return Collections.unmodifiableList(failList);
    }

    public List<MyConstraintFormula> getSuccessList() {
        return Collections.unmodifiableList(successList);
    }

    public List<String> getSelectedFormMessages() {
        return Collections.unmodifiableList(selectedFormMessages);
    }

    public List<String> createFormMsg(FmsForm myForm) {
        return pivotEngineService.createFormMessages(myForm, getFilter());
    }

    @Override
    public Document getFilter() {
        return filterService.getPivotFilterCurrent();
    }

    public PivotDataModel getPivotDataModelEdit() {
        return pivotDataModelEdit;
    }

    public PivotDataModel getPivotDataModelRead() {
        return pivotDataModelRead;
    }

}
