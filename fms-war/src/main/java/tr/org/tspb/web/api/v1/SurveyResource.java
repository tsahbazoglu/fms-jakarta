package tr.org.tspb.web.api.v1;

import jakarta.enterprise.context.RequestScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import java.util.Map;
import tr.org.tspb.web.api.ApiException;
import tr.org.tspb.web.api.v1.dto.SurveyDefinitionDto;
import tr.org.tspb.web.context.ApiUserContext;
import tr.org.tspb.web.service.SurveyService;

/**
 * REST API for reading and saving user survey definitions and answers.
 */
@Path("/v1/surveys")
@RequestScoped
@Produces(MediaType.APPLICATION_JSON)
public class SurveyResource {

    @Inject
    private ApiUserContext userContext;

    @Inject
    private SurveyService surveyService;

    public SurveyResource() {
    }

    /** Package-private constructor for unit testing. */
    SurveyResource(ApiUserContext userContext, SurveyService surveyService) {
        this.userContext = userContext;
        this.surveyService = surveyService;
    }

    @GET
    @Path("/{surveyKey}")
    public SurveyDefinitionDto getSurvey(@PathParam("surveyKey") String surveyKey) {
        requireAuthenticated();
        return surveyService.getSurvey(surveyKey, userContext.getUsername());
    }

    @PUT
    @Path("/{surveyKey}")
    @Consumes(MediaType.APPLICATION_JSON)
    public Map<String, Object> saveAnswers(
            @PathParam("surveyKey") String surveyKey,
            Map<String, Object> answers) {
        requireAuthenticated();
        return surveyService.saveAnswers(surveyKey, userContext.getUsername(), answers);
    }

    private void requireAuthenticated() {
        if (userContext == null || !userContext.isAuthenticated()) {
            throw ApiException.unauthorized("Kimlik doğrulama gerekli.");
        }
    }
}
