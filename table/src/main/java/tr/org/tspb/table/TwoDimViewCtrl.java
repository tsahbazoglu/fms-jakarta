package tr.org.tspb.table;

import jakarta.faces.event.AjaxBehaviorEvent;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import tr.org.tspb.common.qualifier.MyQualifier;
import tr.org.tspb.common.qualifier.ViewerController;
import tr.org.tspb.constants.exceptions.NullNotExpectedException;
import tr.org.tspb.converter.base.MapConverter;
import tr.org.tspb.datamodel.dao.FmsForm;
import tr.org.tspb.datamodel.gui.FmsTableDataModel;
import tr.org.tspb.service.TableQueryService;
import tr.org.tspb.util.stereotype.MyController;

/**
 * Thin JSF managed bean bridge for read/search 2D table views.
 * Exposes only public UI methods and delegates all query/business logic to {@link TableQueryService}.
 *
 * @author Telman Şahbazoğlu
 */
@MyController
@MyQualifier(myEnum = ViewerController.twoDimViewCtrl)
public class TwoDimViewCtrl extends FmsTableView {

    private boolean editmode;
    private boolean assignToFieldQuery;
    private String assignToFormFieldQuery;
    private String assignQueryToFormKey;
    private MapConverter myMapConverter;
    private Map retrievedObject;

    public void valueChangeListenerTableSearch(AjaxBehaviorEvent event) {
        actionSearchObject();
    }

    public String actionSearchObject() {
        try {
            filterService.createTableFilterHistory(formService.getMyForm());
            ((FmsTableDataModel) getData()).initRowCount(findDataCount());
        } catch (NullNotExpectedException ignored) {
            // No-op when form/filter is not yet initialized
        }
        return null;
    }

    public String resetFilter() {
        filterService.getTableFilterHistory().clear();
        return actionSearchObject();
    }

    public MapConverter getMyMapConverter() {
        if (myMapConverter == null) {
            myMapConverter = new MapConverter();
        }
        return myMapConverter;
    }

    public Map getRetrievedObject() {
        return Collections.unmodifiableMap(retrievedObject);
    }

    public void setRetrievedObject(Map retrievedObject) {
        this.retrievedObject = retrievedObject;
    }

    public String getAssignToFormFieldQuery() {
        return assignToFormFieldQuery;
    }

    public void setAssignToFormFieldQuery(String assignToFormFieldQuery) {
        this.assignToFormFieldQuery = assignToFormFieldQuery;
    }

    public String getAssignQueryToFormKey() {
        return assignQueryToFormKey;
    }

    public void setAssignQueryToFormKey(String assignQueryToFormKey) {
        this.assignQueryToFormKey = assignQueryToFormKey;
    }

    public boolean isAssignToFieldQuery() {
        return assignToFieldQuery;
    }

    public void setAssignToFieldQuery(boolean assignToFieldQuery) {
        this.assignToFieldQuery = assignToFieldQuery;
    }

    public boolean isEditmode() {
        return editmode;
    }

    public void setEditmode(boolean editmode) {
        this.editmode = editmode;
    }

    @Override
    public List<Map> findLazyData(int startRow, int maxResults, Map sortMap)
            throws NullNotExpectedException {
        return tableQueryService.findLazyData(
                formService.getMyForm(),
                filterService.getTableFilterHistory(),
                startRow,
                maxResults,
                sortMap);
    }

    @Override
    public int findDataCount() throws NullNotExpectedException {
        FmsForm myForm = formService.getMyForm();
        boolean isAdminOrViewer = loginController.isUserInRole(
                myForm.getMyProject().getAdminAndViewerRole());
        return tableQueryService.findDataCount(
                myForm,
                filterService.getTableFilterHistory(),
                isAdminOrViewer);
    }
}
