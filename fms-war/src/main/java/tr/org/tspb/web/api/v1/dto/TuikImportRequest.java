package tr.org.tspb.web.api.v1.dto;

import java.util.List;

/**
 * JSON request payload for {@code POST /api/v1/imports/imim-tuik}.
 */
public class TuikImportRequest {

    private String db;
    private String table;
    private String formKey;
    private boolean dryRun;
    private List<TuikRowDto> rows;

    public TuikImportRequest() {
    }

    public String getDb() {
        return db;
    }

    public void setDb(String db) {
        this.db = db;
    }

    public String getTable() {
        return table;
    }

    public void setTable(String table) {
        this.table = table;
    }

    public String getFormKey() {
        return formKey;
    }

    public void setFormKey(String formKey) {
        this.formKey = formKey;
    }

    public boolean isDryRun() {
        return dryRun;
    }

    public void setDryRun(boolean dryRun) {
        this.dryRun = dryRun;
    }

    public List<TuikRowDto> getRows() {
        return rows;
    }

    public void setRows(List<TuikRowDto> rows) {
        this.rows = rows;
    }
}
