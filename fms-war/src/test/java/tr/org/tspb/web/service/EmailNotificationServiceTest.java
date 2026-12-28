package tr.org.tspb.web.service;

import static org.junit.Assert.*;
import static tr.org.tspb.constants.ProjectConstants.*;

import java.lang.reflect.Proxy;
import java.util.List;
import java.util.Map;
import org.bson.Document;
import org.junit.Test;
import tr.org.tspb.service.EmailNotificationService;
import tr.org.tspb.util.tools.MongoDbUtilIntr;

public class EmailNotificationServiceTest {

    @Test
    public void extractsEmailTypesFromActionsDocument() {
        Document actions = new Document(EMAIL, new Document("emailTypes", List.of(
                new Document(VALUE, "APPROVE_MAIL").append(LABEL, "Onay E-postası"),
                new Document(VALUE, "REJECT_MAIL").append(LABEL, "Red E-postası"))));

        EmailNotificationService service = new EmailNotificationService(null, null, null);
        List<EmailNotificationService.EmailTypeOption> types = service.listEmailTypes(actions);

        assertEquals(2, types.size());
        assertEquals("APPROVE_MAIL", types.get(0).getValue());
        assertEquals("Onay E-postası", types.get(0).getLabel());
    }

    @Test
    public void buildsPreviewWithStaticRecipientAndTemplate() throws Exception {
        Document actions = new Document(EMAIL, new Document()
                .append("to", "member@example.com")
                .append("msgFormatContent", "WELCOME_MSG"));
        Document msgDoc = new Document()
                .append(CODE, "WELCOME_MSG")
                .append("subject", "Hoş Geldiniz");

        MongoDbUtilIntr fakeMongo = (MongoDbUtilIntr) Proxy.newProxyInstance(
                MongoDbUtilIntr.class.getClassLoader(),
                new Class<?>[]{MongoDbUtilIntr.class},
                (proxy, method, args) -> "findOne".equals(method.getName()) ? msgDoc : null);

        EmailNotificationService service = new EmailNotificationService(fakeMongo, null, null);
        EmailNotificationService.EmailPreview preview = service.buildPreview(
                null, actions, "uysdb", Map.of("name", "Test"), null);

        assertEquals("member@example.com", preview.getTo());
        assertEquals("Hoş Geldiniz", preview.getSubject());
    }

    @Test
    public void validatesRequiredFieldsOnSendEmail() {
        EmailNotificationService service = new EmailNotificationService(null, null, null);
        try {
            service.sendEmail("", "Subj", "Body", null);
            fail("Expected EmailValidationException");
        } catch (EmailNotificationService.EmailValidationException ex) {
            assertEquals("missing_recipient", ex.getErrorCode());
        }
    }
}
