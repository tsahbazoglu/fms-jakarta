package tr.org.tspb.web.api.v1;

import static tr.org.tspb.constants.ProjectConstants.MONGO_ID;

import jakarta.enterprise.context.RequestScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.bson.Document;
import org.bson.types.ObjectId;
import tr.org.tspb.service.MasakRiskService;
import tr.org.tspb.web.api.ApiException;
import tr.org.tspb.web.context.ApiUserContext;

/**
 * REST API exposing MASAK risk/measure catalogs and per-member risk assessments.
 */
@Path("/v1/masak")
@RequestScoped
@Produces(MediaType.APPLICATION_JSON)
public class MasakResource {

    @Inject
    private ApiUserContext userContext;

    @Inject
    private MasakRiskService masakRiskService;

    public MasakResource() {
    }

    /** Package-private constructor for unit testing. */
    MasakResource(ApiUserContext userContext, MasakRiskService masakRiskService) {
        this.userContext = userContext;
        this.masakRiskService = masakRiskService;
    }

    @GET
    @Path("/catalog")
    public Map<String, Object> getCatalog() {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("totalRequired", MasakRiskService.TOTAL_REQUIRED_RISKS);
        body.put("risks", masakRiskService.getRiskCatalog());
        body.put("measures", masakRiskService.getMeasureCatalog());
        return body;
    }

    @GET
    @Path("/risks")
    public Map<String, Object> listMemberRisks() {
        ObjectId memberId = requireMemberObjectId();
        List<Document> submitted = masakRiskService.findSubmittedRisks(memberId);

        Set<String> submittedCodes = new HashSet<>();
        for (Document doc : submitted) {
            String code = doc.getString(MasakRiskService.FIELD_RISK_CODE);
            if (code != null) {
                submittedCodes.add(code);
            }
        }

        List<Map<String, Object>> items = new ArrayList<>();
        for (MasakRiskService.RiskCatalogItem item : masakRiskService.getRiskCatalog()) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("code", item.getCode());
            row.put("description", item.getDescription());
            row.put("categoryHeader", item.isCategoryHeader());
            row.put("submitted", !item.isCategoryHeader() && submittedCodes.contains(item.getCode()));
            items.add(row);
        }

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("submittedCount", submittedCodes.size());
        body.put("totalRequired", MasakRiskService.TOTAL_REQUIRED_RISKS);
        body.put("completed", submittedCodes.size() == MasakRiskService.TOTAL_REQUIRED_RISKS);
        body.put("risks", items);
        return body;
    }

    @GET
    @Path("/risks/{riskCode}")
    public Map<String, Object> getRiskDetail(@PathParam("riskCode") String riskCode) {
        ObjectId memberId = requireMemberObjectId();
        if (!masakRiskService.isValidRiskCode(riskCode)) {
            throw ApiException.notFound("risk_not_found", "İstenen risk faktörü bulunamadı.");
        }
        Document doc = masakRiskService.findRiskDetail(memberId, riskCode);
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("riskCode", riskCode);
        body.put("submitted", doc != null);
        body.put("data", sanitizeDoc(doc));
        return body;
    }

    @PUT
    @Path("/risks/{riskCode}")
    @Consumes(MediaType.APPLICATION_JSON)
    public Map<String, Object> saveRisk(@PathParam("riskCode") String riskCode, Map<String, Object> payload) {
        ObjectId memberId = requireMemberObjectId();
        if (!masakRiskService.isValidRiskCode(riskCode)) {
            throw ApiException.notFound("risk_not_found", "İstenen risk faktörü bulunamadı.");
        }
        if (payload == null || payload.isEmpty()) {
            throw ApiException.badRequest("empty_payload", "Risk değerlendirme verisi boş olamaz.");
        }

        Document riskDoc = new Document();
        for (Map.Entry<String, Object> entry : payload.entrySet()) {
            if (!MONGO_ID.equals(entry.getKey()) && !MasakRiskService.FIELD_MEMBER_ID.equals(entry.getKey())) {
                riskDoc.append(entry.getKey(), entry.getValue());
            }
        }
        riskDoc.put(MasakRiskService.FIELD_RISK_CODE, riskCode);

        MasakRiskService.SaveRiskResult result = masakRiskService.saveRisk(memberId, riskDoc);

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("status", result.isExceeded() ? "ERROR" : "OK");
        body.put("riskCode", riskCode);
        body.put("submittedCount", result.getSubmittedCount());
        body.put("totalRequired", result.getTotalRequired());
        body.put("completed", result.isCompleted());
        body.put("message", result.getMessage());
        return body;
    }

    private ObjectId requireMemberObjectId() {
        if (userContext == null || !userContext.isAuthenticated()) {
            throw ApiException.unauthorized("Kimlik doğrulama gerekli.");
        }
        ObjectId memberId = masakRiskService.resolveMemberObjectId(userContext.getUsername());
        if (memberId == null) {
            throw ApiException.notFound("member_not_found", "Kullanıcıya ait kurum kaydı bulunamadı.");
        }
        return memberId;
    }

    private Map<String, Object> sanitizeDoc(Document doc) {
        if (doc == null) {
            return null;
        }
        Map<String, Object> out = new LinkedHashMap<>();
        for (Map.Entry<String, Object> entry : doc.entrySet()) {
            Object val = entry.getValue();
            out.put(entry.getKey(), val instanceof ObjectId oid ? oid.toHexString() : val);
        }
        return out;
    }
}
