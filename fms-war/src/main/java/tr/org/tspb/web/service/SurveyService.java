package tr.org.tspb.web.service;

import static tr.org.tspb.constants.ProjectConstants.*;

import com.mongodb.client.model.UpdateOptions;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.bson.Document;
import org.bson.types.ObjectId;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tr.org.tspb.util.qualifier.KeepOpenQualifier;
import tr.org.tspb.util.tools.MongoDbUtilIntr;
import tr.org.tspb.web.api.ApiException;
import tr.org.tspb.web.api.v1.dto.SurveyDefinitionDto;
import tr.org.tspb.web.api.v1.dto.SurveyQuestionDto;

/**
 * Stateless, JSF-free service managing dynamic surveys (e.g. {@code anket_masak})
 * stored in {@code CONFIG_DB.graphanket} and {@code anketdb}.
 * <p>
 * Shared by both {@code SurveyResource} (REST API) and {@code CrudFourDim} (JSF bridge).
 */
@ApplicationScoped
public class SurveyService {

    private static final Logger LOGGER = LoggerFactory.getLogger(SurveyService.class);

    public static final String SURVEY_DB = "anketdb";
    public static final String SURVEY_CONFIG_COLLECTION = "graphanket";
    public static final String DEFAULT_SURVEY_KEY = "anket_masak";
    public static final String FIELD_MEMBER = "member";

    @Inject
    @KeepOpenQualifier
    private MongoDbUtilIntr mongoDbUtil;

    public SurveyService() {
    }

    /** Package-private constructor for unit testing. */
    SurveyService(MongoDbUtilIntr mongoDbUtil) {
        this.mongoDbUtil = mongoDbUtil;
    }

    public SurveyDefinitionDto getSurvey(String surveyKey, String username) {
        if (username == null || username.isBlank()) {
            throw ApiException.unauthorized("Kimlik doğrulama gerekli.");
        }
        String key = normalizeSurveyKey(surveyKey);

        try {
            Document configDoc = mongoDbUtil.findOne(CONFIG_DB, SURVEY_CONFIG_COLLECTION, new Document(FORM_KEY, key));
            if (configDoc == null) {
                throw ApiException.notFound("survey_not_found", "Anket tanımı bulunamadı.");
            }

            List<SurveyQuestionDto> questions = extractQuestions(configDoc);

            Document answerDoc = mongoDbUtil.findOne(SURVEY_DB, key, new Document(FIELD_MEMBER, username));
            Map<String, Object> answers = sanitizeAnswers(answerDoc);

            return new SurveyDefinitionDto(key, questions, answers);
        } catch (ApiException ex) {
            throw ex;
        } catch (Exception ex) {
            LOGGER.error("Failed to load survey [{}] for user [{}]", key, username, ex);
            throw ApiException.internalError(
                    "survey_load_failed",
                    "Anket bilgileri yüklenirken bir hata oluştu.",
                    ex);
        }
    }

    public Map<String, Object> saveAnswers(String surveyKey, String username, Map<String, Object> answers) {
        if (username == null || username.isBlank()) {
            throw ApiException.unauthorized("Kimlik doğrulama gerekli.");
        }
        if (answers == null) {
            throw ApiException.badRequest("empty_answers", "Anket yanıtları boş olamaz.");
        }
        String key = normalizeSurveyKey(surveyKey);

        Document filter = new Document(FIELD_MEMBER, username);
        Document record = new Document();
        for (Map.Entry<String, Object> entry : answers.entrySet()) {
            if (!MONGO_ID.equals(entry.getKey())) {
                record.append(entry.getKey(), entry.getValue());
            }
        }
        record.putIfAbsent(FIELD_MEMBER, username);

        try {
            mongoDbUtil.updateMany(SURVEY_DB, key, filter, record, new UpdateOptions().upsert(true));
            LOGGER.info("Saved survey [{}] answers for user [{}]", key, username);
            return sanitizeAnswers(record);
        } catch (Exception ex) {
            LOGGER.error("Failed to save survey [{}] answers for user [{}]", key, username, ex);
            throw ApiException.internalError(
                    "survey_save_failed",
                    "Kaydetme işlemi sırasında bir hata oluştu.",
                    ex);
        }
    }

    @SuppressWarnings("unchecked")
    private List<SurveyQuestionDto> extractQuestions(Document configDoc) {
        Object fieldsObj = configDoc.get(FORMFIELDS);
        if (!(fieldsObj instanceof Map<?, ?> fieldsMap)) {
            return Collections.emptyList();
        }
        Object questionObj = fieldsMap.get("question");
        if (!(questionObj instanceof Map<?, ?> questionMap)) {
            return Collections.emptyList();
        }
        Object itemsObj = questionMap.get(ITEMS);
        if (!(itemsObj instanceof List<?> items)) {
            return Collections.emptyList();
        }

        List<SurveyQuestionDto> questions = new ArrayList<>();
        for (Object item : items) {
            if (!(item instanceof Map<?, ?> field)) {
                continue;
            }
            String code = field.get(CODE) != null ? field.get(CODE).toString() : null;
            String label = field.get(NAME) != null ? field.get(NAME).toString() : "";
            String componentType = field.get(COMPONENTTYPE) != null ? field.get(COMPONENTTYPE).toString() : "";
            String style = field.get(STYLE) != null ? field.get(STYLE).toString() : null;

            List<Object> options = null;
            if ("selectOneMenu".equals(componentType)) {
                options = resolveSelectOptions(field.get(VALUES));
            }
            questions.add(new SurveyQuestionDto(code, label, componentType, style, true, options));
        }
        return questions;
    }

    @SuppressWarnings("unchecked")
    private List<Object> resolveSelectOptions(Object values) {
        List<Object> options = new ArrayList<>();
        if (values instanceof List<?> list) {
            options.addAll(list);
        } else if (values instanceof Map<?, ?> lookupMap) {
            String db = (String) lookupMap.get(FORM_DB);
            String coll = (String) lookupMap.get(COLLECTION);
            Document query = new Document();
            if (lookupMap.get(QUERY) instanceof Map<?, ?> qMap) {
                qMap.forEach((k, v) -> query.append(k.toString(), v));
            }
            List<Document> docs = mongoDbUtil.find(db, coll, query);
            if (docs != null) {
                for (Document doc : docs) {
                    Object nameVal = doc.get(NAME);
                    if (nameVal != null) {
                        options.add(nameVal.toString());
                    }
                }
            }
        }
        return options;
    }

    private Map<String, Object> sanitizeAnswers(Document doc) {
        Map<String, Object> map = new LinkedHashMap<>();
        if (doc == null) {
            return map;
        }
        for (Map.Entry<String, Object> entry : doc.entrySet()) {
            Object val = entry.getValue();
            if (val instanceof ObjectId oid) {
                map.put(entry.getKey(), oid.toHexString());
            } else {
                map.put(entry.getKey(), val);
            }
        }
        return map;
    }

    private String normalizeSurveyKey(String surveyKey) {
        if (surveyKey == null || surveyKey.isBlank()) {
            return DEFAULT_SURVEY_KEY;
        }
        String trimmed = surveyKey.trim();
        if (!trimmed.matches("[A-Za-z0-9_-]+")) {
            throw ApiException.badRequest("invalid_survey_key", "Geçersiz anket anahtarı.");
        }
        return trimmed;
    }
}
