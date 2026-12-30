package tr.org.tspb.web.api.v1;

import static tr.org.tspb.constants.ProjectConstants.MEMBER_TYPE;
import static tr.org.tspb.constants.ProjectConstants.MONGO_ID;
import static tr.org.tspb.constants.ProjectConstants.NAME;

import jakarta.enterprise.context.RequestScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import java.util.LinkedHashMap;
import java.util.Map;
import org.bson.Document;
import org.bson.types.ObjectId;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tr.org.tspb.common.services.UserProfileService;
import tr.org.tspb.web.api.ApiException;
import tr.org.tspb.web.context.ApiUserContext;

/**
 * Thin REST controller exposing the authenticated caller's resolved OIDC identity,
 * institution/member profile (via {@link UserProfileService}), and roles.
 */
@Path("/v1/me")
@RequestScoped
@Produces(MediaType.APPLICATION_JSON)
public class UserContextResource {

    private static final Logger LOGGER = LoggerFactory.getLogger(UserContextResource.class);

    @Inject
    private ApiUserContext userContext;

    @Inject
    private UserProfileService userProfileService;

    @GET
    public Map<String, Object> getCurrentUser() {
        if (!userContext.isAuthenticated()) {
            throw ApiException.unauthorized("Kimlik doğrulama gerekli.");
        }
        String username = userContext.getUsername();
        String tenant = userContext.getTenant();
        String companyId = userContext.getCompanyId();
        String lookupKey = firstNonBlank(tenant, companyId, username);

        Document memberDoc = null;
        if (userProfileService != null) {
            try {
                memberDoc = userProfileService.resolveMemberRecord(lookupKey);
            } catch (Exception ex) {
                LOGGER.warn("Could not resolve member profile for lookupKey [{}]: {}", lookupKey, ex.getMessage());
            }
        }

        String memberName = memberDoc != null ? memberDoc.getString(NAME) : null;
        String memberType = memberDoc != null ? memberDoc.getString(MEMBER_TYPE) : null;
        ObjectId memberObjId = memberDoc != null ? memberDoc.getObjectId(MONGO_ID) : null;

        String displayName = firstNonBlank(memberName, tenant, username);

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("username", username);
        body.put("email", userContext.getEmail());
        body.put("companyId", companyId);
        body.put("tenant", tenant);
        body.put("memberId", memberObjId != null ? memberObjId.toHexString() : null);
        body.put("memberName", memberName);
        body.put("memberType", memberType);
        body.put("displayName", displayName);
        body.put("roles", userContext.getRoles());
        return body;
    }

    private static String firstNonBlank(String... values) {
        for (String v : values) {
            if (v != null && !v.isBlank()) {
                return v.trim();
            }
        }
        return null;
    }
}
