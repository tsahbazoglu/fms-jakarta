package tr.org.tspb.page;

import static tr.org.tspb.constants.ProjectConstants.*;
//
import java.io.Serializable;
import java.text.MessageFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
//
import jakarta.annotation.PostConstruct;
import jakarta.el.ELContext;
import jakarta.el.ExpressionFactory;
import jakarta.faces.application.Application;
import jakarta.faces.application.FacesMessage;
import jakarta.faces.component.UIComponent;
import jakarta.faces.component.UISelectItems;
import jakarta.faces.component.UISelectOne;
import jakarta.faces.component.ValueHolder;
import jakarta.faces.context.FacesContext;
import jakarta.faces.event.AbortProcessingException;
import jakarta.faces.event.AjaxBehaviorEvent;
import jakarta.faces.event.ValueChangeEvent;
import jakarta.faces.event.ValueChangeListener;
import jakarta.faces.model.SelectItem;
import jakarta.inject.Inject;
import jakarta.mail.MessagingException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
//
import com.mongodb.MongoConfigurationException;
import java.io.InputStream;
import org.bson.types.ObjectId;
import org.primefaces.event.SelectEvent;
import org.primefaces.model.StreamedContent;
import org.bson.Document;
import org.primefaces.event.FileUploadEvent;
import org.primefaces.model.file.UploadedFile;
import org.slf4j.Logger;
import tr.org.tspb.util.stereotype.MyController;
import tr.org.tspb.common.qualifier.MyQualifier;
import tr.org.tspb.common.qualifier.ViewerController;
import tr.org.tspb.common.qualifier.MyCtrlServiceQualifier;
import tr.org.tspb.common.qualifier.MyLoginQualifier;
import tr.org.tspb.common.services.AppScopeSrvCtrl;
import tr.org.tspb.common.services.BaseService;
import tr.org.tspb.common.services.LoginController;
import tr.org.tspb.common.services.MailService;
import tr.org.tspb.service.RepositoryService;
import tr.org.tspb.converter.base.SelectOneObjectIdConverter;
import tr.org.tspb.converter.base.SelectOneStringConverter;
import tr.org.tspb.converter.props.MessageBundleLoader;
import tr.org.tspb.datamodel.dao.MyField;
import tr.org.tspb.datamodel.dao.FmsForm;
import tr.org.tspb.datamodel.dao.MyMap;
import tr.org.tspb.datamodel.dao.MyNotifies;
import tr.org.tspb.datamodel.dao.TagEvent;
import tr.org.tspb.constants.exceptions.FormConfigException;
import tr.org.tspb.constants.exceptions.NullNotExpectedException;
import tr.org.tspb.constants.exceptions.UserException;
import tr.org.tspb.factory.qualifier.OgmCreatorQualifier;
import tr.org.tspb.outsider.intr.ReportDoor;
import tr.org.tspb.outsider.qualifier.DefaultReportDoor;
import tr.org.tspb.datamodel.pojo.ComponentType;
import tr.org.tspb.datamodel.pojo.UserDetail;
import tr.org.tspb.service.CtrlService;
import tr.org.tspb.service.FilterService;
import tr.org.tspb.service.FormService;
import tr.org.tspb.service.OneDimPageService;
import tr.org.tspb.util.service.DlgCtrl;
import tr.org.tspb.factory.cp.OgmCreatorIntr;
import tr.org.tspb.datamodel.pojo.PostSaveResult;
import tr.org.tspb.outsider.intr.EsignDoor;
import tr.org.tspb.service.CalcService;

/**
 *
 * @author Telman Şahbazoğlu
 */
@MyController
@MyQualifier(myEnum = ViewerController.crudOneDim)
public class CrudOneDim implements ValueChangeListener, Serializable {

    @Inject
    private EsignDoor esignDoor;

    @Inject
    @DefaultReportDoor
    private ReportDoor reportDoor;

    @Inject
    private FormService formService;

    @Inject
    private DlgCtrl dialogController;

    @Inject
    private FilterService filterService;

    @Inject
    @MyLoginQualifier
    private LoginController loginController;

    @Inject
    private RepositoryService repositoryService;

    @Inject
    private BaseService baseService;

    @Inject
    private MailService mailService;

    @Inject
    private AppScopeSrvCtrl uysApplicationMB;

    @Inject
    @MyCtrlServiceQualifier
    protected CtrlService ctrlService;

    @Inject
    private Logger logger;

    @Inject
    private OneDimPageService oneDimPageService;

    @Inject
    @OgmCreatorQualifier
    private OgmCreatorIntr ogmCreator;

    @Inject
    private CalcService calcService;

    private List<Map<String, String>> listFileData = new ArrayList<>();
    private List<String> selectedFormMessages;
    private List versionHistory = new ArrayList();
    private List historyColumnModel = new ArrayList();
    private String mongoUploadFileType;
    private String invalidFileMessage;
    private String toBeDeletedFileID;
    private int fileLimit;
    private final boolean enableHistoryOnSave = true;
    private final static String WRITE_TO = "GRIDFS_DB";
    private final static String DLG_DESC = "wvDescDlg";
    private MyField selectedField;
    private UploadedFile uploadedFile;
    private MyMap crudObject;
    private Map<String, MyField> componentMap = new HashMap();

    @PostConstruct
    public void init() {
        crudObject = ogmCreator.getCrudObject();
    }

    public boolean isEnableHistoryOnSave() {
        return enableHistoryOnSave;
    }

    public MyField getSelectedField() {
        return selectedField;
    }

    public void setSelectedField(MyField selectedField) {
        this.selectedField = selectedField;
    }

    public String showMyFieldDesc() {
        dialogController.showPopup(DLG_DESC);
        return null;
    }

    public static ELContext getELContext() {
        return FacesContext.getCurrentInstance().getELContext();
    }

    public static ExpressionFactory getExpressionFactory() {
        return getApplication().getExpressionFactory();
    }

    public static Application getApplication() {
        return FacesContext.getCurrentInstance().getApplication();
    }

    public StreamedContent getFile() {
        return reportDoor.getFile(formService.getMyForm(), crudObject);
    }

    public List<String> getSelectedFormMessages() {
        return Collections.unmodifiableList(selectedFormMessages);
    }

    public String getToBeDeletedFileID() {
        return toBeDeletedFileID;
    }

    public void setToBeDeletedFileID(String toBeDeletedFileID) {
        this.toBeDeletedFileID = toBeDeletedFileID;
    }

    public String deleteFile() {
        oneDimPageService.deleteFile(baseService.getProperties().getUploadTable(), toBeDeletedFileID);
        refreshUploadedFileList();
        return null;
    }

    public String deleteObject() {
        //FIXME messagebundle
        dialogController.showPopupError("Tek boyutlu form lar üzerinde silme eylemi bloke edildi.");
        return null;
    }

    public String showAllNote() {
        if (formService.getMyForm() != null) {
            String text = formService.getMyForm().getUserNote();
            if (text != null) {
                dialogController.showPopupInfo(text, MESSAGE_DIALOG);
            }
        }
        return null;
    }

    public Boolean getSelectedFormUserNote() {
        return formService.getMyForm() != null && formService.getMyForm().getUserNote() != null && !formService.getMyForm().getUserNote().isEmpty();
    }

    public String showEimza() {
        try {
            if (Boolean.TRUE.equals(esignDoor.disabled())) {
                FacesContext.getCurrentInstance().addMessage(null, new FacesMessage(FacesMessage.SEVERITY_ERROR, "", "eSign module is not activated"));
                return null;
            }
            String missingAttachmentField = oneDimPageService.findMissingRequiredAttachmentField(formService.getMyForm(), listFileData);
            if (missingAttachmentField != null) {
                FacesContext.getCurrentInstance().addMessage(null, new FacesMessage(
                        FacesMessage.SEVERITY_ERROR,
                        MessageFormat.format("[{0}] {1}", missingAttachmentField, MessageBundleLoader.getMessage("requiredMessage")),
                        "*"));
                throw new UserException("Dosya Eksik, Lütfen Dosya Yükleyiniz.");
            }

            Document query = oneDimPageService.buildEimzaQuery(formService.getMyForm(), filterService.getTableFilterCurrent());
            List<Map> listOfCruds = repositoryService.list(formService.getMyForm().getDb(), formService.getMyForm().getTable(), query);

            if (listOfCruds.isEmpty()) {
                dialogController.showPopupWarning("İmzalanacak Kayıtlı Veriniz Tespit Edilemedi.", MESSAGE_DIALOG);
            } else {
                esignDoor.iniAndShowEsignDlgV1(new TreeMap<Integer, String>(), listOfCruds, formService.getMyForm(), "widgetVarToBeSignedDialog", UNIQUE);
            }
        } catch (UserException ue) {
            logger.error("error occured", ue);
            dialogController.showPopupError(ue.getMessage());
        } catch (Exception ex) {
            logger.error("error occured", ex);
        }

        return null;
    }

    public String getSelectedFormConstantNote() {
        return formService.getMyForm() == null ? " " : formService.getMyForm().getConstantNote();
    }

    public void drawGUI(FmsForm myForm) throws Exception {
        drawGUI(myForm, filterService.getTableFilterCurrent());
        formService.getMyForm().runAjaxBulk(getComponentMap(), crudObject, loginController.getRoleMap(), loginController.getLoggedUserDetail());

    }

    public void drawGUI(FmsForm myForm, Document filter) throws Exception {
        oneDimPageService.ensureUniqueIndexes(myForm);

        if (crudObject == null) {
            crudObject = ogmCreator.getCrudObject();
        }
        oneDimPageService.loadAndArmRecord(
                myForm,
                crudObject,
                filter,
                filterService.getTableFilterCurrent(),
                loginController.getRolesAsSet(),
                loginController.isUserInRole(myForm.getMyProject().getAdminRole()),
                loginController.getLoggedUserDetail().getDbo());

        if (myForm.getVersionCollection() != null) {
            Map<String, List> map = oneDimPageService.fetchVersionHistory(myForm, (ObjectId) crudObject.get(MONGO_ID));
            historyColumnModel = map.get(COLUMN_LIST);
            versionHistory = map.get(ROW_LIST);
        }

        drawPopupGUI();

        selectedFormMessages = createFormMsg(myForm);

        TagEvent trigger = myForm.getEventFormSelection();
        if (trigger != null && TagEvent.TagEventType.showWarnErrPopup.equals(trigger.getType())) {
            dialogController.showPopupInfoWithOk(trigger.getMsg(), MESSAGE_DIALOG);
        }

        if ("debug".equals(baseService.getProperties().getDebugMode())) {
            dialogController.showPopupInfo(new StringBuilder().append("You see this message because of server properties DEBUG_MODE is set to debug.").append(myForm.printToConfigAnalyze("smth")).append("<br/>").append("<u>query :</u>").append("<br/><br/>").append("filter : ").append(filterService.getTableFilterCurrent().toString()).toString(), MESSAGE_DIALOG);
        }
    }

    public List getVersionHistory() {
        return Collections.unmodifiableList(versionHistory);
    }

    public List getHistoryColumnModel() {
        return Collections.unmodifiableList(historyColumnModel);
    }

    public void drawPopupGUI() throws FormConfigException {

        componentMap = new HashMap();

        boolean hasInputFile = false;

        for (String key : formService.getMyForm().getFieldsKeySet()) {

            MyField myField = formService.getMyForm().getField(key);

            // recalculate rendered property
            myField.calcWfRendered(crudObject, loginController.getRoleMap(), filterService.getTableFilterCurrent());

            // recalculate defaultValue property
            if (crudObject.get(key) == null) {
                Object resolvedDefault = oneDimPageService.resolveFieldDefaultValue(
                        formService.getMyForm(),
                        myField,
                        filterService.getTableFilterCurrent(),
                        loginController.getRolesAsList());
                if (resolvedDefault != null) {
                    crudObject.put(key, resolvedDefault);
                }
            }

            if (INPUT_FILE.equals(myField.getComponentType())) {
                if (myField.getFileType() != null) {
                    setFileLimit(myField.getFileLimit());
                    //FIXME messagebundle
                    setMongoUploadFileType("/(\\.|\\/)(pdf)$/");
                    setInvalidFileMessage("Geçersiz Dosya Tipi (Sadece PDF dosyalar eklenebilir) : ");

                    switch (myField.getFileType()) {
                        case "pdf":
                            setMongoUploadFileType("/(\\.|\\/)(pdf)$/");
                            setInvalidFileMessage("Geçersiz Dosya Tipi (Sadece PDF dosyalar eklenebilir) : ");
                            break;
                        case "image":
                            setMongoUploadFileType("/(\\.|\\/)(jpg|png|JPEG|JPG|PNG)$/");
                            setInvalidFileMessage("Geçersiz Dosya Tipi (Sadece resim [jpg, png, JPEG, JPG, PNG] formatında dosyalar eklenebilir) : ");
                            break;
                        default:
                            break;
                    }
                    hasInputFile = true;
                }
            }

            if (!getAutoComplete().equals(myField.getComponentType())) {
                myField.createSelectItems(filterService.getTableFilterCurrent(), crudObject, loginController.getRoleMap(), loginController.getLoggedUserDetail(), false);
            }

            componentMap.put(key, myField);
        }

        if (hasInputFile) {
            refreshUploadedFileList();
        }

        List<Map> listOfCruds = new ArrayList();
        listOfCruds.add(new Document(crudObject));

        esignDoor.initAndFindEsignsV1(formService.getMyForm(), null, listOfCruds, UNIQUE);

    }

    public String saveObject() {

        try {

            Object loginFkfiledValue = crudObject.get(formService.getMyForm().getLoginFkField());

            if (loginFkfiledValue != null) {
                if (!(loginController.getLoggedUserDetail().getDbo().getObjectId().equals(loginFkfiledValue))) {
                    if (!(loginController.isUserInRole(formService.getMyForm().getMyProject().getAdminRole()))) {
                        throw new Exception("Sisteme girş yapan kullanıcı yalnızca kendisine ait veri ekleyip değiştirebilir.");
                    }
                }
            }

            if (repositoryService.runEventPreSaveV1(filterService.getTableFilterCurrent(), crudObject)) {
                return null;
            }

            saveObject(formService.getMyForm(), loginController, crudObject);

            drawGUI(formService.getMyForm(), filterService.getTableFilterCurrent());

            formService.getMyForm().runAjaxBulk(getComponentMap(), crudObject, loginController.getRoleMap(), loginController.getLoggedUserDetail());

        } catch (UserException ex) {
            logger.error("error occured", ex);
            dialogController.showPopupError(ex.getMessage());
        } catch (Exception ex) {
            logger.error("error occured", ex);
            dialogController.showPopupError("Beklenmeyen Hata Oluştu.");
        }
        return null;
    }

    public MyMap getMyObject() {
        return crudObject;
    }

    public void setMyObject(MyMap myObject) {
        this.crudObject = myObject;
    }

    /**
     * This function is responsible on updating the SelectItems on SelectOneMenu
     * component
     *
     * @param form
     * @param observerKey
     * @param observableKey
     * @param observableValue
     */
    public void updateSelectItems(Document form, String observerKey, String observableKey, Object observableValue) {

        String observerClientId = SelectOneObjectIdConverter.mapClientIdPerMongoKey.get(observerKey);

        UIComponent uiComponent = FacesContext.getCurrentInstance().getViewRoot();

        if (observerClientId == null) {
            logger.error("observerClientId==null");
        }

        uiComponent = uiComponent.findComponent(observerClientId);

        if (uiComponent instanceof UISelectOne) {
            List list = new ArrayList();

            if (observableValue instanceof ObjectId) {
                list.add(new SelectItem(SelectOneObjectIdConverter.NULL_VALUE, SELECT_PLEASE));
            } else {
                list.add(new SelectItem(SelectOneStringConverter.NULL_VALUE, SELECT_PLEASE));
            }

            List<Document> cursor = oneDimPageService.findObserverSelectDocuments(
                    (String) form.get(FORM_DB),
                    (String) form.get(COLLECTION),
                    observerKey,
                    observableKey,
                    observableValue);

            for (Document object : cursor) {
                list.add(new SelectItem(object.get(MONGO_ID), object.getString(NAME)));
            }

            UISelectItems items = new UISelectItems();

            Collections.sort(list, new Comparator() {
                @Override
                public int compare(Object t1, Object t2) {
                    if (t1 instanceof SelectItem) {
                        String m1 = ((SelectItem) t1).getLabel();
                        String m2 = ((SelectItem) t2).getLabel();

                        if ("diğer".equalsIgnoreCase(m1) || "diğer, diğer".equalsIgnoreCase(m1)) {
                            return 1;
                        }

                        return m2.compareToIgnoreCase(m2);
                    }
                    return 0;
                }
            });

            items.setValue(list);
            uiComponent.getChildren().clear();
            uiComponent.getChildren().add(items);
            ((ValueHolder) uiComponent).setConverter(new SelectOneObjectIdConverter());
        }
    }

    @Override
    public void processValueChange(ValueChangeEvent event) throws AbortProcessingException {
        throw new UnsupportedOperationException("CrudOneDim.processValueChange()");
//        String field = (String) event.getComponent().getAttributes().get("mongoField");
//        crudObject.put(field, event.getComponent().getAttributes().get("value"));
//        UysObservable uysObservable = field == null ? null : getMapObservables(field);
//        if (uysObservable != null) {
//            uysObservable.notifyObservers(event.getComponent().getAttributes().get("value"));
//        }
    }

    public void dateChange(SelectEvent event) {
    }

    public List<String> createFormMsg(FmsForm myForm) {
        return oneDimPageService.createFormMessages(myForm, filterService.getTableFilterCurrent());
    }

    public int getFileLimit() {
        return fileLimit;
    }

    public void setFileLimit(int fileLimit) {
        this.fileLimit = fileLimit;
    }

    public String getMongoUploadFileType() {
        return mongoUploadFileType;
    }

    public void setMongoUploadFileType(String mongoUploadFileType) {
        this.mongoUploadFileType = mongoUploadFileType;
    }

    public String getInvalidFileMessage() {
        return invalidFileMessage;
    }

    public void setInvalidFileMessage(String invalidFileMessage) {
        this.invalidFileMessage = invalidFileMessage;
    }

    public void refreshUploadedFileList() {
        ObjectId myCommonRecordID = (ObjectId) crudObject.get(MONGO_ID);
        listFileData = repositoryService.findGridFsFileList(myCommonRecordID);
    }

    public ObjectId saveObject(FmsForm myForm, LoginController loginMB, MyMap crudObject) throws UserException, MessagingException, NullNotExpectedException, FormConfigException {
        FmsForm activeForm = formService.getMyForm();
        Object loginFkFieldValue = crudObject.get(activeForm.getLoginFkField());

        oneDimPageService.validateOwnership(
                loginFkFieldValue,
                loginController.isUserInRole(activeForm.getMyProject().getAdminRole()),
                loginController.getLoggedUserDetail().getDbo(),
                loginController.getLoggedUserDetail().getEimzaPersonels());

        String missingAttachmentField = oneDimPageService.findMissingRequiredAttachmentField(activeForm, listFileData);
        if (missingAttachmentField != null) {
            FacesContext.getCurrentInstance().addMessage(null, new FacesMessage(
                    FacesMessage.SEVERITY_ERROR,
                    MessageFormat.format("[{0}] {1}", missingAttachmentField, MessageBundleLoader.getMessage("requiredMessage")),
                    "*"));
            throw new UserException("Dosya Eksik, Lütfen Dosya Yükleyiniz.");
        }

        Document operatedObject = new Document(crudObject);
        ctrlService.checkRecordConverterValueType(operatedObject, activeForm);
        operatedObject = repositoryService.expandCrudObject(activeForm, operatedObject);

        for (String fieldKey : activeForm.getFieldsKeySet()) {
            MyField myField = activeForm.getField(fieldKey);
            if (myField.getCalculateOnSave()) {
                operatedObject.put(fieldKey, calcService.calculateValue(operatedObject, myField, FacesContext.getCurrentInstance()));
            }
        }

        FacesContext facesContext = FacesContext.getCurrentInstance();
        HttpServletRequest request = (HttpServletRequest) facesContext.getExternalContext().getRequest();
        String sessionId = ((HttpSession) facesContext.getExternalContext().getSession(false)).getId();
        String username = loginMB.getLoggedUserDetail().getUsername();

        OneDimPageService.PersistResult persistResult = oneDimPageService.persistOneDimensionRecord(
                operatedObject,
                activeForm,
                filterService.getTableFilterCurrent(),
                username,
                request.getRemoteAddr(),
                sessionId,
                enableHistoryOnSave,
                listFileData,
                baseService.getProperties().getUploadTable());

        Document result = persistResult.savedDocument();
        if (result != null) {
            for (String fieldKey : activeForm.getFieldsKeySet()) {
                MyField myField = activeForm.getField(fieldKey);
                if (myField.getCalculateAfterSave()) {
                    result.put(fieldKey, calcService.calculateValue(operatedObject, myField, FacesContext.getCurrentInstance()));
                }
            }
        }

        try {
            PostSaveResult postSaveResult = repositoryService.runEventPostSave(operatedObject, activeForm, crudObject);
            if (postSaveResult.getMsg() != null) {
                String msg;
                if (PostSaveResult.MSG.equals(postSaveResult.getMsg()) || "verileriniz.kaydedildi".equals(postSaveResult.getMsg())) {
                    msg = (activeForm.getName() != null && !activeForm.getName().isBlank())
                            ? MessageBundleLoader.getMessage("form.kaydedildi", activeForm.getName())
                            : MessageBundleLoader.getMessage("verileriniz.kaydedildi");
                } else {
                    msg = postSaveResult.getMsg();
                }
                dialogController.showPopupInfoWithOk(msg, MESSAGE_DIALOG);
            }
        } catch (Exception ex) {
            logger.error("error occured", ex);
            dialogController.showPopupError("Kaydetme işlemi sırasında bir hata oluştu.");
        }

        if (activeForm.getMyNotifies() != null) {
            for (MyNotifies myNotifies : activeForm.getMyNotifies().getList()) {
                myNotifies.reEnable(crudObject);
                myNotifies.reTo(crudObject);
                myNotifies.reSubject(crudObject);
                myNotifies.reContent(crudObject);
                if (myNotifies.isEnable() && myNotifies.isEmail()) {
                    mailService.sendMail(myNotifies.getSubject(), myNotifies.getContent(), myNotifies.getTo());
                }
            }
        }

        crudObject.put(STATE, "saved");
        return persistResult.recordId();
    }

    public void upload(FileUploadEvent event) {
        uploadedFile = event.getFile();

        try {
            if ("GRIDFS_DB".equals(WRITE_TO)) {
                ObjectId crudObjectId = (crudObject.get(MONGO_ID) instanceof ObjectId objectId) ? objectId : null;
                try (InputStream inputStream = uploadedFile.getInputStream()) {
                    oneDimPageService.uploadFile(
                            baseService.getProperties().getUploadTable(),
                            uploadedFile.getFileName(),
                            inputStream,
                            crudObjectId,
                            formService.getMyForm(),
                            loginController.getLoggedUserDetail().getUsername());
                }
            }
        } catch (Exception ex) {
            logger.error("error occured", ex);
            dialogController.showPopupError("Dosya yükleme işlemi sırasında bir hata oluştu.");
        }

        refreshUploadedFileList();
    }

    public void addMessage(String componentId, String summary, String message, FacesMessage.Severity severity) {
        FacesContext.getCurrentInstance().addMessage(componentId, new FacesMessage(severity, summary, message));
    }

    public void someaction(final AjaxBehaviorEvent event) {
        try {

            String fieldKey = null;

            if (event == null) {//it is when p:selectOneMenu is place inside ui:include
                fieldKey = FacesContext.getCurrentInstance().getExternalContext().getRequestParameterMap().get(FIELD_KEY);
            } else {
                fieldKey = (String) event.getComponent().getAttributes().get(FIELD_KEY);
            }

            if (fieldKey == null) {
                throw new MongoConfigurationException("fieldKey aattribute missed on ajax component");
            }

            MyField myField = formService.getMyForm().getField(fieldKey);
            String ajaxAction = myField.getAjax().getAction();

            if (ajaxAction == null) {
                return;
            }
            HttpSession httpSession = (HttpSession) FacesContext.getCurrentInstance().getExternalContext().getSession(false);

            switch (ajaxAction) {
                case "render":
                    formService.getMyForm().runAjaxRender(myField, componentMap, formService.getMyForm(), crudObject, loginController.getRoleMap(), loginController.getLoggedUserDetail(), filterService.getTableFilterCurrent());
                    break;
                case "render-ref":
                    formService.getMyForm().runAjaxRenderRef(myField, componentMap, formService.getMyForm(), crudObject, loginController.getRoleMap(), loginController.getLoggedUserDetail(), filterService.getTableFilterCurrent());
                    break;
                case "list":
                    formService.getMyForm().runAjaxList(myField, componentMap, formService.getMyForm(), crudObject, loginController.getRoleMap(), loginController.getLoggedUserDetail(), filterService.getTableFilterCurrent());
                    break;
                default:
                    break;
            }
        } catch (Exception ex) {
            logger.error("error occured", ex);
            addMessage(null, null, ex.getMessage(), FacesMessage.SEVERITY_ERROR);
        }
    }

    public String getInputText() {
        return ComponentType.inputText.name();
    }

    public String getInputNumber() {
        return ComponentType.inputNumber.name();
    }

    public String getInputPhone() {
        return ComponentType.inputPhone.name();
    }

    public String getInputFile() {
        return ComponentType.inputFile.name();
    }

    public String getInputTextarea() {
        return ComponentType.inputTextarea.name();
    }

    public String getInputMask() {
        return ComponentType.inputMask.name();
    }

    public String getInputDate() {
        return ComponentType.inputDate.name();
    }

    public String getAutoComplete() {
        return "autoComplete";
    }

    public String getSelectOneMenu() {
        return ComponentType.selectOneMenu.name();
    }

    public String getSelectManyListbox() {
        return ComponentType.selectManyListbox.name();
    }

    public String getSelectOneRadio() {
        return ComponentType.selectOneRadio.name();
    }

    public String getSelectBooleanCheckbox() {
        return ComponentType.selectBooleanCheckbox.name();
    }

    public List<Map<String, String>> getListFileData() {
        return listFileData;
    }

    public UploadedFile getUploadedFile() {
        return uploadedFile;
    }

    public void setUploadedFile(UploadedFile uploadedFile) {
        this.uploadedFile = uploadedFile;
    }

    public Map<String, MyField> getComponentMap() {
        return componentMap;
    }

}
