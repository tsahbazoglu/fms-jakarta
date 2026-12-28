package tr.org.tspb.table;

import static tr.org.tspb.constants.ProjectConstants.MESSAGE_DIALOG;
import static tr.org.tspb.constants.ProjectConstants.MULTIPLE;

import jakarta.inject.Inject;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.bson.Document;
import tr.org.tspb.constants.exceptions.NullNotExpectedException;
import tr.org.tspb.converter.base.SelectOneStringConverter;
import tr.org.tspb.datamodel.dao.FmsForm;
import tr.org.tspb.datamodel.dao.MyField;
import tr.org.tspb.datamodel.gui.FmsTableDataModel;
import tr.org.tspb.outsider.intr.EsignDoor;
import tr.org.tspb.service.TableQueryService;

/**
 * Thin JSF base bridge for 2D table views.
 * Contains only public UI lifecycle methods and delegates all data/column logic to {@link TableQueryService}.
 *
 * @author Telman Şahbazoğlu
 */
public abstract class FmsTableView extends AbstractViewer {

    @Inject
    protected TableQueryService tableQueryService;

    @Inject
    private EsignDoor esignDoor;

    private List<MyField> objectsColumnDataModel = new ArrayList<>();

    public List<MyField> getObjectsColumnDataModel() {
        return Collections.unmodifiableList(objectsColumnDataModel);
    }

    public void drawGUI(FmsForm myForm) throws Exception {
        drawGUI(myForm, filterService.getBaseFilterCurrent());
    }

    public void drawGUI(FmsForm myForm, Document filter) throws Exception {
        if (myForm == null || myForm.getKey() == null
                || SelectOneStringConverter.NULL_VALUE.equals(myForm.getKey())) {
            throw new NullNotExpectedException("myForm = null");
        }

        TableQueryService.LevelTwoAccessResult accessResult = tableQueryService.evaluateLevelTwoAccess(myForm);
        if (accessResult.infoMessage() != null) {
            dialogController.showPopupInfo(accessResult.infoMessage(), MESSAGE_DIALOG);
        }
        if (accessResult.blocked()) {
            return;
        }

        if (myForm.getFieldsKeySet() == null) {
            throw new NullNotExpectedException("form fields = null");
        }
        if (myForm.getDb() == null) {
            throw new NullNotExpectedException("db attribute is resolved to null");
        }

        this.objectsColumnDataModel = tableQueryService.resolveVisibleColumns(
                myForm, role -> loginController.isUserInRole(role));

        setData(new FmsTableDataModel(this));
        esignDoor.initEsignCtrlV2(formService.getMyForm(), null, MULTIPLE);
    }
}
