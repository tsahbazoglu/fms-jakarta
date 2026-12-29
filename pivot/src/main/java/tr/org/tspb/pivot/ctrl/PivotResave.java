package tr.org.tspb.pivot.ctrl;

import static tr.org.tspb.constants.ProjectConstants.FORM;
import static tr.org.tspb.constants.ProjectConstants.MEMBER;
import static tr.org.tspb.constants.ProjectConstants.MONGO_ID;
import static tr.org.tspb.constants.ProjectConstants.MONGO_LDAP_UID;
import static tr.org.tspb.constants.ProjectConstants.NAME;
import static tr.org.tspb.constants.ProjectConstants.PERIOD;
import static tr.org.tspb.constants.ProjectConstants.TEMPLATE;
import static tr.org.tspb.constants.ProjectConstants.VALUE;
import tr.org.tspb.common.util.CustomOlapHashMap;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.Resource;
import jakarta.faces.model.SelectItem;
import jakarta.inject.Inject;
import org.bson.Document;
import org.bson.types.ObjectId;
import tr.org.tspb.common.pojo.CellMultiDimensionKey;
import tr.org.tspb.datamodel.dao.MyField;
import tr.org.tspb.datamodel.dao.FmsForm;
import tr.org.tspb.constants.ProjectConstants;
import tr.org.tspb.factory.qualifier.OgmCreatorQualifier;
import tr.org.tspb.service.FilterService;
import tr.org.tspb.factory.cp.OgmCreatorIntr;
import tr.org.tspb.service.PivotEngineService;
import tr.org.tspb.service.RepositoryService;
import tr.org.tspb.util.stereotype.MyController;

/**
 *
 * @author Telman Şahbazoğlu
 */
@MyController
public class PivotResave extends PivotImpl {

    @Inject
    protected FilterService filterService;

    @Inject
    @OgmCreatorQualifier
    private OgmCreatorIntr ogmCreator;

    @Resource(lookup = ProjectConstants.CUSTOM_RESOURCE_MONGO_URL)
    private String resourceMongoUrl;

    @Resource(lookup = ProjectConstants.CUSTOM_RESOURCE_MONGO_ADMIN_PSWD)
    private String resourceMongoAdminPswd;

    @Inject
    private RepositoryService repositoryService;

    @Inject
    private PivotEngineService pivotEngineService;

    private static final String SECINIZ = " seçiniz";
    private static final String DATA_BANK_TEMPLATE = "dataBankTemplate";

    private String[] resaveForm = {"B2", "B3", "C1", "C2", "D1", "D2", "H1",
        "H2", "H3", "H4", "H5", "F11"};
    private String resaveMemberStr;
    private int resavePeriodStartStr;
    private int resavePeriodEndStr;
    private String resaveTemplateStr;
    List<SelectItem> resaveAllPeriods;
    List<SelectItem> resaveAllTemplates;
    List<SelectItem> resaveForms;
    List<SelectItem> resaveMembers;

    //    
    protected Map<CellMultiDimensionKey, List<CustomOlapHashMap>> pivotData;

    public List<SelectItem> getResaveForms() {
        if (resaveForms == null) {
            resaveForms = new ArrayList<>();
            //
            resaveForms.add(new SelectItem("B2", "B2 : İnternet İşlemleri"));
            resaveForms.add(new SelectItem("D1",
                    "D1 : Personel Sayısı - Departman"));
            resaveForms.add(new SelectItem("H3", "H3 : Bilanço Detay"));
            //
            resaveForms.
                    add(new SelectItem("B3", "B3 : Çağrı Merkezi İşlemleri"));
            resaveForms.add(new SelectItem("D2", "D2 : Personel Sayısı - Yaş"));
            resaveForms.add(new SelectItem("H4", "H4 : Gelir Tablosu Detay"));
            //
            resaveForms.
                    add(new SelectItem("C1", "C1 : İşlem Hacmi - Yatırımcı"));
            resaveForms.add(new SelectItem("H1", "H1 : Bilanço Özet"));
            resaveForms.add(new SelectItem("H5", "H5 : Bilanço TCMB Bildirimi"));
            //
            resaveForms.
                    add(new SelectItem("C2", "C2 : İşlem Hacmi - Departman"));
            resaveForms.add(new SelectItem("H2", "H2 : Gelir Tablosu Özet"));
            resaveForms.add(new SelectItem("F11", "F11Varlık Yönetimi (PYS)"));
        }
        return Collections.unmodifiableList(resaveForms);
    }

    public List<SelectItem> getResaveAllTemplates() {
        if (resaveAllTemplates == null) {
            resaveAllTemplates = new ArrayList<>();
            for (Document object : pivotEngineService.findResaveTemplates()) {
                resaveAllTemplates.add(new SelectItem(object.get(MONGO_ID).
                        toString(), (String) object.get(NAME)));
            }
        }
        return Collections.unmodifiableList(resaveAllTemplates);
    }

    public List<SelectItem> getResaveMembers() {
        if (resaveMembers == null) {
            resaveMembers = new ArrayList<>();
            resaveMembers.add(new SelectItem("none", "Lütfen Seçiniz ..."));
            for (Document object : pivotEngineService.findResaveMembers(
                    baseService.getReportProperties().loginFormKey)) {
                resaveMembers.add(new SelectItem(object.get(MONGO_ID).
                        toString(),
                        String.format("%s - %s", object.get(MONGO_LDAP_UID),
                                object.get(NAME))));
            }
        }
        return Collections.unmodifiableList(resaveMembers);
    }

    public List<SelectItem> getResaveAllPeriods() {
        if (resaveAllPeriods == null) {
            resaveAllPeriods = new ArrayList<>();
            for (Document object : pivotEngineService.findResavePeriods()) {
                resaveAllPeriods.add(new SelectItem(
                        ((Number) object.get(VALUE)).intValue(),
                        (String) object.get(NAME)));
            }
        }
        return Collections.unmodifiableList(resaveAllPeriods);
    }

    @PostConstruct
    public void init() {

    }

    /**
     *
     * @param key
     * @param value
     */
    public void putSearchObjectValue(String key, ObjectId value) {
        getFilter().
                put(key, value);

    }

    public String saveAgainAll() {
        try {
            reSaveAll();
        } catch (Exception ex) {
            logger.error("error occured", ex);
        }
        return null;
    }

    public String reSaveAll() throws Exception {
        String[] forms = resaveForm;
        Map<ObjectId, String> cacheMapMember = pivotEngineService.loadCommonNameCache(MEMBER);

        for (String form : forms) {
            FmsForm myForm = ogmCreator
                    .getMyFormLarge(null, "graph", new Document(FORM, form),
                            getFilter(), loginController.getRoleMap(),
                            loginController.getLoggedUserDetail());

            List<Document> orgStatusList = pivotEngineService.findResaveOrgStatuses(
                    resavePeriodStartStr, resavePeriodEndStr,
                    resaveTemplateStr, resaveMemberStr, cacheMapMember);

            int i = 0;
            String loginFkField = formService.getMyForm().getLoginFkField();

            for (Document organizationStatus : orgStatusList) {
                ObjectId memberID = (ObjectId) organizationStatus.get(loginFkField);
                ObjectId periodID = (ObjectId) organizationStatus.get(PERIOD);
                ObjectId templateID = (ObjectId) organizationStatus.get(TEMPLATE);

                Document member = pivotEngineService.findCommonByFormAndId(loginFkField, memberID);
                Document period = pivotEngineService.findCommonByFormAndId(PERIOD, periodID);
                Document template = pivotEngineService.findTemplateById(templateID);

                logger.info(String.valueOf(i++).
                        concat(" : ").
                        concat(period != null ? period.getString(NAME) : "").
                        concat(" : ").
                        concat(template != null ? template.getString(NAME) : "").
                        concat(" : ").
                        concat(form).
                        concat(" - ").
                        concat(member != null ? member.getString(NAME) : ""));

                putSearchObjectValue(MEMBER, memberID);
                putSearchObjectValue(PERIOD, periodID);
                putSearchObjectValue(TEMPLATE, templateID);

                filterService.initSearchMap(memberID, periodID, templateID, myForm);

                if (!myForm.getFieldsKeySet().contains(TEMPLATE)) {
                    removeFilterAttr(TEMPLATE);
                }

                createDimensionIksIgrek(myForm);

                pivotData = dataService.createPivotData(myForm, cellControl,
                        getIksDimension(), getIgrekDimension(),
                        getMapOfMeasureField());

                calcService.createPivotCalcData(pivotData, true, true, myForm,
                        getFilter());

                pivotEngineService.persistResaveCells(
                        myForm, pivotData, loginFkField, memberID, periodID, templateID);
            }
        }
        return null;
    }

    public String saveObject() throws Exception {
        FmsForm myForm = formService.getMyForm();
        calcService.createPivotCalcData(pivotData, true, true, myForm, getFilter());

        Map<String, Object> autosetSourceValues = new HashMap<>();
        for (MyField myField : myForm.getAutosetFields()) {
            autosetSourceValues.put(myField.getField(), getSearchObjectValue(myField.getKey()));
        }

        pivotEngineService.persistPivotCells(
                myForm,
                pivotData,
                autosetSourceValues,
                loginController.getLoggedUserDetail().getUsername(),
                loginController.isUserInRole(myForm.getMyProject().getAdminRole()),
                loginController.getLoggedUserDetail().getDbo().getObjectId());

        repositoryService.runEventPostSave(new Document(getFilter()), myForm, null);
        return null;
    }

    public String[] getResaveForm() {
        return resaveForm;
    }

    public void setResaveForm(String[] resaveForm) {
        this.resaveForm = resaveForm;
    }

    public String getResaveMemberStr() {
        return resaveMemberStr;
    }

    public void setResaveMemberStr(String resaveMemberStr) {
        this.resaveMemberStr = resaveMemberStr;
    }

    public int getResavePeriodEndStr() {
        return resavePeriodEndStr;
    }

    public void setResavePeriodEndStr(int resavePeriodEndStr) {
        this.resavePeriodEndStr = resavePeriodEndStr;
    }

    public String getResaveTemplateStr() {
        return resaveTemplateStr;
    }

    public void setResaveTemplateStr(String resaveTemplateStr) {
        this.resaveTemplateStr = resaveTemplateStr;
    }

    public int getResavePeriodStr() {
        return resavePeriodStartStr;
    }

    public void setResavePeriodStr(int resavePeriodStr) {
        this.resavePeriodStartStr = resavePeriodStr;
    }

    @Override
    public Document getFilter() {
        throw new UnsupportedOperationException("Not supported yet."); //To change body of generated methods, choose Tools | Templates.
    }

}
