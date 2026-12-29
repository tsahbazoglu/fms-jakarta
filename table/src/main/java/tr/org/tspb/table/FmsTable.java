package tr.org.tspb.table;

import static tr.org.tspb.constants.ProjectConstants.*;
//
import jakarta.ws.rs.client.Client;
import jakarta.ws.rs.client.ClientBuilder;
import jakarta.ws.rs.client.Entity;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import java.text.MessageFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.lang.reflect.Type;
import java.util.Set;
//
import jakarta.annotation.PostConstruct;
import jakarta.faces.application.FacesMessage;
import jakarta.faces.context.FacesContext;
import jakarta.inject.Inject;
import jakarta.mail.MessagingException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
//
import com.google.gson.Gson;
import com.mongodb.BasicDBObject;
import com.mongodb.MongoWriteException;
import com.mongodb.client.model.Filters;
import com.google.gson.reflect.TypeToken;

import java.io.InputStream;

import org.bson.Document;
import org.bson.types.ObjectId;
import org.primefaces.event.FileUploadEvent;
import org.primefaces.model.file.UploadedFile;
import org.bson.conversions.Bson;
//
import tr.org.tspb.common.qualifier.MyCtrlServiceQualifier;
import tr.org.tspb.datamodel.dao.ChildFilter;
import tr.org.tspb.datamodel.dao.MyBaseRecord;
import tr.org.tspb.datamodel.dao.TagEvent;
import tr.org.tspb.constants.exceptions.MongoOrmFailedException;
import tr.org.tspb.datamodel.pojo.PreSaveResult;
import tr.org.tspb.factory.qualifier.OgmCreatorQualifier;
import tr.org.tspb.service.CtrlService;
import tr.org.tspb.factory.cp.OgmCreatorIntr;
import tr.org.tspb.datamodel.pojo.PostSaveResult;
import tr.org.tspb.service.CalcService;
import tr.org.tspb.util.tools.MongoDbVersion;
import tr.org.tspb.constants.exceptions.NullNotExpectedException;
import tr.org.tspb.common.services.LoginController;
import tr.org.tspb.util.crypt.RandomString;
import tr.org.tspb.common.services.MailService;
import tr.org.tspb.service.OneDimPageService;
import tr.org.tspb.service.RepositoryService;
import tr.org.tspb.service.TableModifyService;
import tr.org.tspb.constants.exceptions.FormConfigException;
import tr.org.tspb.constants.exceptions.MongoOrmFailedException;
import tr.org.tspb.constants.exceptions.UserException;
import tr.org.tspb.converter.props.MessageBundleLoader;
import tr.org.tspb.datamodel.dao.MyField;
import tr.org.tspb.datamodel.dao.FmsForm;
import tr.org.tspb.datamodel.dao.FmsFieldItems;
import tr.org.tspb.datamodel.dao.MyMap;
import tr.org.tspb.datamodel.dao.MyNotifies;
import tr.org.tspb.datamodel.dp.nullobj.PlainRecordData;
import tr.org.tspb.datamodel.pojo.UserDetail;

/**
 *
 * @author Telman Şahbazoğlu
 */
public abstract class FmsTable extends FmsTableView {

    @Inject
    MailService mailService;

    @Inject
    RepositoryService repositoryService;

    @Inject
    @MyCtrlServiceQualifier
    CtrlService ctrlService;

    @Inject
    @OgmCreatorQualifier
    private OgmCreatorIntr ogmCreator;

    @Inject
    protected CalcService calcService;

    @Inject
    protected OneDimPageService oneDimPageService;

    @Inject
    protected TableModifyService tableModifyService;

    protected MyMap crudObject;

    private Map<String, MyField> componentMap = new HashMap();
    private Map<String, MyField> componentMapChilds = new HashMap();

    private String crudObjectTextViewer;
    private String imz64;
    private UploadedFile uploadedFile;

    // mapRequired
    protected Map mapRequired = new HashMap();

    private final static String WRITE_TO = "GRIDFS_DB";
    private List<Map<String, String>> myImzas;

    private int fileLimit = 1;
    private String mongoUploadFileType = "/(\\.|\\/)(pdf)$/";
    private String invalidFileMessage = "Geçersiz Dosya Tipi (Sadece PDF dosyalar eklenebilir) : ";
    protected String toBeDeletedFileID;
    private boolean enableHistoryOnSave = true;
    private String headerTitle;
    protected List<Map<String, String>> listFileData = new ArrayList<>();
    protected List<Map<String, String>> fileListAll = new ArrayList<>();
    private List versionHistory = new ArrayList<>();
    private List historyColumnModel = new ArrayList();
    protected String currentProcessingField;

    public static final String WV_BULK_COPY = "wv-bulk-copy";
    public static final String CRUD_OPERATION_DIALOG2 = "crudOperationDialog2";
    public static final String DLG_CRUD_JSON = "wv-dlg-crud-json";

    Gson gsonConverter = new Gson();
    Type gsonType = new TypeToken<List<String>>() {
    }.getType();

    @PostConstruct
    public void init() {
        crudObject = ogmCreator.getCrudObject();
    }

    public Map<String, MyField> getComponentMap() {
        return Collections.unmodifiableMap(componentMap);
    }

    public void addComponent(String key, MyField myField) {
        this.componentMap.put(key, myField);
    }

    public void addComponentChild(String key, MyField myField) {
        this.componentMapChilds.put(key, myField);
    }

    public void setComponentMap(Map<String, MyField> componentMap) {
        this.componentMap = componentMap;
    }

    public String getInvalidFileMessage() {
        return invalidFileMessage;
    }

    public void setInvalidFileMessage(String invalidFileMessage) {
        this.invalidFileMessage = invalidFileMessage;
    }

    /**
     * @return the mongoUploadFileType
     */
    public String getMongoUploadFileType() {
        return mongoUploadFileType;
    }

    /**
     * @param mongoUploadFileType the mongoUploadFileType to set
     */
    public void setMongoUploadFileType(String mongoUploadFileType) {
        this.mongoUploadFileType = mongoUploadFileType;
    }

    public int getFileLimit() {
        return fileLimit;
    }

    public void setFileLimit(int fileLimit) {
        this.fileLimit = fileLimit;
    }

    public List<Map<String, String>> getMyEimzas() {
        return Collections.unmodifiableList(myImzas);
    }

    public String getCrudObjectTextViewer() {
        return crudObjectTextViewer;
    }

    public String getImz64() {
        return imz64;
    }

    public void setImz64(String imz64) {
        this.imz64 = imz64;
    }

    public UploadedFile getUploadedFile() {
        return uploadedFile;
    }

    public void setUploadedFile(UploadedFile uploadedFile) {
        this.uploadedFile = uploadedFile;
    }

    public void upload(FileUploadEvent event) {
        uploadedFile = event.getFile();

        try {
            if ("GRIDFS_DB".equals(WRITE_TO)) {
                ObjectId crudObjectId = (crudObject.get("_id") instanceof ObjectId oid) ? oid : null;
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

    public String getToBeDeletedFileID() {
        return toBeDeletedFileID;
    }

    public void setToBeDeletedFileID(String toBeDeletedFileID) {
        this.toBeDeletedFileID = toBeDeletedFileID;
    }

    public String deleteFile() {
        deleteFile(toBeDeletedFileID);
        return null;
    }

    public String deleteFile(String objectId) {
        if (formService.getMyForm().getMyActions().isDelete()) {
            oneDimPageService.deleteFile(baseService.getProperties().getUploadTable(), objectId);
            refreshUploadedFileList();
        }
        return null;
    }

    public void refreshUploadedFileList() {
        Object idValue = this.crudObject.get(MONGO_ID);
        logger.info("refreshUploadedFileList for  : " + idValue);

        ObjectId objectId = null;

        if (idValue instanceof ObjectId id) {
            objectId = id;
        } else if (idValue instanceof MyBaseRecord record) {
            objectId = record.getObjectId();
        }

        if (objectId == null) {
            listFileData = new ArrayList<>();
        } else {
            logger.info("get file list for record : " + objectId);
            listFileData = repositoryService.findGridFsFileList(objectId);
        }
        refreshUploadedFileListAll();
    }

    public void refreshUploadedFileListAll() {
        FmsForm currentForm = formService.getMyForm();
        if (currentForm == null || !currentForm.isHasAttachedFiles()) {
            this.fileListAll = new ArrayList<>();
            return;
        }
        this.fileListAll = repositoryService.findGridFsFileList(currentForm);
    }

    public void resetMyObject() {
        this.crudObject = ogmCreator.getCrudObject();
    }

    public MyMap getMyObject() {
        return crudObject;
    }

    public void setMyObject(MyMap myObject) {
        this.crudObject = myObject;
    }

    public boolean isEnableHistoryOnSave() {
        return enableHistoryOnSave;
    }

    public void setEnableHistoryOnSave(boolean enableHistoryOnSave) {
        this.enableHistoryOnSave = enableHistoryOnSave;
    }

    public String prepareQuery(MyMap crudObject) {
        return null;
    }

    public List<Map<String, String>> getFileData() {
        return Collections.unmodifiableList(listFileData);
    }

    public List<Map<String, String>> getListFileData() {
        return listFileData;
    }

    public List<Map<String, String>> getFileListAll() {
        return Collections.unmodifiableList(fileListAll);
    }

    public ObjectId saveObjectFromPaymentService(Document operatedObject, String username, FmsForm myForm, String ip) throws Exception {
        if (!"payment-service-user".equals(username)) {
            throw new RuntimeException("Upsss ...");
        }
        return saveOneDimensionObject(operatedObject, username, myForm, ip, "payment-service-no-session");
    }

    public ObjectId saveOneDimensionObject(Document operatedObject, String username, FmsForm myForm, String ip, String sessionId) throws MessagingException, NullNotExpectedException, FormConfigException, MongoOrmFailedException, UserException {

        FmsForm inode = (FmsForm) operatedObject.get(INODE);
        operatedObject.remove(INODE);//just to sutisfy the icefaces
        if (inode == null) {
            inode = myForm;
        }

        ctrlService.checkRecordConverterValueType(operatedObject, myForm);

        if (myForm.isHasAttachedFiles() && (listFileData == null || listFileData.isEmpty())) {
            for (MyField field : myForm.getFields().values()) {
                if (field.isRequired() && getInputFile().equals(field.getComponentType())) {
                    FacesMessage facesMessageRequired = new FacesMessage(//
                            FacesMessage.SEVERITY_ERROR, //
                            MessageFormat.format("[{0}] {1}", field.getShortName(), MessageBundleLoader.getMessage("requiredMessage")),//
                            "*");
                    FacesContext.getCurrentInstance().addMessage(null, facesMessageRequired);
                    throw new UserException("<br/><br/> Dosya Eksik");
                }
            }
        }

        operatedObject = repositoryService.expandCrudObject(myForm, operatedObject);

        operatedObject.put(OPERATOR_LDAP_UID, username);
        operatedObject.put(FORMS, myForm.getForm());

        if (myForm.getFindAndSaveFilter() != null) {
            operatedObject.putAll(myForm.getFindAndSaveFilter());
        }

        Document uysAdditionalMetaData = (Document) operatedObject.get(ADMIN_METADATA);
        if (uysAdditionalMetaData == null) {
            uysAdditionalMetaData = new Document();
            operatedObject.put(ADMIN_METADATA, uysAdditionalMetaData);
            uysAdditionalMetaData.put(CREATE_USER, username);
            uysAdditionalMetaData.put(CREATE_DATE, new Date());
            uysAdditionalMetaData.put(CREATE_SESSIONID, sessionId);
        } else {
            uysAdditionalMetaData.put(UPDATE_DATE, new Date());
            uysAdditionalMetaData.put(UPDATE_USER, username);
        }

        for (MyField myField : inode.getAutosetFields()) {
            currentProcessingField = myField.getKey();
            Object value = operatedObject.get(myField.getKey());
            if (value == null) {
                operatedObject.put(myField.getKey(), filterService.getTableFilterCurrent().get(myField.getKey()));
            }
        }

        for (String fieldKey : operatedObject.keySet()) {
            currentProcessingField = fieldKey;
            MyField fieldStriucture = myForm.getField(fieldKey);
            if (fieldStriucture == null) {
                continue;
            }
            Object fieldValue = operatedObject.get(fieldKey);
            Object defaultValue = fieldStriucture.getDefaultValue();
            if (defaultValue != null && (fieldValue == null || "".equals(fieldValue))) {
                operatedObject.put(fieldKey, defaultValue);
            }
        }

        for (String fieldKey : myForm.getFieldsKeySet()) {
            currentProcessingField = fieldKey;
            MyField myField = myForm.getField(fieldKey);
            if (myField.getCalculateOnSave()) {
                operatedObject.put(fieldKey, calcService.calculateValue(operatedObject, myField, FacesContext.getCurrentInstance()));
            }
        }
        currentProcessingField = null;

        for (String key : new ArrayList<>(operatedObject.keySet())) {
            if (operatedObject.get(key) instanceof Object[] multiValues) {
                List<String> list = new ArrayList<>(multiValues.length);
                for (Object obj : multiValues) {
                    list.add(obj.toString());
                }
                operatedObject.put(key, list);
            }
        }

        OneDimPageService.PersistResult persistResult = oneDimPageService.persistOneDimensionRecord(
                operatedObject,
                myForm,
                filterService.getTableFilterCurrent(),
                username,
                ip,
                sessionId,
                enableHistoryOnSave,
                listFileData,
                baseService.getProperties().getUploadTable());

        Document result = persistResult.savedDocument();
        if (result != null) {
            for (String fieldKey : myForm.getFieldsKeySet()) {
                currentProcessingField = fieldKey;
                MyField myField = myForm.getField(fieldKey);
                if (myField.getCalculateAfterSave()) {
                    result.put(fieldKey, calcService.calculateValue(operatedObject, myField, FacesContext.getCurrentInstance()));
                }
            }
        }
        currentProcessingField = null;

        try {
            PostSaveResult postSaveResult = repositoryService.runEventPostSave(operatedObject, myForm, null);
            if (postSaveResult.getMsg() != null) {
                String msg;
                if (PostSaveResult.MSG.equals(postSaveResult.getMsg()) || "verileriniz.kaydedildi".equals(postSaveResult.getMsg())) {
                    FmsForm form = myForm != null ? myForm : inode;
                    msg = (form != null && form.getName() != null && !form.getName().isBlank())
                            ? MessageBundleLoader.getMessage("form.kaydedildi", form.getName())
                            : MessageBundleLoader.getMessage("verileriniz.kaydedildi");
                } else {
                    msg = postSaveResult.getMsg();
                }
                dialogController.showPopupInfoWithOk(msg, MESSAGE_DIALOG);
            }
        } catch (Exception ex) {
            logger.error("error occured", ex);
            String errorMsg = MessageBundleLoader.getMessage("kayit.sonrasi.tetikleyici.calistiriliyor.iken.bir.hata.olustu");
//            dialogController.showPopupError(errorMsg);
            FacesContext.getCurrentInstance().addMessage(null, new FacesMessage(FacesMessage.SEVERITY_FATAL, MessageBundleLoader.getMessage("hata"), errorMsg));
        }

        if (formService.getMyForm().getMyNotifies() != null) {
            for (MyNotifies myNotifies : formService.getMyForm().getMyNotifies().getList()) {
                myNotifies.reEnable(crudObject);
                myNotifies.reTo(crudObject);
                myNotifies.reSubject(crudObject);
                myNotifies.reContent(crudObject);
                if (myNotifies.isEnable() && myNotifies.isEmail()) {
                    mailService.sendMail(myNotifies.getSubject(), myNotifies.getContent(), myNotifies.getTo());
                }
            }
        }

        return (ObjectId) result.get(MONGO_ID);
    }

    public String deleteObject(LoginController loginMB, FmsForm myForm, MyMap crudObject) throws Exception {
        ObjectId objectID = (ObjectId) crudObject.get(MONGO_ID);
        if (objectID != null) {
            Document toBeDeleted = repositoryService.expandCrudObject(myForm, new Document(crudObject));
            tableModifyService.deleteTableRecord(
                    myForm,
                    objectID,
                    toBeDeleted,
                    loginController.getRolesAsList(),
                    crudObject.get("member"),
                    crudObject.get("period"));

            for (Map entry : listFileData) {
                deleteFile(entry.get("fileID").toString());
            }

            crudObject = ogmCreator.getCrudObject();
        }
        dialogController.hidePopup(CRUD_OPERATION_DIALOG2);

        return null;
    }

    public String copyObject(FmsForm myForm, LoginController loginMB, MyMap crudObject) throws Exception {

        Document operatedObject = new Document(crudObject);

        operatedObject.remove(MONGO_ID);

        if (!(loginController.isUserInRole(formService.getMyForm().getMyProject().getAdminRole()) //
                || crudObject.get(formService.getMyForm().getLoginFkField()) == null || loginMB.getLoggedUserDetail().getDbo().getObjectId().equals(operatedObject.get(formService.getMyForm().getLoginFkField())))) {
            throw new Exception(tr.org.tspb.converter.props.MessageBundleLoader.getMessage("sisteme.girs.yapan.kullanici.yalnizca"));
        }

        FacesContext facesContext = FacesContext.getCurrentInstance();
        HttpServletRequest request = (HttpServletRequest) facesContext.getExternalContext().getRequest();
        String sessionId = ((HttpSession) facesContext.getExternalContext().getSession(false)).getId();

        saveOneDimensionObject(operatedObject, loginMB.getLoggedUserDetail().getUsername(), formService.getMyForm(), request.getRemoteAddr(), sessionId);

        crudObject.put(STATE, "saved");
        return null;
    }

    public ObjectId saveObject(FmsForm myForm, LoginController loginMB, MyMap crudObject) throws UserException, MessagingException, NullNotExpectedException, FormConfigException, MongoOrmFailedException {

        Object loginFkFieldValue = crudObject.get(formService.getMyForm().getLoginFkField());

        if (loginFkFieldValue instanceof MyBaseRecord) {
            loginFkFieldValue = ((MyBaseRecord) loginFkFieldValue).getObjectId();
        }

        boolean ok = loginController.isUserInRole(formService.getMyForm().getMyProject().getAdminRole());

        ok = ok || loginController.getLoggedUserDetail().getDbo().getObjectId().equals(loginFkFieldValue);

        if (!ok) {
            for (UserDetail.EimzaPersonel ep : loginController.getLoggedUserDetail().getEimzaPersonels()) {
                if (ep.getDelegatingMember() != null && ep.getDelegatingMember().equals(loginFkFieldValue)) {
                    ok = true;
                    break;
                }
            }
        }

        if (!ok) {
            throw new UserException(tr.org.tspb.converter.props.MessageBundleLoader.getMessage("sisteme.girs.yapan.kullanici.yalnizca"));
        }

        Document operatedObject = new Document(crudObject);

        FacesContext facesContext = FacesContext.getCurrentInstance();
        HttpServletRequest request = (HttpServletRequest) facesContext.getExternalContext().getRequest();
        String sessionId = ((HttpSession) facesContext.getExternalContext().getSession(false)).getId();

        ObjectId returnID = saveOneDimensionObject(operatedObject, loginMB.getLoggedUserDetail().getUsername(), formService.getMyForm(), request.getRemoteAddr(), sessionId);
        crudObject.put(STATE, "saved");

        return returnID;
    }

    public String getHeaderTitle() {
        return headerTitle;
    }

    public void setHeaderTitle(String headerTitle) {
        this.headerTitle = headerTitle;
    }

    public List getVersionHistory() {
        return Collections.unmodifiableList(versionHistory);
    }

    public List getHistoryColumnModel() {
        return Collections.unmodifiableList(historyColumnModel);
    }

    public MyMap prepareCrudObject(Map rowData) {

        MyMap crudObject = ogmCreator.getCrudObject();

        crudObject.clear();

        if (Boolean.TRUE.equals(rowData.get(CALCULATE))) {
            return null;
        }

        crudObject.putAll(rowData);

        for (String key : (Set<String>) rowData.keySet()) {
            currentProcessingField = key;
            MyField myField = formService.getMyForm().getField(key);

            if (myField != null && myField.isAutoComplete()) {
                FmsFieldItems myItems = myField.getItemsAsMyItems();
                Document doc = tableModifyService.findAutoCompleteDocument(myItems, rowData.get(key));
                crudObject.put(key, PlainRecordData.getPlainRecord(doc, myItems));
            }
        }
        currentProcessingField = null;

        if (formService.getMyForm().getVersionCollection() != null) {

            ObjectId objectId = null;

            if (crudObject.get(MONGO_ID) instanceof ObjectId) {
                objectId = (ObjectId) crudObject.get(MONGO_ID);
            } else if (crudObject.get(MONGO_ID) instanceof MyBaseRecord) {
                objectId = ((MyBaseRecord) crudObject.get(MONGO_ID)).getObjectId();
            }

            Map<String, List> map = oneDimPageService.fetchVersionHistory(formService.getMyForm(), objectId);

            historyColumnModel = map.get(COLUMN_LIST);
            versionHistory = map.get(ROW_LIST);
        }
        return crudObject;
    }

    public void resetHistory() {
        historyColumnModel = new ArrayList();
        versionHistory = new ArrayList();
    }

    public Map<String, MyField> getComponentMapChilds() {
        return componentMapChilds;
    }

    public String getCurrentProcessingField() {
        return currentProcessingField;
    }

    public void setCurrentProcessingField(String currentProcessingField) {
        this.currentProcessingField = currentProcessingField;
    }


}
