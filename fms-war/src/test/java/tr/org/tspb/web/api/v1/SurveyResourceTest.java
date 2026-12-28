package tr.org.tspb.web.api.v1;

import static org.junit.Assert.*;

import java.util.Map;
import org.junit.Test;
import tr.org.tspb.web.api.ApiException;
import tr.org.tspb.web.context.ApiUserContext;
import tr.org.tspb.web.service.SurveyService;

public class SurveyResourceTest {

    @Test
    public void rejectsUnauthenticatedCalls() {
        SurveyResource resource = new SurveyResource(new ApiUserContext(), new SurveyService());

        try {
            resource.getSurvey("anket_masak");
            fail("Expected 401 ApiException");
        } catch (ApiException ex) {
            assertEquals(401, ex.getStatus());
        }

        try {
            resource.saveAnswers("anket_masak", Map.of("q1", "Yes"));
            fail("Expected 401 ApiException");
        } catch (ApiException ex) {
            assertEquals(401, ex.getStatus());
        }
    }
}
