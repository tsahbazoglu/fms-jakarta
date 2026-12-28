package tr.org.tspb.web.api.v1.dto;

import java.util.List;

/**
 * Result envelope returned after parsing or importing {@code imimTuik} records.
 */
public class TuikImportResultDto {

    private String status;
    private boolean dryRun;
    private int processedCount;
    private List<TuikRowDto> rows;

    public TuikImportResultDto() {
    }

    public TuikImportResultDto(String status, boolean dryRun, int processedCount, List<TuikRowDto> rows) {
        this.status = status;
        this.dryRun = dryRun;
        this.processedCount = processedCount;
        this.rows = rows;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public boolean isDryRun() {
        return dryRun;
    }

    public void setDryRun(boolean dryRun) {
        this.dryRun = dryRun;
    }

    public int getProcessedCount() {
        return processedCount;
    }

    public void setProcessedCount(int processedCount) {
        this.processedCount = processedCount;
    }

    public List<TuikRowDto> getRows() {
        return rows;
    }

    public void setRows(List<TuikRowDto> rows) {
        this.rows = rows;
    }
}
