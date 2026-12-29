package tr.org.tspb.table;

import tr.org.tspb.datamodel.gui.FmsOnFlyData;
import tr.org.tspb.common.services.AppScopeSrvCtrl;
import tr.org.tspb.common.services.LoginController;
import tr.org.tspb.constants.exceptions.NullNotExpectedException;
import tr.org.tspb.common.qualifier.MyLoginQualifier;
import java.io.Serializable;
import java.text.MessageFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TimeZone;
import jakarta.faces.application.FacesMessage;
import jakarta.faces.application.FacesMessage.Severity;
import jakarta.faces.context.FacesContext;
import jakarta.faces.event.ValueChangeEvent;
import jakarta.faces.model.SelectItem;
import jakarta.inject.Inject;
import org.bson.Document;
import org.primefaces.model.FilterMeta;
import org.primefaces.model.LazyDataModel;
import org.primefaces.model.SortMeta;
import org.slf4j.Logger;
import static tr.org.tspb.constants.ProjectConstants.*;
import tr.org.tspb.datamodel.dao.MyField;
import tr.org.tspb.datamodel.dao.FmsForm;
import tr.org.tspb.datamodel.pojo.ComponentType;
import tr.org.tspb.service.FilterService;
import tr.org.tspb.common.services.BaseService;
import tr.org.tspb.service.FormService;
import tr.org.tspb.service.TableQueryService;
import tr.org.tspb.util.service.DlgCtrl;

/**
 *
 * @author Telman Şahbazoğlu
 */
public abstract class AbstractViewer implements FmsOnFlyData, Serializable {

    @Inject
    protected Logger logger;

    @Inject
    protected TableQueryService tableQueryService;

    @Inject
    protected AppScopeSrvCtrl uysApplicationMB;

    @Inject
    @MyLoginQualifier
    protected LoginController loginController;

    @Inject
    protected BaseService baseService;

    @Inject
    protected DlgCtrl dialogController;

    @Inject
    protected FilterService filterService;

    @Inject
    protected FormService formService;

    private static final String NOT_SUPPORTED_YET = "Not supported yet.";

    private String selectedFieldKey;
    private LazyDataModel<Map> data;
    private MyField selectedField;

    public List<String> createFormMsg(FmsForm myForm) {
        return tableQueryService.createFormMessages(myForm, filterService.getTableFilterCurrent());
    }

    public LazyDataModel<Map> getData() {
        return data;
    }

    public void setData(LazyDataModel<Map> data) {
        this.data = data;
    }

    public void refreshData1(final List list) throws NullNotExpectedException {

        data = new LazyDataModel<Map>() {

            boolean calculatedRowCount;
            int rowCount;

            @Override
            public List<Map> load(int first, int pageSize,
                    Map<String, SortMeta> sortBy,
                    Map<String, FilterMeta> filterBy) {
                return tableQueryService.wrapDocuments(formService.getMyForm(), list);
            }

            @Override
            public Map getRowData(String rowKey) {
                return AbstractViewer.this.retriveRowData(rowKey);
            }

            @Override
            public String getRowKey(Map object) {
                return object.get(MONGO_ID).
                        toString();
            }

            @Override
            public int getRowCount() {
                return list.size();
            }

            @Override
            public int count(Map<String, FilterMeta> map) {
                throw new UnsupportedOperationException("Not supported yet."); //To change body of generated methods, choose Tools | Templates.
            }
        };
    }

    @Override
    public Map retriveRowData(String rowKey) {
        return tableQueryService.findRowByKey(formService.getMyForm(), rowKey);
    }

    public String getInputText() {
        return ComponentType.inputText.name();
    }

    public String getInputNumber() {
        return ComponentType.inputNumber.name();
    }

    public String getInputFile() {
        return ComponentType.inputFile.name();
    }

    public String getInputTextarea() {
        return ComponentType.inputTextarea.name();
    }

    public String getInputMask() {
        return ComponentType.inputMask.name();
    }

    public String getInputDate() {
        return ComponentType.inputDate.name();
    }

    public String getAutoComplete() {
        return "autoComplete";
    }

    public String getPickList() {
        return ComponentType.pickList.name();
    }

    public String getChips() {
        return ComponentType.chips.name();
    }

    public String getSelectOneMenu() {
        return ComponentType.selectOneMenu.name();
    }

    public String getSelectManyListbox() {
        return ComponentType.selectManyListbox.name();
    }

    public String getSelectOneRadio() {
        return ComponentType.selectOneRadio.name();
    }

    public String getSelectBooleanCheckbox() {
        return ComponentType.selectBooleanCheckbox.name();
    }

    public String getInputPhone() {
        return ComponentType.inputPhone.name();
    }

    public void setUysApplicationMB(AppScopeSrvCtrl uysApplicationMB) {
        this.uysApplicationMB = uysApplicationMB;
    }

    public String getSelectedFieldKey() {
        return selectedFieldKey;
    }

    public void setSelectedFieldKey(String selectedFieldKey) {
        this.selectedFieldKey = selectedFieldKey;
    }

    public TimeZone getTimeZone() {
        return java.util.TimeZone.getDefault();
    }

    public List<SelectItem> getEmailOptions() {
        List<SelectItem> selectItems = new ArrayList<>();
        selectItems.add(new SelectItem(null, SELECT_PLEASE));
        selectItems.add(new SelectItem(null, "Last Date"));
        selectItems.add(new SelectItem(null, "Last Week"));
        selectItems.add(new SelectItem(null, "Last Month"));
        return selectItems;
    }

    public void valueChangeListenerTelman(ValueChangeEvent event) {
        selectedFieldKey = (String) event.getNewValue();
    }

    public void putSessionMB(String mbName, Object objectMB) {
        FacesContext.getCurrentInstance().
                getExternalContext().
                getSessionMap().
                put(mbName, objectMB);
    }

    public void showOKMessage(String okMessage) {
        addMessage(null, MessageFormat.format("{0}", okMessage),
                okMessage,
                FacesMessage.SEVERITY_INFO);
    }

    public void showNOKMessage(String nokMessage) {
        addMessage(null, MessageFormat.format("{0}", nokMessage),
                nokMessage,
                FacesMessage.SEVERITY_ERROR);
    }

    public void addMessage(String componentId, String summary, String message,
            Severity severity) {
        FacesContext.getCurrentInstance().
                addMessage(componentId, new FacesMessage(severity, summary,
                        message));
    }

    public Object getSearchObjectValue(String key) {
        return filterService.getTableFilterCurrent().
                get(key);
    }

    public void putSearchObjectValue(String key, Serializable value) {
        filterService.getTableFilterCurrent().
                put(key, value);
    }

    public void removeSearchObjectKey(String key) {
        filterService.getTableFilterCurrent().
                remove(key);
    }

    public Document getSearchObjectAsDbo() {
        return new Document(filterService.getTableFilterCurrent());
    }

    public MyField getSelectedField() {
        return selectedField;
    }

    public void setSelectedField(MyField selectedField) {
        this.selectedField = selectedField;
    }

    @Override
    public void warn(String clazzName, String errMsg, Exception ex) {
        logger.warn(errMsg, ex);
    }

}
