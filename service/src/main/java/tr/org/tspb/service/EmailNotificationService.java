package tr.org.tspb.service;

import static tr.org.tspb.constants.ProjectConstants.*;

import com.mongodb.client.gridfs.GridFSBucket;
import com.mongodb.client.gridfs.model.GridFSFile;
import com.mongodb.client.model.Filters;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.mail.MessagingException;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.text.MessageFormat;
import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.bson.Document;
import org.bson.types.Code;
import org.bson.types.ObjectId;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tr.org.tspb.common.services.LdapService;
import tr.org.tspb.common.services.MailService;
import tr.org.tspb.converter.base.BsonConverter;
import tr.org.tspb.datamodel.dao.FmsForm;
import tr.org.tspb.datamodel.pojo.MyLdapUser;
import tr.org.tspb.util.qualifier.KeepOpenQualifier;
import tr.org.tspb.util.tools.MongoDbUtilIntr;

/**
 * Headless, JSF-free service encapsulating email template resolution,
 * GridFS template rendering, business-day deadline calculation, and mail dispatch.
 * <p>
 * Shared by both {@code EmailMB} (JSF bridge in {@code table}) and
 * {@code EmailNotificationResource} (REST API in {@code fms-war}).
 */
@ApplicationScoped
public class EmailNotificationService {

    private static final Logger LOGGER = LoggerFactory.getLogger(EmailNotificationService.class);

    public static final String SUBJECT = "subject";
    public static final String DEADLINE = "deadline";
    public static final String PLEASE_SELECT = "PLEASE_SELECT";

    private static final List<String> HOLIDAYS_DD_MM = Arrays.asList("30.8");

    @Inject
    @KeepOpenQualifier
    private MongoDbUtilIntr mongoDbUtil;

    @Inject
    private MailService mailService;

    @Inject
    private LdapService ldapService;

    public EmailNotificationService() {
    }

    /** Constructor for unit testing. */
    public EmailNotificationService(MongoDbUtilIntr mongoDbUtil, MailService mailService, LdapService ldapService) {
        this.mongoDbUtil = mongoDbUtil;
        this.mailService = mailService;
        this.ldapService = ldapService;
    }

    public static class EmailValidationException extends RuntimeException {
        private final String errorCode;

        public EmailValidationException(String errorCode, String userMessage) {
            super(userMessage);
            this.errorCode = errorCode;
        }

        public String getErrorCode() {
            return errorCode;
        }
    }

    public static class EmailTypeOption {
        private final Object value;
        private final String label;

        public EmailTypeOption(Object value, String label) {
            this.value = value;
            this.label = label;
        }

        public Object getValue() {
            return value;
        }

        public String getLabel() {
            return label;
        }
    }

    public static class EmailPreview {
        private final String to;
        private final String subject;
        private final String content;
        private final Date deadline;
        private final byte[] attachment;

        public EmailPreview(String to, String subject, String content, Date deadline, byte[] attachment) {
            this.to = to;
            this.subject = subject;
            this.content = content;
            this.deadline = deadline;
            this.attachment = attachment;
        }

        public String getTo() {
            return to;
        }

        public String getSubject() {
            return subject;
        }

        public String getContent() {
            return content;
        }

        public Date getDeadline() {
            return deadline;
        }

        public byte[] getAttachment() {
            return attachment;
        }
    }

    /**
     * Extracts configured {@code emailTypes} options from a form's {@code actions} document.
     */
    @SuppressWarnings("unchecked")
    public List<EmailTypeOption> listEmailTypes(Document actionsDoc) {
        List<EmailTypeOption> result = new ArrayList<>();
        if (actionsDoc == null) {
            return result;
        }
        Object emailObj = actionsDoc.get(EMAIL);
        if (!(emailObj instanceof Document emailDoc)) {
            return result;
        }
        Object emailTypes = emailDoc.get("emailTypes");
        if (emailTypes instanceof Iterable<?> iterable) {
            for (Object obj : iterable) {
                if (obj instanceof Document dbo) {
                    result.add(new EmailTypeOption(dbo.get(VALUE), dbo.getString(LABEL)));
                }
            }
        }
        return result;
    }

    /**
     * Builds an email preview using a form's {@code actions.email} config,
     * {@code CONFIG_DB.COLLECTION_SYSTEM_MESSAGES}, and GridFS template content.
     */
    public EmailPreview buildPreview(
            FmsForm myForm,
            Document actionsDoc,
            String dbName,
            Map<String, Object> crudObject,
            String emailType) throws Exception {

        if (actionsDoc == null || !(actionsDoc.get(EMAIL) instanceof Document objectEmail)) {
            throw new EmailValidationException("email_action_unconfigured", "Bu form için e-posta yapılandırması bulunamadı.");
        }

        Map<String, Object> updateMap = crudObject != null ? new HashMap<>(crudObject) : new HashMap<>();

        String applicationJavaFunction = objectEmail.getString("applicationJavaFunction");
        if ("updateLdapRecord(updateMap)".equals(applicationJavaFunction) && ldapService != null) {
            ldapService.updatePswd(new MyLdapUser(updateMap).getUid());
        }

        Document enrichedCrudObject = enrichCrudObject(myForm, updateMap);

        Object msgFormatContent = objectEmail.get("msgFormatContent");
        if (msgFormatContent instanceof Code code) {
            Document commandResult = mongoDbUtil.runCommand(dbName, code.getCode(), enrichedCrudObject);
            msgFormatContent = commandResult != null ? commandResult.getString(RETVAL) : null;
        }

        if (emailType != null && !emailType.isBlank() && !PLEASE_SELECT.equals(emailType)) {
            msgFormatContent = emailType;
        }

        Document messageDoc = mongoDbUtil.findOne(
                CONFIG_DB,
                COLLECTION_SYSTEM_MESSAGES,
                new Document(CODE, msgFormatContent));

        if (messageDoc == null) {
            throw new EmailValidationException(
                    "email_template_not_found",
                    "Bu duruma uygun gönderilecek e-posta içeriği tespit edilemedi.");
        }

        Object toObj = objectEmail.get("to");
        String email;
        if (toObj instanceof Code code) {
            Document commandResult = mongoDbUtil.runCommand(dbName, code.getCode(), enrichedCrudObject);
            email = commandResult != null ? commandResult.getString(RETVAL) : null;
        } else if (toObj instanceof String s && !s.isBlank()) {
            email = s;
        } else {
            throw new EmailValidationException("missing_recipient", "E-posta alıcı alanı tanımlı değil.");
        }

        String subject = messageDoc.getString(SUBJECT);
        Date deadline = null;
        List<Object> attrs = new ArrayList<>();
        Object rawAttrs = messageDoc.get("msgFormatAttrs");

        if (rawAttrs instanceof List<?> msgFormatAttrs) {
            for (Object key : msgFormatAttrs) {
                if ("new Date()".equals(key)) {
                    attrs.add(SIMPLE_DATE_FORMAT__0.format(new Date()));
                } else if ("new Date()+1".equals(key)) {
                    Date nextDate = calculateDayIntervalLater(1);
                    attrs.add(String.format("%s tarihli saat %s",
                            SIMPLE_DATE_FORMAT__0.format(nextDate),
                            SIMPLE_DATE_FORMAT__7.format(nextDate)));
                    deadline = nextDate;
                } else if (key instanceof String dottedKey) {
                    Object value = resolveDottedValue(enrichedCrudObject, dottedKey);
                    if (value instanceof Number) {
                        NumberFormat nf = NumberFormat.getNumberInstance();
                        nf.setGroupingUsed(false);
                        value = nf.format(value);
                    }
                    attrs.add(value);
                }
            }
        }

        String content = null;
        byte[] attachment = null;
        if (messageDoc.get("contentQuery") instanceof Document fileQuery) {
            String gridfsDbName = fileQuery.getString(FORM_DB);
            String filename = fileQuery.getString("filename");
            String templateText = loadGridFsText(gridfsDbName, filename);
            content = MessageFormat.format(templateText, attrs.toArray());
            if (mailService != null) {
                attachment = mailService.createAttachment(messageDoc, gridfsDbName);
            }
        }

        return new EmailPreview(email, subject, content, deadline, attachment);
    }

    /**
     * Dispatches an email via {@link MailService}.
     */
    public void sendEmail(String to, String subject, String content, byte[] attachment) {
        if (to == null || to.isBlank()) {
            throw new EmailValidationException("missing_recipient", "Alıcı e-posta adresi zorunludur.");
        }
        if (subject == null || subject.isBlank()) {
            throw new EmailValidationException("missing_subject", "E-posta konusu zorunludur.");
        }
        if (content == null || content.isBlank()) {
            throw new EmailValidationException("missing_content", "E-posta içeriği zorunludur.");
        }
        try {
            mailService.sendMail(subject, content, to, attachment);
            LOGGER.info("Dispatched email to [{}] with subject [{}]", to, subject);
        } catch (MessagingException ex) {
            LOGGER.error("Failed to send email to [{}]", to, ex);
            throw new RuntimeException("E-posta gönderimi sırasında bir hata oluştu.", ex);
        }
    }

    /**
     * Resolves bulk recipient emails for {@code actions.emailToAll}.
     */
    public List<Map<String, String>> resolveBulkRecipients(
            Document actionsDoc,
            String dbName,
            String loginDb,
            String loginTable,
            Map<String, Object> tableFilter,
            String emailType) throws IOException {
        if (actionsDoc == null || !(actionsDoc.get(EMAIL_TO_ALL) instanceof Document objectEmail)) {
            throw new EmailValidationException("bulk_email_unconfigured", "Toplu e-posta yapılandırması bulunamadı.");
        }
        Code recipientCode = (Code) objectEmail.get("recipientListOfMembers_2");
        Document messageDoc = mongoDbUtil.findOne(CONFIG_DB, COLLECTION_SYSTEM_MESSAGES, new Document(CODE, emailType));
        if (messageDoc == null) {
            throw new EmailValidationException("email_template_not_found", "E-posta içeriği tanımlı değil.");
        }
        if (messageDoc.get("contentQuery") instanceof Document fileQuery) {
            loadGridFsText(fileQuery.getString(FORM_DB), fileQuery.getString("filename"));
        }

        Document commandResult = mongoDbUtil.runCommand(dbName, recipientCode.getCode(), tableFilter);
        List<Document> loginRecords = mongoDbUtil.find(
                loginDb,
                loginTable,
                Filters.in(MONGO_ID, commandResult.get(RETVAL)));

        List<Map<String, String>> recipients = new ArrayList<>();
        if (loginRecords != null) {
            for (Document rec : loginRecords) {
                Map<String, String> entry = new HashMap<>();
                entry.put(NAME, rec.get(NAME) != null ? rec.get(NAME).toString() : "");
                entry.put(EMAIL, rec.getString(EMAIL));
                recipients.add(entry);
            }
        }
        return Collections.unmodifiableList(recipients);
    }

    /**
     * Calculates a business-day deadline {@code dayInterval} days in the future (23:59:00),
     * skipping weekends and configured holidays.
     */
    public Date calculateDayIntervalLater(int dayInterval) {
        return calculateDayIntervalFrom(new Date(), dayInterval);
    }

    /** Package-private for deterministic unit testing. */
    Date calculateDayIntervalFrom(Date baseDate, int dayInterval) {
        Calendar cal = Calendar.getInstance();
        cal.setTime(baseDate);
        int remaining = dayInterval;
        while (remaining > 0) {
            remaining--;
            cal.add(Calendar.DAY_OF_YEAR, 1);
            while (cal.get(Calendar.DAY_OF_WEEK) == Calendar.SATURDAY
                    || cal.get(Calendar.DAY_OF_WEEK) == Calendar.SUNDAY
                    || HOLIDAYS_DD_MM.contains(
                            MessageFormat.format("{0}.{1}",
                                    cal.get(Calendar.DAY_OF_MONTH),
                                    cal.get(Calendar.MONTH) + 1))) {
                cal.add(Calendar.DAY_OF_YEAR, 1);
            }
        }
        cal.set(Calendar.HOUR_OF_DAY, 23);
        cal.set(Calendar.MINUTE, 59);
        cal.set(Calendar.SECOND, 0);
        cal.set(Calendar.MILLISECOND, 0);
        return cal.getTime();
    }

    private Document enrichCrudObject(FmsForm myForm, Map<String, Object> updateMap) {
        Document enriched = new Document();
        for (Map.Entry<String, Object> entry : updateMap.entrySet()) {
            String key = entry.getKey();
            Object val = entry.getValue();
            if (myForm != null && myForm.getField(key) != null) {
                if (myForm.getField(key).getMyconverter() instanceof BsonConverter && val instanceof String s) {
                    try {
                        enriched.put(key, Document.parse(s));
                    } catch (Exception e) {
                        enriched.put(key, val);
                    }
                } else if (val instanceof ObjectId && myForm.getField(key).getItemsAsMyItems() != null) {
                    Object obj = mongoDbUtil.findOne(
                            myForm.getDb(),
                            myForm.getField(key).getItemsAsMyItems().getTable(),
                            new Document(MONGO_ID, val));
                    enriched.put(key, obj);
                } else {
                    enriched.put(key, val);
                }
            } else {
                enriched.put(key, val);
            }
        }
        return enriched;
    }

    private Object resolveDottedValue(Map<String, Object> root, String dottedKey) {
        String[] subKeys = dottedKey.split("[.]");
        Object value = root;
        for (String subKey : subKeys) {
            if (value instanceof Map<?, ?> map) {
                value = map.get(subKey);
            } else {
                return null;
            }
        }
        return value;
    }

    private String loadGridFsText(String gridfsDbName, String filename) throws IOException {
        List<GridFSFile> gridFSFiles = mongoDbUtil.findFiles(gridfsDbName, filename);
        if (gridFSFiles == null || gridFSFiles.isEmpty()) {
            throw new EmailValidationException(
                    "email_file_not_found",
                    "E-posta şablon dosyası bulunamadı.");
        }
        GridFSFile fileMetadata = gridFSFiles.get(0);
        GridFSBucket gridFSBucket = mongoDbUtil.createGridFSConnection(gridfsDbName);
        StringWriter sw = new StringWriter();
        try (InputStream inputStream = gridFSBucket.openDownloadStream(fileMetadata.getObjectId());
             InputStreamReader reader = new InputStreamReader(inputStream, StandardCharsets.UTF_8)) {
            char[] buffer = new char[8192];
            int length;
            while ((length = reader.read(buffer)) != -1) {
                sw.write(buffer, 0, length);
            }
        }
        return sw.toString();
    }
}
