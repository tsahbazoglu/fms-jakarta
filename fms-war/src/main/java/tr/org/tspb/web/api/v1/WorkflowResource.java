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
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.bson.Document;
import org.bson.types.ObjectId;
import tr.org.tspb.service.WorkflowService;
import tr.org.tspb.web.api.ApiException;
import tr.org.tspb.web.api.v1.dto.FormDefinitionDto;
import tr.org.tspb.web.api.v1.dto.WorkflowTransitionRequest;
import tr.org.tspb.web.context.ApiUserContext;
import tr.org.tspb.web.service.FormMetadataService;

/**
 * REST API exposing workflow state, transition history, and state transitions for dynamic form records.
 */
@Path("/v1/forms/{projectKey}/{formKey}/records/{id}/workflow")
@RequestScoped
@Produces(MediaType.APPLICATION_JSON)
public class WorkflowResource {

    @Inject
    private ApiUserContext userContext;

    @Inject
    private FormMetadataService formMetadataService;

    @Inject
    private WorkflowService workflowService;

    public WorkflowResource() {
    }

    /** Package-private constructor for unit testing. */
    WorkflowResource(
            ApiUserContext userContext,
            FormMetadataService formMetadataService,
            WorkflowService workflowService) {
        this.userContext = userContext;
        this.formMetadataService = formMetadataService;
        this.workflowService = workflowService;
    }

    @GET
    public Map<String, Object> getWorkflowState(
            @PathParam("projectKey") String projectKey,
            @PathParam("formKey") String formKey,
            @PathParam("id") String id) {
        ObjectId oid = requireValidObjectId(id);
        FormDefinitionDto form = resolveAuthorizedForm(projectKey, formKey);

        Document state = workflowService.getWorkflowState(form.getDb(), form.getTable(), oid);
        if (state == null) {
            throw ApiException.notFound("record_not_found", "İstenen kayıt bulunamadı.");
        }
        return sanitizeDoc(state);
    }

    @GET
    @Path("/history")
    public List<Map<String, Object>> getWorkflowHistory(
            @PathParam("projectKey") String projectKey,
            @PathParam("formKey") String formKey,
            @PathParam("id") String id) {
        ObjectId oid = requireValidObjectId(id);
        FormDefinitionDto form = resolveAuthorizedForm(projectKey, formKey);

        List<Document> history = workflowService.getHistory(form.getDb(), form.getTable(), oid);
        List<Map<String, Object>> out = new ArrayList<>(history.size());
        for (Document doc : history) {
            out.add(sanitizeDoc(doc));
        }
        return out;
    }

    @POST
    @Path("/transition")
    @Consumes(MediaType.APPLICATION_JSON)
    public Map<String, Object> transition(
            @PathParam("projectKey") String projectKey,
            @PathParam("formKey") String formKey,
            @PathParam("id") String id,
            WorkflowTransitionRequest request) {
        ObjectId oid = requireValidObjectId(id);
        FormDefinitionDto form = resolveAuthorizedForm(projectKey, formKey);

        if (request == null || request.getTargetState() == null || request.getTargetState().isBlank()
                || request.getTrigger() == null || request.getTrigger().isBlank()) {
            throw ApiException.badRequest("invalid_transition", "Hedef durum ve tetikleyici bilgisi zorunludur.");
        }

        Document transition = workflowService.recordTransition(
                form.getDb(),
                form.getTable(),
                oid,
                request.getTargetState().trim(),
                request.getTrigger().trim(),
                request.getResultMessage());

        if (transition == null) {
            throw ApiException.notFound("record_not_found", "İstenen kayıt bulunamadı.");
        }
        return sanitizeDoc(transition);
    }

    private FormDefinitionDto resolveAuthorizedForm(String projectKey, String formKey) {
        if (userContext == null || !userContext.isAuthenticated()) {
            throw ApiException.unauthorized("Kimlik doğrulama gerekli.");
        }
        FormDefinitionDto form = formMetadataService.getFormDefinition(projectKey, formKey, userContext.getRoles());
        if (form.getDb() == null || form.getDb().isBlank()
                || form.getTable() == null || form.getTable().isBlank()) {
            throw ApiException.badRequest("form_storage_unconfigured", "Form veri kaynağı tanımlı değil.");
        }
        return form;
    }

    private ObjectId requireValidObjectId(String id) {
        if (id == null || !ObjectId.isValid(id.trim())) {
            throw ApiException.badRequest("invalid_record_id", "Geçersiz kayıt kimliği.");
        }
        return new ObjectId(id.trim());
    }

    private Map<String, Object> sanitizeDoc(Document doc) {
        Map<String, Object> map = new LinkedHashMap<>();
        for (Map.Entry<String, Object> entry : doc.entrySet()) {
            map.put(entry.getKey(), sanitizeVal(entry.getValue()));
        }
        return map;
    }

    private Object sanitizeVal(Object val) {
        if (val instanceof ObjectId oid) return oid.toHexString();
        if (val instanceof Date d) return d.toInstant().toString();
        if (val instanceof Document nested) return sanitizeDoc(nested);
        if (val instanceof List<?> list) {
            List<Object> out = new ArrayList<>(list.size());
            for (Object item : list) {
                out.add(sanitizeVal(item));
            }
            return out;
        }
        return val;
    }
}
