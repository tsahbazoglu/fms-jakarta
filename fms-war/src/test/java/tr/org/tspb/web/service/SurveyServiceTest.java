package tr.org.tspb.web.service;

import static org.junit.Assert.*;
import static tr.org.tspb.constants.ProjectConstants.*;

import java.lang.reflect.Proxy;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import org.bson.Document;
import org.junit.Test;
import tr.org.tspb.util.tools.MongoDbUtilIntr;
import tr.org.tspb.web.api.ApiException;
import tr.org.tspb.web.api.v1.dto.SurveyDefinitionDto;

public class SurveyServiceTest {

    @Test
    public void loadsSurveyQuestionsAndUserAnswersAndSavesUpdates() {
        Document q1 = new Document()
                .append(CODE, "q1")
                .append(NAME, "Question 1")
                .append(COMPONENTTYPE, "selectOneMenu")
                .append(VALUES, List.of("Yes", "No"));
        Document q2 = new Document()
                .append(CODE, "q2")
                .append(NAME, "City")
                .append(COMPONENTTYPE, "selectOneMenu")
                .append(VALUES, new Document()
                        .append(FORM_DB, "uysdb")
                        .append(COLLECTION, "cities")
                        .append(QUERY, new Document("active", true)));
        Document configDoc = new Document()
                .append(FORM_KEY, "anket_masak")
                .append(FORMFIELDS, new Document("question", new Document(ITEMS, List.of(q1, q2))));

        Document existingAnswers = new Document("member", "alice").append("q1", "Yes");
        AtomicReference<Document> savedDoc = new AtomicReference<>();

        MongoDbUtilIntr fakeMongo = (MongoDbUtilIntr) Proxy.newProxyInstance(
                MongoDbUtilIntr.class.getClassLoader(),
                new Class<?>[]{MongoDbUtilIntr.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "findOne" -> {
                        String collection = (String) args[1];
                        if (SurveyService.SURVEY_CONFIG_COLLECTION.equals(collection)) yield configDoc;
                        if ("anket_masak".equals(collection)) yield existingAnswers;
                        yield null;
                    }
                    case "find" -> List.of(new Document(NAME, "Istanbul"), new Document(NAME, "Ankara"));
                    case "updateMany" -> {
                        savedDoc.set((Document) args[3]);
                        yield null;
                    }
                    default -> null;
                });

        SurveyService service = new SurveyService(fakeMongo);

        SurveyDefinitionDto survey = service.getSurvey("anket_masak", "alice");
        assertEquals("anket_masak", survey.getSurveyKey());
        assertEquals(2, survey.getQuestions().size());
        assertEquals(List.of("Yes", "No"), survey.getQuestions().get(0).getOptions());
        assertEquals(List.of("Istanbul", "Ankara"), survey.getQuestions().get(1).getOptions());
        assertEquals("Yes", survey.getAnswers().get("q1"));

        Map<String, Object> saved = service.saveAnswers("anket_masak", "alice", Map.of("q1", "No", "q2", "Istanbul"));
        assertEquals("No", saved.get("q1"));
        assertEquals("Istanbul", saved.get("q2"));
        assertEquals("alice", savedDoc.get().get("member"));
    }

    @Test
    public void rejectsInvalidSurveyKey() {
        SurveyService service = new SurveyService(null);
        try {
            service.getSurvey("../bad/key", "alice");
            fail("Expected 400 ApiException");
        } catch (ApiException ex) {
            assertEquals(400, ex.getStatus());
            assertEquals("invalid_survey_key", ex.getErrorCode());
        }
    }
}
