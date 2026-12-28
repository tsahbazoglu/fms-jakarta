package tr.org.tspb.service;

import static tr.org.tspb.constants.ProjectConstants.*;
//
import jakarta.faces.application.FacesMessage;
import jakarta.faces.context.FacesContext;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import java.io.Serializable;
import java.lang.reflect.Method;
import java.lang.reflect.Type;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.text.MessageFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TimeZone;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
//
import jakarta.faces.model.SelectItem;
import jakarta.inject.Inject;
import jakarta.ws.rs.client.Client;
import jakarta.ws.rs.client.ClientBuilder;
import jakarta.ws.rs.client.Entity;
//
import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import com.mongodb.BasicDBObject;
import com.mongodb.client.gridfs.GridFSBucket;
import com.mongodb.client.gridfs.model.GridFSFile;
import com.mongodb.client.model.Filters;
import com.mongodb.client.model.UpdateOptions;
import org.bson.Document;
import org.bson.conversions.Bson;
import org.bson.types.ObjectId;
import org.primefaces.model.DualListModel;
//
import tr.org.tspb.constants.ProjectConstants;
import tr.org.tspb.util.service.DlgCtrl;
import tr.org.tspb.util.tools.DocumentRecursive;
import tr.org.tspb.util.stereotype.MyServices;
import tr.org.tspb.common.qualifier.MyCtrlServiceQualifier;
import tr.org.tspb.common.qualifier.MyLoginQualifier;
import tr.org.tspb.common.services.AppScopeSrvCtrl;
import tr.org.tspb.common.services.BaseService;
import tr.org.tspb.common.services.LoginController;
import tr.org.tspb.converter.base.SelectOneObjectIdConverter;
import tr.org.tspb.converter.props.MessageBundleLoader;
import tr.org.tspb.datamodel.dao.MyActions;
import tr.org.tspb.datamodel.dao.MyField;
import tr.org.tspb.datamodel.dao.MyFile;
import tr.org.tspb.datamodel.dao.FmsForm;
import tr.org.tspb.datamodel.dao.MyMap;
import tr.org.tspb.datamodel.dao.MyProject;
import tr.org.tspb.datamodel.dao.TagActionsAction;
import tr.org.tspb.datamodel.dao.TagEvent;
import tr.org.tspb.datamodel.custom.TuikData;
import tr.org.tspb.datamodel.gui.FormItem;
import tr.org.tspb.datamodel.gui.ModuleItem;
import tr.org.tspb.constants.exceptions.FormConfigException;
import tr.org.tspb.constants.exceptions.MongoOrmFailedException;
import tr.org.tspb.constants.exceptions.NullNotExpectedException;
import tr.org.tspb.constants.exceptions.UserException;
import tr.org.tspb.factory.cp.OgmCreatorIntr;
import tr.org.tspb.factory.qualifier.OgmCreatorQualifier;
import tr.org.tspb.datamodel.pojo.ComponentType;
import tr.org.tspb.datamodel.pojo.DatabaseUser;
import tr.org.tspb.datamodel.pojo.PostSaveResult;
import tr.org.tspb.datamodel.pojo.PreSaveResult;
import tr.org.tspb.datamodel.pojo.UserDetail;
import tr.org.tspb.datamodel.tags.FmsCheck;
import tr.org.tspb.util.qualifier.KeepOpenQualifier;
import tr.org.tspb.util.tools.MongoDbUtilIntr;
import tr.org.tspb.datamodel.uys.freedesign.MyLicense;
import tr.org.tspb.datamodel.uys.freedesign.MyRecord;

/**
 *
 * @author Telman Şahbazoğlu
 */
@MyServices
public class RepositoryService implements Serializable {

    @Inject
    @MyLoginQualifier
    LoginController loginController;

    @Inject
    @KeepOpenQualifier
    private MongoDbUtilIntr mongoDbUtil;

    @Inject
    private AppScopeSrvCtrl appScopeSrvCtrl;

    @Inject
    @OgmCreatorQualifier
    private OgmCreatorIntr ogmCreator;

    @Inject
    private FilterService filterService;

    @Inject
    private BaseService baseService;

    @Inject
    @MyCtrlServiceQualifier
    private CtrlService ctrlService;

    @Inject
    protected FormService formService;

    @Inject
    protected DlgCtrl dialogController;

    private static final long FORM_LARGE_CACHE_TTL_MS = 60_000L;
    private final Map<String, CachedFormLarge> cacheMyFormLarge = new HashMap<>();

    private record CachedFormLarge(FmsForm form, long expiresAt) {
    }

    private static final Pattern FMS_CRUD_PATTERN = ProjectConstants.pattern_fms_crud;

    Gson gsonConverter = new Gson();
    Type gsonType = new TypeToken<List<String>>() {
    }.getType();

    public RepositoryService() {
    }

    public Document expandCrudObject(FmsForm fmsForm, Document operatedObject) {

        operatedObject.remove(STATE);//is used later to dect saveable object on logout
        operatedObject.remove("rowSelected");//just to sutisfy the icefaces
        /*
         * Note that by default, the "dot" matches all characters except line
         * break characters. So the .* in the above example will only match to
         * the end of a line.
         *
         * Note that \s matches any whitespace, including line breaks.
         *
         * If line breaks are not significant, then in many types of expression
         * you will need to use the Pattern.DOTALL flag to denote that the dot
         * can match literally any character, including line break characters.
         * As mentioned, \s will match line breaks, so may be more useful in
         * some situations.
         *
         * Without the MULTILINE flag, the ^ and $ now match against the
         * beginning and end of the expression but nothing else.
         *
         *
         */

        Pattern pattern = Pattern.
                compile("(\\{|\\[).*(\\}|\\])", Pattern.DOTALL);

        for (String key : operatedObject.keySet()) {
            //FIXME Provide Converter

            Object object = operatedObject.get(key);

            if (object instanceof String //
                    && !((String) object).startsWith("function")//
                    && pattern.matcher((CharSequence) object).
                    matches()) {

                if (object.toString().
                        startsWith("[")) {
                    List<String> list = gsonConverter.
                            fromJson(object.toString(), gsonType);
                    operatedObject.put(key, list);
                } else {
                    operatedObject.put(key, Document.parse(object.toString()));
                }

            }

            if (object instanceof DualListModel) {
                operatedObject.put(key, ((DualListModel) object).getTarget());
            }

            if (ComponentType.chips.name().
                    equals(fmsForm.getField(key) == null ? null : fmsForm.
                            getField(key).
                            getComponentType())) {
                List<SelectItem> list = (List<SelectItem>) object;
                List<ObjectId> targetList = new ArrayList<>();
                if (list != null) {
                    for (SelectItem selectItem : list) {
                        targetList.add((ObjectId) selectItem.getValue());
                    }
                }
                operatedObject.put(key, targetList);
            }
        }

        return operatedObject;
    }


    public PostSaveResult runEventPostSaveByGivenTagEvent(String projectKey, String apiToken, String uri, Document operatedObject)
            throws MongoOrmFailedException {

        String memberIdAsStr = operatedObject.getObjectId("member").toHexString();
        String periodIdAsStr = operatedObject.getObjectId("period").toHexString();
        String tableName = operatedObject.getString("table");

        Map<String, Object> requestPayload = new HashMap<>();
        requestPayload.put("member", memberIdAsStr);
        requestPayload.put("period", periodIdAsStr);
        requestPayload.put("table", tableName);

        String TARGET_URL = "http://localhost:8080" + uri;

        // 2. Instantiate the native Jakarta REST client worker engine
        try (Client client = ClientBuilder.newClient()) {
            // 3. Dispatch the HTTP POST execution payload over the wire
            Response response = client.target(TARGET_URL)
                    .request(MediaType.APPLICATION_JSON)
                    .header("X-API-KEY", apiToken).header("X-API-PROJECT", projectKey)
                    .post(Entity.entity(requestPayload, MediaType.APPLICATION_JSON));
            // 4. Validate output response signals cleanly
            if (response.getStatus() == Response.Status.OK.getStatusCode()) {
                String jsonResponse = response.readEntity(String.class);
                System.out.println("Success response signature received from service: " + jsonResponse);
            } else {
                System.err.println("Failed to execute. HTTP Status Code: " + response.getStatus());
                System.err.println("Error output detail: " + response.readEntity(String.class));
            }
            response.close();
        } catch (Exception e) {
            e.printStackTrace();
        }

        return PostSaveResult.getNullSingleton();
    }


    public PostSaveResult runEventPostSave(Document operatedObject,
                                           FmsForm myForm, MyMap crudObject) throws MongoOrmFailedException {

        TagEvent tagEvent = myForm.getEventPostSave();

        if (tagEvent != null) {

            switch (tagEvent.getType()) {
                case application:
                    Map calculateAreaSearchMap = new HashMap();
                    Document cacheQueryMap = tagEvent.getCacheQuery();
                    for (String key : cacheQueryMap.keySet()) {
                        calculateAreaSearchMap.put(key, crudObject.get(key));
                    }
                    calculateAreaSearchMap.put(FORM_DB, tagEvent.getDb());
                    calculateAreaSearchMap.put(COLLECTION, tagEvent.getTable());
                    appScopeSrvCtrl.removeApplicationSearchResults(
                            calculateAreaSearchMap);
                    break;
                case showWarnErrPopup:
                    return new PostSaveResult(true, tagEvent.getMsg(),
                            PostSaveResult.MessageGuiType.facesMessage, null);
                case externalApi:
                    Map<String, Object> requestPayload = new HashMap<>();

                    if (operatedObject.getObjectId("member") != null) {
                        String memberIdAsStr = operatedObject.getObjectId("member").toHexString();
                        requestPayload.put("member", memberIdAsStr);
                    }

                    if (operatedObject.getObjectId("period") != null) {
                        String periodIdAsStr = operatedObject.getObjectId("period").toHexString();
                        requestPayload.put("period", periodIdAsStr);
                    }

                    requestPayload.put("table", myForm.getTable());

                    tagEvent.getUriParameters().forEach(uriParameter -> {
                        String value = uriParameter.value();
                        Matcher matcher = FMS_CRUD_PATTERN.matcher(value);
                        if (matcher.find()) {
                            Object operatedObjectValue = operatedObject.get(matcher.group(1));
                            if (operatedObjectValue != null) {
                                value = operatedObjectValue.toString();
                            }
                        }
                        requestPayload.put(uriParameter.key(), value);
                    });

                    String TARGET_URL = "http://localhost:8080" + tagEvent.getUri();

                    // 2. Instantiate the native Jakarta REST client worker engine
                    try (Client client = ClientBuilder.newClient()) {
                        // 3. Dispatch the HTTP POST execution payload over the wire
                        Response response = client.target(TARGET_URL)
                                .request(MediaType.APPLICATION_JSON)
                                .header("X-API-KEY", myForm.getMyProject().getApiToken()).header("X-API-PROJECT", myForm.getMyProject().getKey())
                                .post(Entity.entity(requestPayload, MediaType.APPLICATION_JSON));
                        // 4. Validate output response signals cleanly
                        if (response.getStatus() == Response.Status.OK.getStatusCode()) {
                            String jsonResponse = response.readEntity(String.class);
                            System.out.println("Success response signature received from service: " + jsonResponse);
                        } else {
                            System.err.println("Failed to execute. HTTP Status Code: " + response.getStatus());
                            System.err.println("Error output detail: " + response.readEntity(String.class));
                        }
                        response.close();
                    } catch (Exception e) {
                        e.printStackTrace();
                    }
                    break;
                default:
                    Document result = mongoDbUtil.trigger(operatedObject,
                            tagEvent, loginController.getRolesAsList());
                    return new PostSaveResult(true, result.get("facesMessage",
                            String.class),
                            PostSaveResult.MessageGuiType.facesMessage, null);
            }
        }
        return PostSaveResult.getNullSingleton();
    }


    public boolean runEventPreSaveV1(Map query, MyMap crud) throws UserException, MongoOrmFailedException {

        FmsForm fmsForm = formService.getMyForm();

        if (fmsForm.getEventPreSave() == null) {
            return false;
        }

        TagEvent tagEventPreSave = fmsForm.getEventPreSave();
        TagEvent.TagEventType type = tagEventPreSave.getType();

        Object result = null;
        if (type == null || type == TagEvent.TagEventType.nothing) {
            String eventPreSaveDB = fmsForm.getEventPreSave().getDb();
            if (eventPreSaveDB == null) {
                dialogController.showPopupInfoWithOk("""
                                             <ul>
                                             <li>
                                             <font color='red'>Kaydetme İşlemi Gerçekleştirilemedi.</font>
                                             </li> 
                                             <li>Konfigürasyon Hatası : db tanımlı değil.</li>
                                             </ul>                        
                        """, MESSAGE_DIALOG);
                return true;
            }
            Document myCrudObject = new Document(crud);
            myCrudObject.remove(INODE);// we remove it bacuase of MyForm class cannot be serialized for mongo.doEval
            String code = fmsForm.getEventPreSave().getJsFunction();
            Document commandResult = mongoDbUtil.runCommand(eventPreSaveDB, code, query, myCrudObject);
            result = commandResult.get(RETVAL);
        } else {
            switch (type) {
                case externalApi -> {
                    PreSaveResult preSaveResult = this.runEventPreSaveByGivenTagEvent(
                            fmsForm.getMyProject().getKey(),
                            fmsForm.getMyProject().getApiToken(),
                            tagEventPreSave,
                            new Document(crud));

                    if (!preSaveResult.isProceed()) {
                        String msg = preSaveResult.getMsg();
                        if (msg == null || msg.isBlank()) {
                            msg = MessageBundleLoader.getMessage("kayit.islemi.gerceklestirilemedi");
                        }
                        result = new Document()
                                .append("popupMessage", msg)
                                .append("proceed", false)
                                .append("severity", "error");
                    } else if (!preSaveResult.isResult() || (preSaveResult.getMsg() != null && !preSaveResult.getMsg().isBlank() && !"VALIDATION_PASSED".equalsIgnoreCase(preSaveResult.getMsg()))) {
                        String msg = preSaveResult.getMsg();
                        if (msg == null || msg.isBlank() || "VALIDATION_PASSED".equalsIgnoreCase(msg)) {
                            msg = MessageBundleLoader.getMessage("kayit.oncesi.kontrol.basarisiz");
                        }
                        result = new Document()
                                .append("popupMessage", msg)
                                .append("proceed", true)
                                .append("severity", "warn");
                    }
                }
            }
        }

        if (Boolean.TRUE.equals(result)) {
            //FIXME messagebundle
            dialogController.showPopupInfoWithOk("<ul>" + "<li><font color='red'>Kaydetme İşlemi Gerçekleştirilemedi.</font></li>" + "<li>\"Birlik Temsilcisi\" yalnız bir defa seçilebilmektedir. <br/>Daha önce seçim yaptınız.</li>" + "</ul>", MESSAGE_DIALOG);
            return true;
        }

        if (result instanceof Document resultJSON) {
            Object proceedObj = resultJSON.get("proceed");
            boolean canProceed = false;
            if (proceedObj != null) {
                canProceed = (proceedObj instanceof Boolean b) ? b : Boolean.parseBoolean(proceedObj.toString());
            }

            if ("facesMessage".equals(resultJSON.get("gui"))) {
                Object facesMsgObj = resultJSON.get("facesMessage");
                if (facesMsgObj == null) {
                    facesMsgObj = resultJSON.get("msg");
                }
                if (facesMsgObj == null) {
                    facesMsgObj = resultJSON.get("message");
                }
                if (facesMsgObj == null) {
                    facesMsgObj = resultJSON.get("error");
                }
                if (facesMsgObj == null) {
                    facesMsgObj = resultJSON.get("errorMessage");
                }
                String mssssage = (facesMsgObj != null && !facesMsgObj.toString().isBlank())
                        ? facesMsgObj.toString()
                        : MessageBundleLoader.getMessage("kayit.islemi.gerceklestirilemedi");
                FacesMessage.Severity severity = FacesMessage.SEVERITY_ERROR;
                if (resultJSON.get("facesMessageSeverity") != null) {
                    switch (resultJSON.get("facesMessageSeverity").toString().toLowerCase()) {
                        case "error":
                            severity = FacesMessage.SEVERITY_ERROR;
                            break;
                        case "info":
                            severity = FacesMessage.SEVERITY_INFO;
                            break;
                        case "warn":
                        case "warning":
                            severity = FacesMessage.SEVERITY_WARN;
                            break;
                        default:
                            severity = FacesMessage.SEVERITY_ERROR;
                            break;
                    }
                }
                FacesContext.getCurrentInstance().addMessage(null, new FacesMessage(severity, mssssage, "*"));
                return !canProceed;
            } else {
                Object popupMsgObj = resultJSON.get("popupMessage");
                if (popupMsgObj == null) {
                    popupMsgObj = resultJSON.get("msg");
                }
                if (popupMsgObj == null) {
                    popupMsgObj = resultJSON.get("message");
                }
                if (popupMsgObj == null) {
                    popupMsgObj = resultJSON.get("error");
                }
                if (popupMsgObj == null) {
                    popupMsgObj = resultJSON.get("errorMessage");
                }

                String userMessage;
                if (popupMsgObj != null && !popupMsgObj.toString().isBlank()) {
                    userMessage = popupMsgObj.toString();
                } else {
                    userMessage = MessageBundleLoader.getMessage("kayit.islemi.gerceklestirilemedi");
                }

                if (!canProceed) {
                    String severityStr = resultJSON.getString("severity");
                    if (severityStr == null) {
                        severityStr = resultJSON.getString("popupMessageSeverity");
                    }
                    if ("warn".equalsIgnoreCase(severityStr) || "warning".equalsIgnoreCase(severityStr)) {
                        dialogController.showPopupWarning(userMessage, MESSAGE_DIALOG);
                    } else if ("info".equalsIgnoreCase(severityStr)) {
                        dialogController.showPopupInfoWithOk(userMessage, MESSAGE_DIALOG);
                    } else {
                        dialogController.showPopupError(userMessage);
                    }
                    return true;
                } else {
                    return false;
                }
            }
        }

        return false;
    }

    public PreSaveResult runEventPreSaveV2(Map query, FmsForm myForm,
                                           MyMap crudObject) throws MongoOrmFailedException {

        if (myForm.getEventPreSave() == null) {
            return PreSaveResult.getNullSingleton();
        }

        String eventPreSaveDB = myForm.getEventPreSave().
                getDb();

        if (eventPreSaveDB == null) {
            return PreSaveResult.getErrSingleton();
        }

        Document myCrudObject = new Document(crudObject);
        myCrudObject.remove(INODE);// we remove it bacuase of MyForm class cannot be serialized for mongo.doEval

        String code = myForm.getEventPreSave().
                getJsFunction();
        Document commandResult = mongoDbUtil.runCommand(eventPreSaveDB, code,
                query, myCrudObject);
        Object result = commandResult.get(RETVAL);

        if (Boolean.TRUE.equals(result)) {
            return PreSaveResult.getErrSingleton();
        } else if (result instanceof Document) {
            Document resultJSON = (Document) result;
            if ("facesMessage".equals(resultJSON.get("gui"))) {
                Object facesMsgObj = resultJSON.get("facesMessage");
                if (facesMsgObj == null) {
                    facesMsgObj = resultJSON.get("msg");
                }
                if (facesMsgObj == null) {
                    facesMsgObj = resultJSON.get("message");
                }
                String msg = facesMsgObj != null ? facesMsgObj.toString() : "";
                PreSaveResult.ErrType severity = PreSaveResult.ErrType.info;
                if (resultJSON.get("facesMessageSeverity") != null) {
                    switch (resultJSON.get("facesMessageSeverity").toString().toLowerCase()) {
                        case "error":
                            severity = PreSaveResult.ErrType.error;
                            break;
                        case "info":
                            severity = PreSaveResult.ErrType.info;
                            break;
                        case "warn":
                        case "warning":
                            severity = PreSaveResult.ErrType.warn;
                            break;
                        default:
                            severity = PreSaveResult.ErrType.info;
                            break;
                    }
                }
                return new PreSaveResult(true, msg,
                        PreSaveResult.MessageGuiType.facesMessage, severity);
            } else {
                Object popupMsgObj = resultJSON.get("popupMessage");
                if (popupMsgObj == null) {
                    popupMsgObj = resultJSON.get("msg");
                }
                if (popupMsgObj == null) {
                    popupMsgObj = resultJSON.get("message");
                }
                if (popupMsgObj == null) {
                    popupMsgObj = resultJSON.get("error");
                }
                if (popupMsgObj == null) {
                    popupMsgObj = resultJSON.get("errorMessage");
                }
                String msg = (popupMsgObj != null && !popupMsgObj.toString().isBlank())
                        ? popupMsgObj.toString()
                        : MessageBundleLoader.getMessage("kayit.islemi.gerceklestirilemedi");
                return new PreSaveResult(true, msg,
                        PreSaveResult.MessageGuiType.facesMessage, null);
            }
        }
        return PreSaveResult.getNullSingleton();
    }

    public PreSaveResult runEventPreSaveByGivenTagEvent(String projectKey, String apiToken, TagEvent tagEvent, Document operatedObject)
            throws MongoOrmFailedException, UserException {

        List<String> memberIdsAsStr = new ArrayList<>();

        Object memberObj = operatedObject.get("member");
        if (memberObj != null) {
            if (memberObj instanceof Document && ((Document) memberObj).containsKey("$in")) {
                List<?> rawList = ((Document) memberObj).getList("$in", Object.class);
                for (Object item : rawList) {
                    memberIdsAsStr.add(item instanceof ObjectId ? ((ObjectId) item).toHexString() : item.toString());
                }
            } else {
                memberIdsAsStr.add(memberObj instanceof ObjectId ? ((ObjectId) memberObj).toHexString() : memberObj.toString());
            }
        }

        String periodIdAsStr = new ObjectId().toHexString();
        if (operatedObject.getObjectId("period") != null) {
            periodIdAsStr = operatedObject.getObjectId("period").toHexString();
        }

        String tableName = operatedObject.getString("table");

        Map<String, Object> requestPayload = new HashMap<>();
        requestPayload.put("member-ids-as-str", memberIdsAsStr);
        requestPayload.put("period-id-as-str", periodIdAsStr);
        tagEvent.getUriParameters().forEach(uriParameter -> {
            Object value = uriParameter.value();
            if (value instanceof String stringValue) {
                Matcher matcher = FMS_CRUD_PATTERN.matcher(stringValue);
                if (matcher.find()) {
                    Object operatedObjectValue = operatedObject.get(matcher.group(1));
                    if (operatedObjectValue == null) {
                        value = null;
                    } else {
                        if (operatedObjectValue instanceof List<?>) {
                            List<?> originalList = (List<?>) operatedObjectValue;
                            List<Object> newList = new ArrayList<>();
                            for (Object item : originalList) {
                                if (item instanceof Map) {
                                    // Create a new map to avoid modifying the original
                                    Map<Object, Object> newMap = new HashMap<>((Map<?, ?>) item);
                                    // Convert any ObjectId values inside the map to strings
                                    newMap.replaceAll((k, v) ->
                                            (v != null && v.getClass().getName().equals("org.bson.types.ObjectId"))
                                                    ? v.toString()
                                                    : v
                                    );
                                    newList.add(newMap);
                                } else {
                                    newList.add(item);
                                }
                            }
                            value = newList;
                        } else {
                            value = operatedObjectValue.toString();
                        }
                    }
                }
            }
            requestPayload.put(uriParameter.key(), value);
        });

        String TARGET_URL = "http://localhost:8080" + tagEvent.getUri();

        PreSaveResult preSaveResult;

        // 2. Instantiate the native Jakarta REST client worker engine
        try (Client client = ClientBuilder.newClient()) {
            // 3. Dispatch the HTTP POST execution payload over the wire
            Response response = client.target(TARGET_URL)
                    .request(MediaType.APPLICATION_JSON)
                    .header("X-API-KEY", apiToken).header("X-API-PROJECT", projectKey)
                    .post(Entity.entity(requestPayload, MediaType.APPLICATION_JSON));
            // 4. Validate output response signals cleanly
            if (response.getStatus() == Response.Status.OK.getStatusCode()) {
                Map jsonResponse = response.readEntity(Map.class);
                Object exprObj = jsonResponse.get("expression");
                if (exprObj == null) {
                    exprObj = jsonResponse.get("message");
                }
                if (exprObj == null) {
                    exprObj = jsonResponse.get("msg");
                }
                if (exprObj == null) {
                    exprObj = jsonResponse.get("error");
                }
                if (exprObj == null) {
                    exprObj = jsonResponse.get("errorMessage");
                }
                if (exprObj == null) {
                    exprObj = jsonResponse.get("popupMessage");
                }
                String expr = exprObj != null ? exprObj.toString() : "";
                boolean result = Boolean.TRUE.equals(jsonResponse.get("result"))
                        || "true".equalsIgnoreCase(String.valueOf(jsonResponse.get("result")));

                Boolean valid = null;
                if (jsonResponse.get("valid") != null) {
                    valid = Boolean.TRUE.equals(jsonResponse.get("valid"))
                            || "true".equalsIgnoreCase(String.valueOf(jsonResponse.get("valid")));
                }
                if (jsonResponse.get("result") == null && valid != null) {
                    result = valid;
                } else if (Boolean.FALSE.equals(valid)) {
                    result = false;
                }

                Boolean proceed = null;
                if (jsonResponse.containsKey("proceed")) {
                    Object pObj = jsonResponse.get("proceed");
                    if (pObj instanceof Boolean b) {
                        proceed = b;
                    } else if (pObj != null) {
                        proceed = Boolean.parseBoolean(pObj.toString());
                    }
                }
                if (proceed == null) {
                    proceed = (valid != null) ? valid : result;
                }

                if (!result && expr.isBlank()) {
                    expr = MessageBundleLoader.getMessage("kayit.oncesi.kontrol.basarisiz");
                }

                PreSaveResult.ErrType errType = PreSaveResult.ErrType.info;
                if (!proceed) {
                    errType = PreSaveResult.ErrType.error;
                } else if (!result || Boolean.FALSE.equals(valid)) {
                    errType = PreSaveResult.ErrType.warn;
                }

                preSaveResult = new PreSaveResult(
                        result,
                        expr,
                        PreSaveResult.MessageGuiType.popup,
                        errType,
                        proceed);
            } else {
                String errMsg = MessageBundleLoader.getMessage("constraint.api.erisilmez", response.getStatus());
                throw new UserException(errMsg);
            }
            response.close();
        } catch (UserException ue) {
            throw ue;
        } catch (Exception e) {
            e.printStackTrace();
            String detailMsg = e.getMessage() != null ? e.getMessage() : e.toString();
            String errMsg = MessageBundleLoader.getMessage("constraint.api.baglanti.hatasi", detailMsg);
            throw new UserException(errMsg, e);
        }

        return preSaveResult;
    }


    public boolean runEventPreSaveOnChild(Map query, MyMap crud) throws UserException, MongoOrmFailedException {

        FmsForm fmsForm = formService.getMyForm();

        TagEvent tagEventPreSaveOnChild = fmsForm.getEventPreSaveOnChild();

        if (tagEventPreSaveOnChild == null) {
            return false;
        }

        TagEvent.TagEventType type = tagEventPreSaveOnChild.getType();
        Object result = null;
        if (type == null || type == TagEvent.TagEventType.nothing) {
            String eventPreSaveDB = tagEventPreSaveOnChild.getDb();
            if (eventPreSaveDB == null) {
                //FIXME messagebundle
                dialogController.showPopupInfoWithOk("<ul>" + "<li><font color='red'>Kaydetme İşlemi Gerçekleştirilemedi.</font></li>" + "<li>Konfigürasyon Hatası : db tanımlı değil.</li>" + "</ul>", MESSAGE_DIALOG);
                return true;
            }
            Document myCrudObject = new Document(crud);
            myCrudObject.remove(INODE);// we remove it bacuase of MyForm class cannot be serialized for mongo.doEval
            String code = tagEventPreSaveOnChild.getJsFunction();
            Document commandResult = mongoDbUtil.runCommand(eventPreSaveDB, code, query, myCrudObject);
            result = commandResult.get(RETVAL);
        } else {
            switch (type) {
                case externalApi -> {
                    PreSaveResult preSaveResult = this.runEventPreSaveByGivenTagEvent(
                            fmsForm.getMyProject().getKey(),
                            fmsForm.getMyProject().getApiToken(),
                            tagEventPreSaveOnChild,
                            new Document(crud));

                    if (!preSaveResult.isProceed()) {
                        String msg = preSaveResult.getMsg();
                        if (msg == null || msg.isBlank()) {
                            msg = MessageBundleLoader.getMessage("kayit.islemi.gerceklestirilemedi");
                        }
                        result = new Document()
                                .append("popupMessage", msg)
                                .append("proceed", false)
                                .append("severity", "error");
                    } else if (!preSaveResult.isResult() || (preSaveResult.getMsg() != null && !preSaveResult.getMsg().isBlank() && !"VALIDATION_PASSED".equalsIgnoreCase(preSaveResult.getMsg()))) {
                        String msg = preSaveResult.getMsg();
                        if (msg == null || msg.isBlank() || "VALIDATION_PASSED".equalsIgnoreCase(msg)) {
                            msg = MessageBundleLoader.getMessage("kayit.oncesi.kontrol.basarisiz");
                        }
                        result = new Document()
                                .append("popupMessage", msg)
                                .append("proceed", true)
                                .append("severity", "warn");
                    }
                }
            }
        }
        if (Boolean.TRUE.equals(result)) {
            //FIXME messagebundle
            dialogController.showPopupInfoWithOk("<ul>" + "<li><font color='red'>Kaydetme İşlemi Gerçekleştirilemedi.</font></li>" + "<li>\"Birlik Temsilcisi\" yalnız bir defa seçilebilmektedir. <br/>Daha önce seçim yaptınız.</li>" + "</ul>", MESSAGE_DIALOG);
            return true;
        }
        if (result instanceof Document resultJSON) {
            Object proceedObj = resultJSON.get("proceed");
            boolean canProceed = false;
            if (proceedObj != null) {
                canProceed = (proceedObj instanceof Boolean b) ? b : Boolean.parseBoolean(proceedObj.toString());
            }

            if ("facesMessage".equals(resultJSON.get("gui"))) {
                Object facesMsgObj = resultJSON.get("facesMessage");
                if (facesMsgObj == null) {
                    facesMsgObj = resultJSON.get("msg");
                }
                if (facesMsgObj == null) {
                    facesMsgObj = resultJSON.get("message");
                }
                if (facesMsgObj == null) {
                    facesMsgObj = resultJSON.get("error");
                }
                if (facesMsgObj == null) {
                    facesMsgObj = resultJSON.get("errorMessage");
                }
                String mssssage = (facesMsgObj != null && !facesMsgObj.toString().isBlank())
                        ? facesMsgObj.toString()
                        : MessageBundleLoader.getMessage("kayit.islemi.gerceklestirilemedi");
                FacesMessage.Severity severity = FacesMessage.SEVERITY_ERROR;
                if (resultJSON.get("facesMessageSeverity") != null) {
                    switch (resultJSON.get("facesMessageSeverity").toString().toLowerCase()) {
                        case "error":
                            severity = FacesMessage.SEVERITY_ERROR;
                            break;
                        case "info":
                            severity = FacesMessage.SEVERITY_INFO;
                            break;
                        case "warn":
                        case "warning":
                            severity = FacesMessage.SEVERITY_WARN;
                            break;
                        default:
                            severity = FacesMessage.SEVERITY_ERROR;
                            break;
                    }
                }
                FacesContext.getCurrentInstance().addMessage(null, new FacesMessage(severity, mssssage, "*"));
                return !canProceed;
            } else {
                Object popupMsgObj = resultJSON.get("popupMessage");
                if (popupMsgObj == null) {
                    popupMsgObj = resultJSON.get("msg");
                }
                if (popupMsgObj == null) {
                    popupMsgObj = resultJSON.get("message");
                }
                if (popupMsgObj == null) {
                    popupMsgObj = resultJSON.get("error");
                }
                if (popupMsgObj == null) {
                    popupMsgObj = resultJSON.get("errorMessage");
                }

                String userMessage;
                if (popupMsgObj != null && !popupMsgObj.toString().isBlank()) {
                    userMessage = popupMsgObj.toString();
                } else {
                    userMessage = MessageBundleLoader.getMessage("kayit.islemi.gerceklestirilemedi");
                }

                if (!canProceed) {
                    String severityStr = resultJSON.getString("severity");
                    if (severityStr == null) {
                        severityStr = resultJSON.getString("popupMessageSeverity");
                    }
                    if ("warn".equalsIgnoreCase(severityStr) || "warning".equalsIgnoreCase(severityStr)) {
                        dialogController.showPopupWarning(userMessage, MESSAGE_DIALOG);
                    } else if ("info".equalsIgnoreCase(severityStr)) {
                        dialogController.showPopupInfoWithOk(userMessage, MESSAGE_DIALOG);
                    } else {
                        dialogController.showPopupError(userMessage);
                    }
                    return true;
                } else {
                    return false;
                }
            }
        }

        return false;
    }

    public List<DocumentRecursive> findList(FmsForm myForm,
                                            Document searcheDBObject, Integer limit) {
        return findList(myForm.getDb(), myForm.getTable(), myForm,
                searcheDBObject, limit);
    }

    public List<DocumentRecursive> findList(String myFormDb, String myFormTable,
                                            FmsForm myForm, Document searcheDBObject, Integer limit) {
        List<Document> cursor = mongoDbUtil.createCursor(myFormDb, myFormTable,
                searcheDBObject, limit);
        return cursorToList(cursor, myForm);
    }

    public List<DocumentRecursive> findList(String myFormDb, String myFormTable,
                                            FmsForm myForm, Bson searcheDBObject, Integer limit) {
        List<Document> cursor = mongoDbUtil.createCursor(myFormDb, myFormTable,
                searcheDBObject, limit);
        return cursorToList(cursor, myForm);
    }

    public List<DocumentRecursive> cursorToList(List<Document> cursor,
                                                FmsForm myForm) {
        List<DocumentRecursive> list = new ArrayList<>();

        for (Document dbObject : cursor) {
            Map manualDbRefs = new HashMap();
            armBsonRefs(dbObject, myForm, manualDbRefs);
            list.add(new DocumentRecursive(dbObject, manualDbRefs, mongoDbUtil));
        }
        return list;
    }

    private void armBsonRefs(Document document, FmsForm myForm, Map manualDbRefs) {
        Set<String> keySet = new HashSet<>(document.keySet());
        for (String key : keySet) {
            Object keyValue = document.get(key);

            if (keyValue instanceof ObjectId && !MONGO_ID.equals(key)) {
                Map def = new HashMap();
                MyField field = myForm.getField(key);
                if (field != null) {
                    String myDb;
                    String myColl;
                    if (field.getItemsAsMyItems() != null) {
                        myDb = field.getItemsAsMyItems().
                                getDb();
                        if (myDb == null) {
                            myDb = myForm.getDb();
                        }
                        myColl = field.getRefCollection() == null ? field.
                                getItemsAsMyItems().
                                getTable() : field.getRefCollection();
                    } else {
                        myDb = field.getDb();
                        myColl = field.getRefCollection();
                    }

                    def.put(FORM_DB, myDb == null ? myForm.getDb() : myDb);
                    def.put(COLLECTION_NAME, myColl);
                    def.put(MONGO_ID, keyValue);
                    manualDbRefs.put(key, def);
                } else {
                    document.remove(key);
                }
            }
        }
    }

    public List<Map<String, String>> findGridFsFileList(String myCommonRecordID) {
        return findGridFsFileList(new ObjectId(myCommonRecordID));
    }

    public List<Map<String, String>> findGridFsFileList(
            ObjectId myCommonRecordID) {
        List<Map<String, String>> returnList = new ArrayList<>();

        List<GridFSFile> files;

        if (myCommonRecordID != null) {

            files = mongoDbUtil.findFiles(baseService.getProperties().
                    getUploadTable(), new BasicDBObject()
                    .append(METADATA_CRUD_OBJECT_ID, myCommonRecordID));
            for (GridFSFile gridFSDBFile : files) {
                Map<String, String> fileInfoPresent = new HashMap<>();
                String idAsStr = gridFSDBFile.getObjectId().
                        toString();
                fileInfoPresent.put(FILE_ID, idAsStr);
                fileInfoPresent.put(FILE_NAME, gridFSDBFile.getFilename());
                fileInfoPresent.put(FILE_SIZE, String.valueOf(gridFSDBFile.
                        getLength()));
                returnList.add(fileInfoPresent);
            }
        }

        files = mongoDbUtil.findFiles(baseService.getProperties().
                getUploadTable(), new BasicDBObject()//
                .append(METADATA_CRUD_OBJECT_ID, null)//
                        .
                append(METADATA_USERNAME, loginController.
                        getLoggedUserDetail().
                        getUsername()));

        for (GridFSFile gridFSDBFile : files) {
            Map<String, String> fileInfoPresent = new HashMap<>();
            fileInfoPresent.put(FILE_ID, gridFSDBFile.getObjectId().
                    toString());
            fileInfoPresent.put(FILE_NAME, gridFSDBFile.getFilename());
            fileInfoPresent.put(FILE_SIZE, String.valueOf(gridFSDBFile.
                    getLength()));
            //FIXME messagebundle
            fileInfoPresent.put(FILE_STATE,
                    "Bu ek henüz ilişkilendirilmemiş. Günlük Sistem Bakımında otomotik silinecek. İlişkilendirmek için 'Kaydet' tuşuna basınız");
            fileInfoPresent.put(FILE_COLOR, "#ECA0A0");
            returnList.add(fileInfoPresent);
        }
        return returnList;
    }

    public List<Map<String, String>> findGridFsFileList(FmsForm myForm) {

        List<Map<String, String>> returnList = new ArrayList<>();

        List<GridFSFile> files = new ArrayList<>();

        if (loginController.getRoleMap().
                isUserInRole(myForm.getMyProject().
                        getAdminRole())) {
            files = mongoDbUtil.findFiles(baseService.getProperties().
                    getUploadTable(), new BasicDBObject()//
                    .append(METADATA_SELECTED_FORM_KEY, myForm.getKey()));
        } else {
            files = mongoDbUtil.findFiles(baseService.getProperties().
                    getUploadTable(), new BasicDBObject()//
                    .append(METADATA_SELECTED_FORM_KEY, myForm.getKey())//
                            .
                    append(METADATA_USERNAME, loginController.
                            getLoggedUserDetail().
                            getUsername()));
        }

        for (GridFSFile gridFSDBFile : files) {
            Map<String, String> fileInfoPresent = new HashMap<>();

            fileInfoPresent.put(FILE_ID, gridFSDBFile.getObjectId().
                    toString());
            fileInfoPresent.put("METADA_USERNAME", (String) gridFSDBFile.
                    getMetadata().
                    get("username"));
            fileInfoPresent.put(FILE_NAME, gridFSDBFile.getFilename());
            fileInfoPresent.put(FILE_SIZE, String.valueOf(gridFSDBFile.
                    getLength()));
            fileInfoPresent.put(FILE_STATE,
                    gridFSDBFile.getMetadata().
                            get(CRUD_OBJECT_ID) != null
                            ? ""
                            : "Bu ek hiçbir kayıt ile ilişkilendirilmemiş. Günlük Sistem Bakımında otomotik silinecek");
            fileInfoPresent.put(FILE_COLOR, "#ECA0A0");
            returnList.add(fileInfoPresent);
        }
        return returnList;

    }

    public void writeImimTuik(FmsForm myForm, List<TuikData> listOfToBeUpsert) {

        for (TuikData tuikData : listOfToBeUpsert) {

            tuikData.createMeta(
                    (ObjectId) appScopeSrvCtrl.cacheMemberByLdapUID(tuikData.
                                    getLdapUID()).
                            get(MONGO_ID),
                    (ObjectId) appScopeSrvCtrl.cachePeriodByValue(
                                    ((Number) tuikData.getPeriodValue()).intValue()).
                            get(MONGO_ID),
                    myForm.getKey()
            );

            mongoDbUtil.updateMany(myForm.getDb(), myForm.getTable(),
                    tuikData.searchDoc(), tuikData.toDoc(),
                    new UpdateOptions().upsert(true));

        }

    }

    public List<ModuleItem> createModuleList() throws NullNotExpectedException,
            FormConfigException {
        List<ModuleItem> moduleList = new ArrayList();

        List listOfRoles = new ArrayList();
        for (Object role : loginController.getRolesAsSet()) {
            listOfRoles.add(role);
        }

        Bson filter = Filters.and(
                Filters.elemMatch(ACCESS_CONTROL, Filters.eq(DOLAR_IN,
                        listOfRoles)),
                Filters.eq(TYPE, NODE),
                Filters.eq(ENABLED, true));

        List<Document> projectsCursor = mongoDbUtil.find(CONFIG_DB,
                CFG_TABLE_PROJECT);

        //add accessible modules in each project
        for (Document project : projectsCursor) {

            MyProject myProject = appScopeSrvCtrl.getProject(project.getString(
                    FORM_KEY), project);

            List<Document> listOfModules = mongoDbUtil.find(CONFIG_DB,
                    myProject.getConfigTable(), filter);

            for (Document moduleDoc : listOfModules) {
                moduleList.add(new ModuleItem(moduleDoc, myProject));
            }
        }

        Collections.sort(moduleList, new Comparator<ModuleItem>() {
            @Override
            public int compare(ModuleItem t1, ModuleItem t2) {
                return Integer.compare(t1.getMenuOrder(), t2.getMenuOrder());
            }
        });
        return moduleList;

    }

    public List<FormItem> findModuleForms(ModuleItem moduleItem) {

        Document query = new Document()
                .append(UPPER_NODES.concat(DOT).
                        concat(moduleItem.getModuleKey()), new Document(
                        DOLAR_EXISTS, true)).
                append(ACCESS_CONTROL, new Document(DOLAR_IN, loginController.
                        getRolesAsList()));

        List<Document> documents = mongoDbUtil.find(CONFIG_DB, moduleItem.
                getProject().
                getConfigTable(), query);

        List<FormItem> formItems = new ArrayList<>();

        for (Document dBObject : documents) {

            Object formDisabled = dBObject.get(DISABLED);

            if (Boolean.TRUE.equals(formDisabled)) {
                continue;
            }

            if (formDisabled instanceof Document && !loginController.
                    isUserInRole(((Document) formDisabled).getString(
                            NOT_ON_USER_ROLE))) {
                continue;
            }

            formItems.add(new FormItem(dBObject));
        }

        return formItems;

    }

    public List<FormItem> findModuleFormsSchemaVersion110(ModuleItem moduleItem) {

        Bson filter = Filters.and(
                Filters.or(
                        Filters.eq(FmsForm.SCHEMA_VERSION,
                                FmsForm.SCHEMA_VERSION_110),
                        Filters.eq(FmsForm.SCHEMA_VERSION,
                                FmsForm.SCHEMA_VERSION_111)),
                Filters.eq(UPPER_NODES, moduleItem.getModuleKey()),
                Filters.eq(ACCESS_CONTROL, new Document(DOLAR_IN,
                        loginController.getRolesAsList())));

        List<Document> documents = mongoDbUtil.find(CONFIG_DB, moduleItem.
                getProject().
                getConfigTable(), filter);

        List<FormItem> formItems = new ArrayList<>();

        for (Document dBObject : documents) {

            Object formDisabled = dBObject.get(DISABLED);

            if (Boolean.TRUE.equals(formDisabled)) {
                continue;
            }

            if (formDisabled instanceof Document && !loginController.
                    isUserInRole(((Document) formDisabled).getString(
                            NOT_ON_USER_ROLE))) {
                continue;
            }

            formItems.add(new FormItem(dBObject));
        }

        return formItems;

    }

    public ModuleItem getModuleItem(String configTable, String upperNodeKey) {

        Document mongoModuleForm = mongoDbUtil.findOne(CONFIG_DB, configTable,
                new Document(FORM_KEY, upperNodeKey));
        return new ModuleItem(mongoModuleForm);

    }

    public String createWelcomePage(String welcomepage) {

        String aboutContent = "UNDER CONSTRUCT";

        /*
        docker cp UNDER_CONSTRUCTION_WELCOME_PAGE fms-mongodb:/home/fms
        docker cp welcome-anket-masak-2 fms-mongodb:/home/fms
        
        mongofiles -d=welcomedb list
        
        mongofiles -d=welcomedb delete UNDER_CONSTRUCTION_WELCOME_PAGE
        mongofiles -d=welcomedb put UNDER_CONSTRUCTION_WELCOME_PAGE
          
        
        mongofiles -d=welcomedb delete welcome-anket-masak-2
        mongofiles -d=welcomedb put welcome-anket-masak-2
  
         */
        List<GridFSFile> gridFSDBFiles = mongoDbUtil.findFiles("welcomedb",
                welcomepage);

        if (!gridFSDBFiles.isEmpty()) {

            GridFSFile gridFSFile = gridFSDBFiles.get(0);

            GridFSBucket gridFSBucket = mongoDbUtil.createGridFSConnection(
                    "welcomedb");

            InputStream attachmentStream = gridFSBucket.openDownloadStream(
                    gridFSFile.getObjectId());

            StringBuilder textBuilder = new StringBuilder();

            try (Reader reader = new BufferedReader(new InputStreamReader(
                    attachmentStream, Charset.forName(StandardCharsets.UTF_8.
                    name())))) {
                int c = 0;
                while ((c = reader.read()) != -1) {
                    textBuilder.append((char) c);
                }
            } catch (Exception ex) {

            }
            aboutContent = textBuilder.toString();
        }
        return aboutContent;

    }

    public DatabaseUser getDatabaseUser(MyProject myProject,
                                        ModuleItem moduleItem, String lookupKey) {

        String loginDB = myProject.getLoginDetailDb();
        String loginTable = myProject.getLoginDetailTable();
        String usernameField = myProject.getLoginDetailLdapUid();

        String effectiveKey = (lookupKey != null && !lookupKey.trim().isEmpty())
                ? lookupKey.trim()
                : loginController.getLoggedUserDetail().getMemberLookupKey();

        Document memberDbo = mongoDbUtil.findOne(loginDB, loginTable,
                new Document(usernameField, effectiveKey));

        if (memberDbo == null) {
            return new DatabaseUser();
        }

        return new DatabaseUser(memberDbo, usernameField);

    }

    public FmsForm getMyFormXs(MyProject myProject, String formKey)
            throws NullNotExpectedException, MongoOrmFailedException {

        StringBuilder sb = new StringBuilder();
        sb.append("xs:");
        sb.append(myProject.getKey());
        sb.append(":");
        sb.append(formKey);
        sb.append(":");
        sb.append(loginController.getRoleMap());
        sb.append(":");
        sb.append(loginController.getLoggedUserDetail());

        String cacheKey = org.apache.commons.codec.digest.DigestUtils.sha256Hex(
                sb.toString());

        long now = System.currentTimeMillis();
        CachedFormLarge cached = cacheMyFormLarge.get(cacheKey);
        if (cached != null && cached.expiresAt() > now) {
            return cached.form();
        }

        FmsForm myForm = ogmCreator.getMyFormXsmall(myProject,
                new Document(FORM_KEY, formKey),
                loginController.getRoleMap(), loginController.
                        getLoggedUserDetail());
        if (myForm != null) {
            cacheMyFormLarge.put(cacheKey, new CachedFormLarge(myForm, now + FORM_LARGE_CACHE_TTL_MS));
        }

        return myForm;

    }

    public MyProject getMyProject(String projectKey) throws
            NullNotExpectedException, FormConfigException {
        return ogmCreator.getMyProject(
                mongoDbUtil.findOne(CONFIG_DB, CFG_TABLE_PROJECT, Filters.eq(
                        FORM_KEY, projectKey)),
                baseService.getTagLogin());
    }

    public FmsForm getMyFormLarge(MyProject myProject, String formKey)
            throws NullNotExpectedException, MongoOrmFailedException {

        long now = System.currentTimeMillis();
        CachedFormLarge cached = cacheMyFormLarge.get(formKey);
        if (cached != null && cached.expiresAt() > now) {
            return cached.form();
        }
        FmsForm myForm = ogmCreator.getMyFormLarge(myProject,
                myProject.getConfigTable(),
                new Document(FORM_KEY, formKey),
                new Document(),
                loginController.getRoleMap(),
                loginController.getLoggedUserDetail());
        if (myForm != null) {
            cacheMyFormLarge.put(formKey, new CachedFormLarge(myForm, now + FORM_LARGE_CACHE_TTL_MS));
        }
        return myForm;
    }

    public FmsForm getMyFormLargeWithTableFilter(MyProject myProject,
                                                 String formKey)
            throws NullNotExpectedException, MongoOrmFailedException {

        return ogmCreator.getMyFormLarge(myProject,
                myProject.getConfigTable(),
                new Document(FORM_KEY, formKey),
                filterService.getTableFilterCurrent(),
                loginController.getRoleMap(),
                loginController.getLoggedUserDetail());

    }

    public FmsForm getMyFormLargeWithBaseFilter(MyProject myProject,
                                                String formKey)
            throws NullNotExpectedException, MongoOrmFailedException {

        StringBuilder sb = new StringBuilder();
        sb.append("large+basefilter:");
        sb.append(myProject.getKey());
        sb.append(":");
        sb.append(formKey);
        sb.append(":");
        sb.append(filterService.getBaseFilterCurrent());
        sb.append(":");
        sb.append(loginController.getRoleMap());
        sb.append(":");
        sb.append(loginController.getLoggedUserDetail());

        String cacheKey = org.apache.commons.codec.digest.DigestUtils.sha256Hex(
                sb.toString());

        long now = System.currentTimeMillis();
        CachedFormLarge cached = cacheMyFormLarge.get(cacheKey);
        if (cached != null && cached.expiresAt() > now) {
            return cached.form();
        }

        FmsForm myForm = ogmCreator.getMyFormLarge(myProject,
                myProject.getConfigTable(),
                new Document(FORM_KEY, formKey),
                filterService.getBaseFilterCurrent(),
                loginController.getRoleMap(),
                loginController.getLoggedUserDetail());
        if (myForm != null) {
            cacheMyFormLarge.put(cacheKey, new CachedFormLarge(myForm, now + FORM_LARGE_CACHE_TTL_MS));
        }
        return myForm;
    }

    public Map getRecord(String db, String table, Object showDetailObject) {
        Document record = mongoDbUtil.findOne(db, table, new Document(MONGO_ID,
                showDetailObject));
        return record;
    }

    public MyActions getAndCacheMyAction(FmsForm myFormLarge, Document filter) {
        String cacheKey = createCachActionsKey(myFormLarge);
        MyActions myActions = appScopeSrvCtrl.getCacheActions(cacheKey);
        // if (myActions == null) {
        myActions = ogmCreator
                .getMyActions(myFormLarge, loginController.getRoleMap(),
                        filter,
                        loginController.getLoggedUserDetail());
        appScopeSrvCtrl.putCacheActions(cacheKey, myActions);
        // }
        return myActions;
    }

    private String createCachActionsKey(FmsForm myFormLarge) {
        StringBuilder sb = new StringBuilder();
        sb.append(myFormLarge.getKey());
        sb.append(" : ");
        sb.append(loginController.getRoleMap());
        sb.append(" : ");
        sb.append(filterService.getTableFilterCurrent());
        String cacheKey = org.apache.commons.codec.digest.DigestUtils.sha256Hex(
                sb.toString());
        return cacheKey;
    }

    public void updateMany(String db, String table, Map searchMap,
                           Map<String, Object> record, boolean b) {

        mongoDbUtil.updateMany(db, table,
                new Document(searchMap),
                new Document(record),
                new UpdateOptions().upsert(true));

    }

    public void updateMany(String db, String table, Map searchMap,
                           Map<String, Object> record) {

        mongoDbUtil.updateMany(db, table,
                new Document(searchMap),
                new Document(record));

    }

    public Map oneAsUserOrDefault(String db, String table,
                                  Map<String, Object> searchMap) {
        Map map = oneAsUser(db, table, searchMap);
        if (map == null) {
            map = new HashMap(searchMap);
            map.put(DEFAULT_LOGIN_FK_FILED_NAME, loginController.
                    getLoggedUserDetail().
                    getDbo().
                    getObjectId());
        }
        return map;
    }

    public Map oneAsUser(String db, String table, Map<String, Object> searchMap) {
        Map dBObject = new HashMap(searchMap);
        dBObject.put(FORM, table);
        dBObject.put(DEFAULT_LOGIN_FK_FILED_NAME, loginController.
                getLoggedUserDetail().
                getDbo().
                getObjectId());

        return mongoDbUtil.findOne(db, table, new Document(dBObject));
    }

    public Map one(String db, String table, Map<String, Object> searchMap) {
        return mongoDbUtil.findOne(db, table, new Document(searchMap));
    }

    public Map one(String db, String table, Bson searchMap) {
        return mongoDbUtil.findOne(db, table, searchMap);
    }

    public long count(String db, String table, Map<String, Object> searchMap) {
        return mongoDbUtil.count(db, table, new Document(searchMap));
    }

    public long count(String db, String table, Bson filter) {
        return mongoDbUtil.count(db, table, filter);
    }

    public Map oneById(String anketdb, String anket_masak, String idStr) {
        Map searchMap = new HashMap();
        searchMap.put(MONGO_ID, new ObjectId(idStr));
        return mongoDbUtil.
                findOne(anketdb, anket_masak, new Document(searchMap));
    }

    public List<Map> list(String db, String coll, Map query) {
        List<Document> documents = mongoDbUtil.find(db, coll,
                new Document(query));
        List<Map> documentsAsMap = new ArrayList<>();
        for (Document document : documents) {
            documentsAsMap.add(document);
        }
        return documentsAsMap;
    }

    private final static String DEFAULT_LOGIN_FK_FILED_NAME = "member";

    public List<Map> listAsUser(FmsForm selectedForm, Map searchMap) {

        Map dBObject = new HashMap(searchMap);
        dBObject.put(FORM, selectedForm.getTable());
        dBObject.put(DEFAULT_LOGIN_FK_FILED_NAME, loginController.
                getLoggedUserDetail().
                getDbo().
                getObjectId());

        List<Document> documents = mongoDbUtil.find(selectedForm.getDb(),
                selectedForm.getTable(), new Document(dBObject));

        List<Map> documentsAsMap = new ArrayList<>();
        for (Document document : documents) {
            documentsAsMap.add(document);
        }

        return documentsAsMap;

    }

    public List<Map> listAsLoggedUser(FmsForm selectedForm) {

        Map dBObject = new HashMap();
        dBObject.put(FORM, selectedForm.getTable());
        dBObject.put(DEFAULT_LOGIN_FK_FILED_NAME, loginController.
                getLoggedUserDetail().
                getDbo().
                getObjectId());

        List<Document> documents = mongoDbUtil.find(selectedForm.getDb(),
                selectedForm.getTable(), new Document(dBObject));
        List<Map> documentsAsMap = new ArrayList<>();
        for (Document document : documents) {
            documentsAsMap.add(document);
        }

        return documentsAsMap;

    }

    public List<Map> findSkipLimitAsLoggedUser(String db, String table,
                                               Map searchedMap, int startRow, int maxResults) {

        UserDetail userDetail = loginController.getLoggedUserDetail();

        //we are not ensure who wich function will call this function and need to secure it from unauthorized calls
        if (!loginController.isUserInRole("ionadmin")) {
            searchedMap.put(DEFAULT_LOGIN_FK_FILED_NAME, userDetail.getDbo().
                    getObjectId());
        }
        List<Document> documents = mongoDbUtil
                .findSkipLimit(db, table, new Document(searchedMap), startRow,
                        maxResults);

        List<Map> documentsAsMap = new ArrayList<>();
        for (Document document : documents) {
            documentsAsMap.add(document);
        }

        return documentsAsMap;

    }

    public void removeFileById(String toBeDeletedFileID) {
        mongoDbUtil.removeFile(baseService.getProperties().
                getUploadTable(), new ObjectId(toBeDeletedFileID));
    }

    public static final String JOIN_ID = "joinId";

    public void updateManyMyLicenseAsUser(FmsForm myForm, Map searchForUpdate,
                                          MyLicense myLicense, int joinId) {

        ObjectId memberId = loginController.getLoggedUserDetail().
                getDbo().
                getObjectId();

        searchForUpdate.put(DEFAULT_LOGIN_FK_FILED_NAME, memberId);

        if (myLicense.getAsDBObject().
                get(MONGO_ID) != null) {
            mongoDbUtil
                    .updateMany(myForm, new Document(searchForUpdate),
                            myLicense.getAsDBObject().
                                    append(JOIN_ID, joinId));
        } else {
            mongoDbUtil
                    .updateMany(myForm, new Document(searchForUpdate),
                            myLicense.getAsDBObject().
                                    append(JOIN_ID, joinId),
                            new UpdateOptions().upsert(true));
        }
    }

    public void updateManyMyRecordAsUser(FmsForm myForm, Map searchForUpdate,
                                         MyRecord myRecord, int joinId) {

        ObjectId memberId = loginController.getLoggedUserDetail().
                getDbo().
                getObjectId();

        searchForUpdate.put(DEFAULT_LOGIN_FK_FILED_NAME, memberId);

        if (myRecord.getCrudMap().
                get(MONGO_ID) != null) {
            mongoDbUtil.updateMany(myForm, new Document(searchForUpdate),
                    myRecord.getAsDBObject().
                            append(JOIN_ID, joinId));
        } else {
            mongoDbUtil
                    .updateMany(myForm, new Document(searchForUpdate), myRecord.
                            getAsDBObject().
                            append(JOIN_ID, joinId), new UpdateOptions().upsert(
                            true));
        }

    }

    public void createFile(FmsForm selectedForm, MyRecord myRecord) throws
            IOException {

        Document metadata = new Document();

        // null points to the fact that this record(file) is not related yet.
        // we will use this NULL state during the search over all other forms
        metadata.put(CRUD_OBJECT_ID, null);
        metadata.put(SELECT_FORM_KEY, selectedForm.getKey());
        metadata.put("selectFormName", selectedForm.getName());
        metadata.put("username", loginController.getLoggedUserDetail().
                getUsername());

        String uploadTable = baseService.getProperties().
                getUploadTable();

        String fileName = myRecord.getUploadedFile().
                getFileName();

        try (InputStream inputStream = myRecord.getUploadedFile().
                getInputStream()) {

            ObjectId fileId = mongoDbUtil.createFile(uploadTable, fileName,
                    inputStream, metadata);

        }

    }

    public MyFile findFileAsMyFileInputStream(String ion_uploaded_files,
                                              String objectID) throws IOException {
        return mongoDbUtil.findFileAsMyFileInputStream(baseService.
                getProperties().
                getUploadTable(), new ObjectId(objectID));
    }

    public MyFile findFileAsMyFile(String ion_uploaded_files, String objectID)
            throws IOException {
        return mongoDbUtil.findFileAsMyFile(baseService.getProperties().
                getUploadTable(), new ObjectId(objectID));
    }

    public String sendForm(FmsForm fmsForm, ObjectId period, Document filterDoc,
                           MyMap crudObject) throws Exception {

        String failMessage = fmsForm.getMyActions().
                getSendFormAction().
                getEnableResult().
                getFailMessage();

        try {

            TagActionsAction tagActionsAction = fmsForm.getMyActions().
                    getSendFormAction();

            //Only java native variables can be pass through jsf attributes
            String successMessage = tagActionsAction.getEnableResult().
                    getSuccessMessage();

            TimeZone timeZone = TimeZone.getTimeZone("Asia/Istanbul");
            SIMPLE_DATE_FORMAT__3.setTimeZone(timeZone);

            MyField periodField = fmsForm.getFields().
                    get(PERIOD);

            String periodName = null;

            if (periodField != null) {
                Bson filter = Filters.and(
                        Filters.eq(FORMS, PERIOD),
                        Filters.eq(MONGO_ID, period));
                periodName = mongoDbUtil.findOne(
                                periodField.getItemsAsMyItems().
                                        getDb(),
                                periodField.getItemsAsMyItems().
                                        getTable(),
                                filter).
                        getString(NAME);
            }

            successMessage = String.format(successMessage,
                    SIMPLE_DATE_FORMAT__3.format(new Date()), periodName);

            String myActionType = tagActionsAction.getEnableResult().
                    getMyActionType();
            String javaFunc = tagActionsAction.getEnableResult().
                    getJavaFunc();
            String code = tagActionsAction.getEnableResult().
                    getMyaction();

            List<TagActionsAction.Operation> operaiotns = tagActionsAction.
                    getOperations();

            if (operaiotns != null && !operaiotns.isEmpty()) {
                callAdditionalAction(fmsForm, filterService.
                        getTableFilterCurrent(), tagActionsAction, crudObject);
                return successMessage;
            }

            if (myActionType == null) {
                if (code == null) {
                    // develope PopupException 
                    throw new Exception(
                            "Bu olay üzerinde eylem tanımlı değil.<br/>Sistem yöneticisi ile iletişime geçiniz.");
                } else {
                    Document mySearchObject = expandCrudObject(fmsForm,
                            filterDoc);

                    for (MyField myField : fmsForm.getAutosetFields()) {
                        if (mySearchObject.get(myField.getKey()) == null
                                || SelectOneObjectIdConverter.NULL_VALUE.equals(
                                mySearchObject.get(myField.getKey()))) {
                            throw new Exception(
                                    MessageFormat.format(
                                            "arama kriterlerinde {0} belirsiz.",
                                            myField.getKey()));
                        }
                    }
                    mongoDbUtil.
                            runCommand(fmsForm.getDb(), code, mySearchObject,
                                    null);
                    return successMessage;
                }
            } else if ("java".equals(myActionType)) {
                Method method = this.getClass().
                        getMethod(javaFunc, new Class[]{});
                method.invoke(this, new Object[]{});
            }
        } catch (Exception ex) {
            // develope PopupException 
            throw new Exception(failMessage);
        }
        return null;

    }

    public void callAdditionalAction(FmsForm form, Document filter,
                                     TagActionsAction fmsAction, MyMap crudObject) {

        ctrlService.init(form.getMyProject().
                getConfigTable());

        if (fmsAction.isEnable()) {
            if (fmsAction.getActionFunc() != null) {
                mongoDbUtil.runCommand(fmsAction.getDb(), fmsAction.
                        getActionFunc(), filter, loginController.getRolesAsSet());
            }

            if (fmsAction.getOperations() != null) {

                List<FmsCheck> fmsChecks = fmsAction.getCheckList();

                Boolean ifcase = null;

                if (fmsChecks != null) {
                    for (FmsCheck fmsCheck : fmsChecks) {
                        ifcase = (ifcase == null) ? fmsCheck.execute() : ifcase && fmsCheck.
                                execute();
                    }
                }

                for (TagActionsAction.Operation operation : fmsAction.
                        getOperations()) {
                    if (ifcase == null || operation.getIfcase() == ifcase) {
                        switch (operation.getOp()) {
                            case "upsert":
                                mongoDbUtil.upsertOne(operation.getDb(),
                                        operation.getTable(), operation.
                                                getFilter(), operation.getSet());
                                break;
                            case "update":
                                mongoDbUtil.updateMany(operation.getDb(),
                                        operation.getTable(), operation.
                                                getFilter(), operation.getSet());
                                break;
                            case "copy":
                                Document doc = mongoDbUtil.findOne(operation.
                                                getDb(), operation.getTable(),
                                        operation.getFilter());
                                doc.remove(MONGO_ID);
                                crudObject.clear();
                                crudObject.putAll(doc);
                        }
                    }
                }
            }
        }
    }

    public Document findRiskTedbir(ObjectId loginObjectId, String riskCode) {
        return mongoDbUtil.findOne("anketdb", "masakRisk",
                Filters.and(
                        Filters.eq("memberId", loginObjectId),
                        Filters.eq("risk-code", riskCode)));
    }

    public List<Document> findRisks(ObjectId loginObjectId) {
        return mongoDbUtil.find("anketdb", "masakRisk",
                Filters.and(Filters.eq("memberId", loginObjectId)));
    }

    public void saveRisk(Document risk, ObjectId loginObjectId) {
        risk.append("memberId", loginObjectId);
        ObjectId recordId;
        if ((recordId = risk.get("_id", ObjectId.class)) != null) {
            mongoDbUtil.updateOne("anketdb", "masakRisk", Filters.eq("_id",
                    recordId), risk);
        } else {
            mongoDbUtil.upsertOne("anketdb", "masakRisk", Filters.and(
                    Filters.eq("memberId", loginObjectId),
                    Filters.eq("risk-code", risk.getString("risk-code"))), risk);
        }
    }

}
