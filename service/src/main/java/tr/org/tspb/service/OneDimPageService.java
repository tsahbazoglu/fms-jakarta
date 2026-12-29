package tr.org.tspb.service;

import static tr.org.tspb.constants.ProjectConstants.ADMIN_METADATA;
import static tr.org.tspb.constants.ProjectConstants.CREATE_DATE;
import static tr.org.tspb.constants.ProjectConstants.CREATE_SESSIONID;
import static tr.org.tspb.constants.ProjectConstants.CREATE_USER;
import static tr.org.tspb.constants.ProjectConstants.CRUD_OBJECT_ID;
import static tr.org.tspb.constants.ProjectConstants.DOLAR_IN;
import static tr.org.tspb.constants.ProjectConstants.DOT;
import static tr.org.tspb.constants.ProjectConstants.FILE_ID;
import static tr.org.tspb.constants.ProjectConstants.FORMS;
import static tr.org.tspb.constants.ProjectConstants.INODE;
import static tr.org.tspb.constants.ProjectConstants.METADATA_CRUD_OBJECT_ID;
import static tr.org.tspb.constants.ProjectConstants.MONGO_ID;
import static tr.org.tspb.constants.ProjectConstants.NAME;
import static tr.org.tspb.constants.ProjectConstants.OPERATOR_LDAP_UID;
import static tr.org.tspb.constants.ProjectConstants.PERIOD;
import static tr.org.tspb.constants.ProjectConstants.RETVAL;
import static tr.org.tspb.constants.ProjectConstants.SELECT_FORM_KEY;
import static tr.org.tspb.constants.ProjectConstants.UPDATE_DATE;
import static tr.org.tspb.constants.ProjectConstants.UPDATE_USER;
import static tr.org.tspb.constants.ProjectConstants.UYS_EASY_FIND_KEY;

import com.mongodb.BasicDBObject;
import com.mongodb.MongoWriteException;
import com.mongodb.client.model.Filters;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import java.io.InputStream;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.bson.Document;
import org.bson.conversions.Bson;
import org.bson.types.Code;
import org.bson.types.ObjectId;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tr.org.tspb.constants.exceptions.FormConfigException;
import tr.org.tspb.constants.exceptions.UserException;
import tr.org.tspb.datamodel.dao.FmsForm;
import tr.org.tspb.datamodel.dao.MyField;
import tr.org.tspb.datamodel.dao.MyMap;
import tr.org.tspb.datamodel.pojo.ComponentType;
import tr.org.tspb.datamodel.pojo.DatabaseUser;
import tr.org.tspb.datamodel.pojo.UserDetail;
import tr.org.tspb.util.qualifier.KeepOpenQualifier;
import tr.org.tspb.util.tools.MongoDbUtilIntr;
import tr.org.tspb.util.tools.MongoDbVersion;
import tr.org.tspb.util.crypt.RandomString;

/**
 * Stateless, JSF-free business service encapsulating 1D single-record page operations:
 * loading/arming records, default value evaluation, version history, validation,
 * persistence, GridFS attachment linking, and form messages.
 * <p>
 * Shared by the JSF {@code CrudOneDim} bridge and REST API layers.
 */
@ApplicationScoped
public class OneDimPageService implements Serializable {

    private static final Logger LOGGER = LoggerFactory.getLogger(OneDimPageService.class);

    @Inject
    @KeepOpenQualifier
    private MongoDbUtilIntr mongoDbUtil;

    public OneDimPageService() {
    }

    /** Constructor for unit testing. */
    public OneDimPageService(MongoDbUtilIntr mongoDbUtil) {
        this.mongoDbUtil = mongoDbUtil;
    }

    public record PersistResult(ObjectId recordId, Document savedDocument) {
    }

    /**
     * Ensures all configured unique indexes exist for the 1D form collection.
     */
    public void ensureUniqueIndexes(FmsForm myForm) {
        if (myForm == null || myForm.getUniqueIndexList() == null) {
            return;
        }
        for (Object obj : myForm.getUniqueIndexList()) {
            if (obj instanceof Document dbo) {
                mongoDbUtil.createIndexUnique(myForm, dbo);
            }
        }
    }

    /**
     * Fetches version history columns and rows for a 1D form record.
     */
    public Map<String, List> fetchVersionHistory(FmsForm myForm, ObjectId recordId) {
        if (myForm == null || myForm.getVersionCollection() == null) {
            return Collections.emptyMap();
        }
        return MongoDbVersion.instance(mongoDbUtil).fetch(
                myForm,
                myForm.getDb(),
                myForm.getVersionCollection(),
                recordId,
                myForm.getVersionFields());
    }

    /**
     * Loads the single record matching {@code modifiedSearchObject}, resolves defaults/autosets,
     * normalizes embedded {@code _id} documents, and stamps non-admin {@code loginFkField}.
     */
    @SuppressWarnings("unchecked")
    public void loadAndArmRecord(
            FmsForm myForm,
            MyMap crudObject,
            Document modifiedSearchObject,
            Document tableFilterCurrent,
            Set<String> roles,
            boolean isAdmin,
            DatabaseUser loginRecord) throws FormConfigException {
        crudObject.clear();

        Document dboRecord = mongoDbUtil.findOne(myForm.getDb(), myForm.getTable(), modifiedSearchObject);
        if (dboRecord != null) {
            crudObject.putAll(dboRecord);
        }

        for (String key : myForm.getFieldsKeySet()) {
            armDefaultValueForKey(key, myForm, crudObject, modifiedSearchObject, tableFilterCurrent, roles, isAdmin, loginRecord);
            if (crudObject.get(key) instanceof Document doc && doc.get(MONGO_ID) != null) {
                crudObject.put(key, doc.get(MONGO_ID));
            }
        }

        if (crudObject.get(myForm.getLoginFkField()) == null) {
            throw new FormConfigException(myForm.getLoginFkField().concat(" had not been set. review default/autoset setting."));
        }
    }

    private void armDefaultValueForKey(
            String key,
            FmsForm myForm,
            MyMap crudObject,
            Document modifiedSearchObject,
            Document tableFilterCurrent,
            Set<String> roles,
            boolean isAdmin,
            DatabaseUser loginRecord) throws FormConfigException {
        if (crudObject.get(key) == null) {
            MyField myField = myForm.getField(key);
            Object defaultValueObject = myField != null ? myField.getDefaultValue() : null;

            if (defaultValueObject instanceof String || defaultValueObject instanceof ObjectId) {
                crudObject.put(key, defaultValueObject);
            } else if (defaultValueObject instanceof Code codeObj) {
                try {
                    Document commandResult = mongoDbUtil.runCommand(myForm.getDb(), codeObj.getCode(), modifiedSearchObject, roles);
                    crudObject.put(key, commandResult != null ? commandResult.getString(RETVAL) : null);
                } catch (Exception ex) {
                    LOGGER.error("Failed calculating default value for form [{}] field [{}]", myForm.getKey(), key, ex);
                    throw new FormConfigException("Form varsayılan değeri hesaplanırken bir hata oluştu.", ex);
                }
            }
        }

        if (myForm.getAutosetFields() != null && tableFilterCurrent != null) {
            for (MyField myField : myForm.getAutosetFields()) {
                crudObject.put(myField.getKey(), tableFilterCurrent.get(myField.getKey()));
            }
        }

        if (!isAdmin && loginRecord != null && myForm.getLoginFkField() != null) {
            crudObject.put(myForm.getLoginFkField(), loginRecord.getObjectId());
        }
    }

    /**
     * Evaluates a field's default value (including {@link Code} commands) when the record value is null.
     */
    public Object resolveFieldDefaultValue(
            FmsForm myForm,
            MyField myField,
            Document filter,
            Collection<String> roles) {
        if (myField == null) {
            return null;
        }
        Object defaultValueObject = myField.getDefaultValue();
        if (defaultValueObject == null) {
            return null;
        }
        if (defaultValueObject instanceof String
                || defaultValueObject instanceof List
                || defaultValueObject instanceof Number
                || defaultValueObject instanceof ObjectId) {
            return defaultValueObject;
        }
        if (defaultValueObject instanceof Code codeObj) {
            Document commandResult = mongoDbUtil.runCommand(myForm.getDb(), codeObj.getCode(), filter, roles);
            return commandResult != null ? commandResult.get(RETVAL) : null;
        }
        return null;
    }

    /**
     * Collects all constant, user, read-only, and function-evaluated messages for a 1D form.
     */
    public List<String> createFormMessages(FmsForm myForm, Document tableFilterCurrent) {
        List<String> msgs = new ArrayList<>();
        if (myForm == null) {
            return msgs;
        }
        if (myForm.getConstantNote() != null && !myForm.getConstantNote().isEmpty()) {
            msgs.add(myForm.getConstantNote());
        }
        if (myForm.getUserConstantNoteList() != null) {
            msgs.addAll(myForm.getUserConstantNoteList());
        }
        if (myForm.getMyActions() != null && myForm.getMyActions().isSave() && myForm.getReadOnlyNote() != null) {
            msgs.add(myForm.getReadOnlyNote());
        }
        if (myForm.getFuncNote() != null) {
            Document commandResult = mongoDbUtil.runCommand(myForm.getDb(), myForm.getFuncNote(), tableFilterCurrent);
            String commandResultValue = commandResult != null ? commandResult.getString(RETVAL) : null;
            if (commandResultValue != null) {
                msgs.add(commandResultValue);
            }
        }
        return msgs;
    }

    /**
     * Queries dependent dropdown options for observer/observable select components.
     */
    public List<Document> findObserverSelectDocuments(
            String db,
            String collection,
            String observerKey,
            String observableKey,
            Object observableValue) {
        Document searchDBObject = new Document(FORMS, observerKey);
        if (observableValue instanceof ObjectId) {
            searchDBObject.put(observableKey.concat(DOT).concat(MONGO_ID), observableValue);
        } else {
            searchDBObject.append(observableKey, observableValue);
        }
        List<Document> result = mongoDbUtil.find(db, collection, searchDBObject, new Document(NAME, 1), null);
        return result != null ? result : Collections.emptyList();
    }

    /**
     * Validates that the caller is either an admin, the owner of {@code loginFkFieldValue},
     * or holds an e-signature delegation for that institution.
     */
    public void validateOwnership(
            Object loginFkFieldValue,
            boolean isAdmin,
            DatabaseUser loginUser,
            List<UserDetail.EimzaPersonel> delegations) throws UserException {
        if (isAdmin) {
            return;
        }
        boolean ok = loginUser != null && loginUser.getObjectId() != null
                && loginUser.getObjectId().equals(loginFkFieldValue);
        if (!ok && delegations != null) {
            for (UserDetail.EimzaPersonel ep : delegations) {
                if (ep.getDelegatingMember() != null && ep.getDelegatingMember().equals(loginFkFieldValue)) {
                    ok = true;
                    break;
                }
            }
        }
        if (!ok) {
            throw new UserException("Sisteme giriş yapan kullanıcı yalnızca kendisine ait veri ekleyip değiştirebilir.");
        }
    }

    /**
     * Checks whether a form requires at least one uploaded attachment; returns the missing required
     * field's short name if missing, or {@code null} when satisfied.
     */
    public String findMissingRequiredAttachmentField(FmsForm myForm, List<Map<String, String>> listFileData) {
        if (myForm != null && myForm.isHasAttachedFiles() && (listFileData == null || listFileData.isEmpty())) {
            for (MyField field : myForm.getFields().values()) {
                if (field.isRequired() && ComponentType.inputFile.name().equals(field.getComponentType())) {
                    return field.getShortName();
                }
            }
        }
        return null;
    }

    /**
     * Builds the scoped MongoDB filter document for 1D e-signature record lookup.
     */
    public Document buildEimzaQuery(FmsForm myForm, Document tableFilterCurrent) {
        Document query = new Document();
        query.put(FORMS, myForm.getForm());
        query.put(myForm.getLoginFkField(), tableFilterCurrent.get(myForm.getLoginFkField()));
        if (myForm.getField(PERIOD) != null) {
            query.put(PERIOD, tableFilterCurrent.get(PERIOD));
        }
        return query;
    }

    /**
     * Prepares audit metadata, autoset/default values, persists (update or insert) the 1D document,
     * archives version history, and links/cleans GridFS attachments.
     */
    @SuppressWarnings("unchecked")
    public PersistResult persistOneDimensionRecord(
            Document operatedObject,
            FmsForm myForm,
            Document tableFilterCurrent,
            String username,
            String ip,
            String sessionId,
            boolean enableHistoryOnSave,
            List<Map<String, String>> listFileData,
            String uploadTable) throws FormConfigException {
        FmsForm inode = (FmsForm) operatedObject.get(INODE);
        operatedObject.remove(INODE);
        if (inode == null) {
            inode = myForm;
        }

        operatedObject.put(OPERATOR_LDAP_UID, username);
        operatedObject.put(FORMS, myForm.getForm());

        if (myForm.getFindAndSaveFilter() != null) {
            operatedObject.putAll(myForm.getFindAndSaveFilter());
        }

        Document adminMetadata = (Document) operatedObject.get(ADMIN_METADATA);
        if (adminMetadata == null) {
            adminMetadata = new Document();
            operatedObject.put(ADMIN_METADATA, adminMetadata);
            adminMetadata.put(CREATE_USER, username);
            adminMetadata.put(CREATE_DATE, new Date());
            adminMetadata.put(CREATE_SESSIONID, sessionId);
        } else {
            adminMetadata.put(UPDATE_DATE, new Date());
            adminMetadata.put(UPDATE_USER, username);
        }

        if (inode.getAutosetFields() != null && tableFilterCurrent != null) {
            for (MyField myField : inode.getAutosetFields()) {
                Object value = operatedObject.get(myField.getKey());
                if (value == null) {
                    operatedObject.put(myField.getKey(), tableFilterCurrent.get(myField.getKey()));
                }
            }
        }

        for (String fieldKey : operatedObject.keySet()) {
            MyField fieldStructure = myForm.getField(fieldKey);
            if (fieldStructure == null) {
                continue;
            }
            Object fieldValue = operatedObject.get(fieldKey);
            Object defaultValue = fieldStructure.getDefaultValue();
            if (defaultValue != null && (fieldValue == null || "".equals(fieldValue))) {
                operatedObject.put(fieldKey, defaultValue);
            }
        }

        Document result;
        if (operatedObject.get(MONGO_ID) != null) {
            Bson query = Filters.eq(MONGO_ID, operatedObject.get(MONGO_ID));
            mongoDbUtil.updateOne(inode.getDb(), inode.getTable(), query, operatedObject);
            result = mongoDbUtil.findOne(inode.getDb(), inode.getTable(), query);
        } else {
            String toBeRetrievedValue = String.format("s:%s_r:%s_t:%s_u:%s_c:%s",
                    sessionId,
                    new RandomString(32).nextString(),
                    new Date().getTime(),
                    username,
                    myForm.getTable());
            Document record = new Document(operatedObject).append(UYS_EASY_FIND_KEY, toBeRetrievedValue);
            try {
                mongoDbUtil.insertOne(inode.getDb(), inode.getTable(), record);
            } catch (MongoWriteException ex) {
                LOGGER.error("Mongo write error inserting 1D record for form [{}]", myForm.getKey(), ex);
                throw new FormConfigException("Kayıt eklenirken bir veritabanı hatası oluştu.", ex);
            }
            result = mongoDbUtil.findOne(inode.getDb(), inode.getTable(), new Document(UYS_EASY_FIND_KEY, toBeRetrievedValue));
            operatedObject.append(MONGO_ID, record.get(MONGO_ID));
        }

        if (enableHistoryOnSave && result != null) {
            try {
                MongoDbVersion.instance(mongoDbUtil).archive(
                        inode.getDb(),
                        inode.getVersionCollection(),
                        myForm.getKey(),
                        result,
                        ip,
                        username,
                        inode.getVersionFields());
            } catch (Exception ex) {
                LOGGER.error("Failed archiving 1D record version for form [{}]", myForm.getKey(), ex);
            }
        }

        if (listFileData != null && !listFileData.isEmpty() && result != null) {
            List<ObjectId> listOfFileIDs = new ArrayList<>();
            for (Map<String, String> fileMetaData : listFileData) {
                Object idValue = fileMetaData.get(FILE_ID);
                if (idValue instanceof String s && ObjectId.isValid(s)) {
                    listOfFileIDs.add(new ObjectId(s));
                } else {
                    throw new IllegalArgumentException(FILE_ID + " is resolved to empty.");
                }
            }
            mongoDbUtil.updateMany(
                    uploadTable,
                    "fs.files",
                    new Document(MONGO_ID, new Document(DOLAR_IN, listOfFileIDs)),
                    new Document(METADATA_CRUD_OBJECT_ID, result.get(MONGO_ID)));

            if ("iondb".equals(myForm.getDb()) && !myForm.isHasAttachedFiles()) {
                mongoDbUtil.removeFile(
                        uploadTable,
                        new BasicDBObject()
                                .append(METADATA_CRUD_OBJECT_ID, result.get(MONGO_ID))
                                .append("metadata.username", username));
            }
        }

        ObjectId savedId = result != null ? (ObjectId) result.get(MONGO_ID) : null;
        return new PersistResult(savedId, result);
    }

    /**
     * Stores an uploaded GridFS file associated with a 1D form.
     */
    public ObjectId uploadFile(
            String uploadTable,
            String fileName,
            InputStream inputStream,
            ObjectId crudObjectId,
            FmsForm myForm,
            String username) {
        Document metadata = new Document();
        metadata.put(CRUD_OBJECT_ID, crudObjectId);
        metadata.put(SELECT_FORM_KEY, myForm.getKey());
        metadata.put("selectFormName", myForm.getName());
        metadata.put("username", username);
        return mongoDbUtil.createFile(uploadTable, fileName, inputStream, metadata);
    }

    /**
     * Deletes a GridFS file by its hex {@link ObjectId}.
     */
    public void deleteFile(String uploadTable, String fileId) {
        if (fileId != null && ObjectId.isValid(fileId)) {
            mongoDbUtil.removeFile(uploadTable, new ObjectId(fileId));
        }
    }
}
