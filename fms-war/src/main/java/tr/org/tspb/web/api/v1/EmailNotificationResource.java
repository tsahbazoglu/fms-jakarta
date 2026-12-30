package tr.org.tspb.web.api.v1;

import jakarta.enterprise.context.RequestScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.bson.Document;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tr.org.tspb.service.EmailNotificationService;
import tr.org.tspb.web.api.ApiException;
import tr.org.tspb.web.api.v1.dto.EmailPreviewDto;
import tr.org.tspb.web.api.v1.dto.EmailPreviewRequest;
import tr.org.tspb.web.api.v1.dto.EmailSendRequest;
import tr.org.tspb.web.api.v1.dto.FormDefinitionDto;
import tr.org.tspb.web.context.ApiUserContext;
import tr.org.tspb.web.service.FormMetadataService;

/**
 * Thin REST controller for form email template types, email preview generation, and sending,
 * delegating strictly to {@link FormMetadataService} and {@link EmailNotificationService}.
 */
@Path("/v1/forms/{projectKey}/{formKey}/emails")
@RequestScoped
@Produces(MediaType.APPLICATION_JSON)
public class EmailNotificationResource {

    private static final Logger LOGGER = LoggerFactory.getLogger(EmailNotificationResource.class);

    @Inject
    private ApiUserContext userContext;

    @Inject
    private FormMetadataService formMetadataService;

    @Inject
    private EmailNotificationService emailNotificationService;

    public EmailNotificationResource() {
    }

    /** Package-private constructor for unit testing. */
    EmailNotificationResource(
            ApiUserContext userContext,
            FormMetadataService formMetadataService,
            EmailNotificationService emailNotificationService) {
        this.userContext = userContext;
        this.formMetadataService = formMetadataService;
        this.emailNotificationService = emailNotificationService;
    }

    @GET
    @Path("/types")
    public List<Map<String, Object>> listEmailTypes(
            @PathParam("projectKey") String projectKey,
            @PathParam("formKey") String formKey) {
        requireAuthenticated();
        FormDefinitionDto form = formMetadataService.getFormDefinition(projectKey, formKey, userContext.getRoles());
        Document actionsDoc = formMetadataService.getRawFormActions(projectKey, form.getFormKey());

        List<Map<String, Object>> result = new ArrayList<>();
        for (EmailNotificationService.EmailTypeOption opt : emailNotificationService.listEmailTypes(actionsDoc)) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("value", opt.getValue());
            item.put("label", opt.getLabel());
            result.add(item);
        }
        return result;
    }

    @POST
    @Path("/preview")
    @Consumes(MediaType.APPLICATION_JSON)
    public EmailPreviewDto previewEmail(
            @PathParam("projectKey") String projectKey,
            @PathParam("formKey") String formKey,
            EmailPreviewRequest request) {
        requireAuthenticated();
        FormDefinitionDto form = formMetadataService.getFormDefinition(projectKey, formKey, userContext.getRoles());
        Document actionsDoc = formMetadataService.getRawFormActions(projectKey, form.getFormKey());

        String emailType = request != null ? request.getEmailType() : null;
        Map<String, Object> record = request != null ? request.getRecord() : null;

        try {
            EmailNotificationService.EmailPreview preview = emailNotificationService.buildPreview(
                    null, actionsDoc, form.getDb(), record, emailType);
            return new EmailPreviewDto(
                    preview.getTo(),
                    preview.getSubject(),
                    preview.getContent(),
                    preview.getDeadline() != null ? preview.getDeadline().toInstant().toString() : null,
                    preview.getAttachment() != null && preview.getAttachment().length > 0);
        } catch (EmailNotificationService.EmailValidationException ex) {
            throw ApiException.badRequest(ex.getErrorCode(), ex.getMessage());
        } catch (Exception ex) {
            LOGGER.error("Failed to build email preview for [{}.{}]", projectKey, formKey, ex);
            throw ApiException.internalError(
                    "email_preview_failed",
                    "E-posta önizlemesi oluşturulurken bir hata oluştu.",
                    ex);
        }
    }

    @POST
    @Path("/send")
    @Consumes(MediaType.APPLICATION_JSON)
    public Map<String, Object> sendEmail(
            @PathParam("projectKey") String projectKey,
            @PathParam("formKey") String formKey,
            EmailSendRequest request) {
        requireAuthenticated();
        formMetadataService.getFormDefinition(projectKey, formKey, userContext.getRoles());
        if (request == null) {
            throw ApiException.badRequest("missing_body", "E-posta isteği boş olamaz.");
        }
        try {
            emailNotificationService.sendEmail(request.getTo(), request.getSubject(), request.getContent(), null);
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("status", "OK");
            body.put("message", "E-posta başarıyla gönderildi.");
            return body;
        } catch (EmailNotificationService.EmailValidationException ex) {
            throw ApiException.badRequest(ex.getErrorCode(), ex.getMessage());
        } catch (Exception ex) {
            LOGGER.error("Failed to send email for [{}.{}]", projectKey, formKey, ex);
            throw ApiException.internalError(
                    "email_send_failed",
                    "E-posta gönderimi sırasında bir hata oluştu.",
                    ex);
        }
    }

    private void requireAuthenticated() {
        if (userContext == null || !userContext.isAuthenticated()) {
            throw ApiException.unauthorized("Kimlik doğrulama gerekli.");
        }
    }
}
