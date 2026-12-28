package tr.org.tspb.service;

import static tr.org.tspb.constants.ProjectConstants.*;

import com.mongodb.BasicDBObject;
import com.mongodb.client.gridfs.model.GridFSFile;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.bson.Document;
import org.bson.types.ObjectId;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tr.org.tspb.datamodel.dao.MyFile;
import tr.org.tspb.util.qualifier.KeepOpenQualifier;
import tr.org.tspb.util.tools.MongoDbUtilIntr;

/**
 * Headless, stateless GridFS attachment service shared across 1D, 2D, and Free-Design forms.
 * Stores and retrieves files in {@code ion_uploaded_files}.
 */
@ApplicationScoped
public class AttachmentService {

    private static final Logger LOGGER = LoggerFactory.getLogger(AttachmentService.class);

    public static final String UPLOAD_GRIDFS_DB = "ion_uploaded_files";

    @Inject
    @KeepOpenQualifier
    private MongoDbUtilIntr mongoDbUtil;

    public AttachmentService() {
    }

    /** Constructor for unit testing. */
    public AttachmentService(MongoDbUtilIntr mongoDbUtil) {
        this.mongoDbUtil = mongoDbUtil;
    }

    public static class AttachmentInfo {
        private final String id;
        private final String fileName;
        private final long sizeBytes;
        private final String uploadDate;

        public AttachmentInfo(String id, String fileName, long sizeBytes, String uploadDate) {
            this.id = id;
            this.fileName = fileName;
            this.sizeBytes = sizeBytes;
            this.uploadDate = uploadDate;
        }

        public String getId() {
            return id;
        }

        public String getFileName() {
            return fileName;
        }

        public long getSizeBytes() {
            return sizeBytes;
        }

        public String getUploadDate() {
            return uploadDate;
        }
    }

    public List<AttachmentInfo> listRecordAttachments(ObjectId recordId) {
        if (recordId == null) {
            return Collections.emptyList();
        }
        List<GridFSFile> files = mongoDbUtil.findFiles(
                UPLOAD_GRIDFS_DB,
                new BasicDBObject(METADATA_CRUD_OBJECT_ID, recordId));
        if (files == null || files.isEmpty()) {
            return Collections.emptyList();
        }
        List<AttachmentInfo> result = new ArrayList<>(files.size());
        for (GridFSFile f : files) {
            String uploaded = f.getUploadDate() != null ? f.getUploadDate().toInstant().toString() : null;
            result.add(new AttachmentInfo(f.getObjectId().toHexString(), f.getFilename(), f.getLength(), uploaded));
        }
        return result;
    }

    public AttachmentInfo uploadAttachment(
            ObjectId recordId,
            String formKey,
            String formName,
            String username,
            String fileName,
            InputStream contentStream) {
        if (fileName == null || fileName.isBlank()) {
            throw new IllegalArgumentException("File name is required");
        }
        if (contentStream == null) {
            throw new IllegalArgumentException("File content stream is required");
        }
        String sanitizedName = sanitizeFileName(fileName);

        Document metadata = new Document();
        metadata.put(CRUD_OBJECT_ID, recordId);
        metadata.put(SELECT_FORM_KEY, formKey);
        metadata.put("selectFormName", formName);
        metadata.put("username", username);

        ObjectId fileId = mongoDbUtil.createFile(UPLOAD_GRIDFS_DB, sanitizedName, contentStream, metadata);
        LOGGER.info("Uploaded GridFS attachment [{}] ({}) for record [{}]", fileId, sanitizedName, recordId);

        return new AttachmentInfo(fileId != null ? fileId.toHexString() : null, sanitizedName, -1L, null);
    }

    public MyFile downloadAttachment(ObjectId fileId) throws IOException {
        if (fileId == null) {
            return null;
        }
        return mongoDbUtil.findFileAsMyFileInputStream(UPLOAD_GRIDFS_DB, fileId);
    }

    public void deleteAttachment(ObjectId fileId) {
        if (fileId == null) {
            throw new IllegalArgumentException("File ID is required");
        }
        mongoDbUtil.removeFile(UPLOAD_GRIDFS_DB, fileId);
        LOGGER.info("Deleted GridFS attachment [{}] from {}", fileId.toHexString(), UPLOAD_GRIDFS_DB);
    }

    private String sanitizeFileName(String raw) {
        String trimmed = raw.trim();
        int slashIdx = Math.max(trimmed.lastIndexOf('/'), trimmed.lastIndexOf('\\'));
        return slashIdx >= 0 ? trimmed.substring(slashIdx + 1) : trimmed;
    }
}
