package tr.org.tspb.web.api.v1;

import jakarta.enterprise.context.RequestScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import java.io.IOException;
import java.io.InputStream;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.bson.types.ObjectId;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tr.org.tspb.datamodel.dao.MyFile;
import tr.org.tspb.service.AttachmentService;
import tr.org.tspb.web.api.ApiException;
import tr.org.tspb.web.api.v1.dto.FormDefinitionDto;
import tr.org.tspb.web.context.ApiUserContext;
import tr.org.tspb.web.service.FormMetadataService;

/**
 * REST API for GridFS file attachments linked to any dynamic FMS form record.
 */
@Path("/v1/forms/{projectKey}/{formKey}/records/{id}/attachments")
@RequestScoped
@Produces(MediaType.APPLICATION_JSON)
public class AttachmentResource {

    private static final Logger LOGGER = LoggerFactory.getLogger(AttachmentResource.class);

    @Inject
    private ApiUserContext userContext;

    @Inject
    private FormMetadataService formMetadataService;

    @Inject
    private AttachmentService attachmentService;

    public AttachmentResource() {
    }

    /** Package-private constructor for unit testing. */
    AttachmentResource(
            ApiUserContext userContext,
            FormMetadataService formMetadataService,
            AttachmentService attachmentService) {
        this.userContext = userContext;
        this.formMetadataService = formMetadataService;
        this.attachmentService = attachmentService;
    }

    @GET
    public List<AttachmentService.AttachmentInfo> listAttachments(
            @PathParam("projectKey") String projectKey,
            @PathParam("formKey") String formKey,
            @PathParam("id") String recordId) {
        ObjectId oid = requireValidObjectId(recordId, "invalid_record_id", "Geçersiz kayıt kimliği.");
        requireAuthorizedForm(projectKey, formKey);
        return attachmentService.listRecordAttachments(oid);
    }

    @POST
    @Consumes(MediaType.APPLICATION_OCTET_STREAM)
    public Response uploadAttachment(
            @PathParam("projectKey") String projectKey,
            @PathParam("formKey") String formKey,
            @PathParam("id") String recordId,
            @QueryParam("fileName") String fileName,
            InputStream contentStream) {
        ObjectId oid = requireValidObjectId(recordId, "invalid_record_id", "Geçersiz kayıt kimliği.");
        FormDefinitionDto form = requireAuthorizedForm(projectKey, formKey);
        if (fileName == null || fileName.isBlank()) {
            throw ApiException.badRequest("missing_filename", "Dosya adı (fileName) zorunludur.");
        }
        if (contentStream == null) {
            throw ApiException.badRequest("missing_file", "Yüklenecek dosya içeriği boş olamaz.");
        }
        AttachmentService.AttachmentInfo info = attachmentService.uploadAttachment(
                oid, form.getFormKey(), form.getName(), userContext.getUsername(), fileName, contentStream);
        return Response.status(Response.Status.CREATED).entity(info).build();
    }

    @GET
    @Path("/{fileId}/download")
    @Produces(MediaType.APPLICATION_OCTET_STREAM)
    public Response downloadAttachment(
            @PathParam("projectKey") String projectKey,
            @PathParam("formKey") String formKey,
            @PathParam("id") String recordId,
            @PathParam("fileId") String fileId) {
        requireValidObjectId(recordId, "invalid_record_id", "Geçersiz kayıt kimliği.");
        ObjectId fOid = requireValidObjectId(fileId, "invalid_file_id", "Geçersiz dosya kimliği.");
        requireAuthorizedForm(projectKey, formKey);

        try {
            MyFile file = attachmentService.downloadAttachment(fOid);
            if (file == null || file.getInputStream() == null) {
                throw ApiException.notFound("attachment_not_found", "İstenen dosya bulunamadı.");
            }
            String safeName = file.getName() != null ? file.getName().replace("\"", "") : fileId;
            return Response.ok(file.getInputStream(), MediaType.APPLICATION_OCTET_STREAM)
                    .header("Content-Disposition", "attachment; filename=\"" + safeName + "\"")
                    .build();
        } catch (ApiException ex) {
            throw ex;
        } catch (IOException ex) {
            LOGGER.error("Failed to download attachment [{}]", fileId, ex);
            throw ApiException.internalError(
                    "attachment_download_failed",
                    "Dosya indirme işlemi sırasında bir hata oluştu.",
                    ex);
        }
    }

    @DELETE
    @Path("/{fileId}")
    public Map<String, Object> deleteAttachment(
            @PathParam("projectKey") String projectKey,
            @PathParam("formKey") String formKey,
            @PathParam("id") String recordId,
            @PathParam("fileId") String fileId) {
        requireValidObjectId(recordId, "invalid_record_id", "Geçersiz kayıt kimliği.");
        ObjectId fOid = requireValidObjectId(fileId, "invalid_file_id", "Geçersiz dosya kimliği.");
        requireAuthorizedForm(projectKey, formKey);

        attachmentService.deleteAttachment(fOid);
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("status", "OK");
        body.put("deletedFileId", fileId);
        return body;
    }

    private FormDefinitionDto requireAuthorizedForm(String projectKey, String formKey) {
        if (userContext == null || !userContext.isAuthenticated()) {
            throw ApiException.unauthorized("Kimlik doğrulama gerekli.");
        }
        return formMetadataService.getFormDefinition(projectKey, formKey, userContext.getRoles());
    }

    private ObjectId requireValidObjectId(String id, String code, String msg) {
        if (id == null || !ObjectId.isValid(id.trim())) {
            throw ApiException.badRequest(code, msg);
        }
        return new ObjectId(id.trim());
    }
}
