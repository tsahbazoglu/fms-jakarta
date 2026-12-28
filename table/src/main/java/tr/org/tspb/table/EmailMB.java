package tr.org.tspb.table;

import static tr.org.tspb.constants.ProjectConstants.*;

import jakarta.faces.model.SelectItem;
import jakarta.inject.Inject;
import java.io.IOException;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.bson.Document;
import org.slf4j.Logger;
import tr.org.tspb.common.qualifier.MyQualifier;
import tr.org.tspb.common.qualifier.ViewerController;
import tr.org.tspb.common.services.BaseService;
import tr.org.tspb.constants.exceptions.NullNotExpectedException;
import tr.org.tspb.datamodel.dao.MyMap;
import tr.org.tspb.service.EmailNotificationService;
import tr.org.tspb.service.FilterService;
import tr.org.tspb.service.FormService;
import tr.org.tspb.util.service.DlgCtrl;
import tr.org.tspb.util.stereotype.MyController;

/**
 * Thin JSF bridge bean delegating email template listing, preview rendering,
 * business-day calculation, and mail dispatch to {@link EmailNotificationService}.
 *
 * @author Telman Şahbazoğlu
 */
@MyController
@MyQualifier(myEnum = ViewerController.emailMB)
public class EmailMB implements Serializable {

    private static final long serialVersionUID = 1L;
    private static final String SUBJECT = EmailNotificationService.SUBJECT;
    private static final String DEADLINE = EmailNotificationService.DEADLINE;

    @Inject
    protected Logger logger;

    @Inject
    private FormService formService;

    @Inject
    private EmailNotificationService emailNotificationService;

    @Inject
    private DlgCtrl dialogController;

    @Inject
    protected FilterService filterService;

    @Inject
    protected BaseService baseService;

    private Map emailData = new HashMap();
    private MyMap crudObject;
    private Map transparentProperties = new HashMap();

    public void init(MyMap crudObject) {
        this.crudObject = crudObject;
    }

    public Map getTransparentProperties() {
        return transparentProperties;
    }

    public void setTransparentProperties(Map transparentProperties) {
        this.transparentProperties = transparentProperties;
    }

    public Map getEmailData() {
        return Collections.unmodifiableMap(emailData);
    }

    public void setEmailData(Map emailData) {
        this.emailData = emailData;
    }

    public List<SelectItem> getEmailTypes() {
        List<SelectItem> list = new ArrayList<>();
        list.add(new SelectItem(EmailNotificationService.PLEASE_SELECT, "Lütfen Seçiniz ..."));

        Document actionsDoc = formService != null && formService.getMyForm() != null
                ? (Document) formService.getMyForm().getActions()
                : null;
        for (EmailNotificationService.EmailTypeOption opt : emailNotificationService.listEmailTypes(actionsDoc)) {
            list.add(new SelectItem(opt.getValue(), opt.getLabel()));
        }
        return list;
    }

    public String gonder(MyMap crudObject) {
        try {
            String subject = emailData.get(SUBJECT) != null ? emailData.get(SUBJECT).toString() : null;
            String content = emailData.get("content") != null ? emailData.get("content").toString() : null;
            String email = emailData.get(EMAIL) != null ? emailData.get(EMAIL).toString() : null;
            byte[] attachment = (byte[]) emailData.get("attachment");

            emailNotificationService.sendEmail(email, subject, content, attachment);
        } catch (Exception ex) {
            logger.error("Failed to send email from EmailMB", ex);
        }
        return null;
    }

    public String actionEmail() throws IOException, Exception {
        String emailType = (String) transparentProperties.get("emailType");
        Document actionsDoc = (Document) formService.getMyForm().getActions();

        EmailNotificationService.EmailPreview preview = emailNotificationService.buildPreview(
                formService.getMyForm(),
                actionsDoc,
                formService.getMyForm().getDb(),
                crudObject,
                emailType);

        emailData.put(EMAIL, preview.getTo());
        emailData.put(SUBJECT, preview.getSubject());
        emailData.put("content", preview.getContent());
        emailData.put("attachment", preview.getAttachment());
        if (preview.getDeadline() != null) {
            emailData.put(DEADLINE, preview.getDeadline());
        }

        dialogController.showPopup("Email Önizleme", "dummy", "emailPreview");
        return null;
    }

    public Date calculateDayIntervalLater(int dayInterval) {
        return emailNotificationService.calculateDayIntervalLater(dayInterval);
    }

    public String gonder() {
        gonder(crudObject);
        return null;
    }

    public void localSendEmailToAll() throws NullNotExpectedException, IOException {
        Document actionsDoc = (Document) formService.getMyForm().getActions();
        String emailType = (String) getTransparentProperties().get("emailType");

        List<Map<String, String>> recipients = emailNotificationService.resolveBulkRecipients(
                actionsDoc,
                formService.getMyForm().getDb(),
                baseService.getLoginDB(),
                baseService.getLoginTable(),
                filterService.getTableFilterCurrent(),
                emailType);

        for (Map<String, String> loginRecord : recipients) {
            logger.info(String.format("%50s : %s", loginRecord.get(NAME), loginRecord.get(EMAIL)));
        }
    }
}
