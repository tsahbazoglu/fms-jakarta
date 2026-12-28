package tr.org.tspb.web.api.v1.dto;

import java.util.List;
import java.util.Map;

/**
 * Response envelope returned by {@code BulkUploadResource}.
 */
public class BulkUploadResponse {

    private String status;
    private String mode;
    private boolean dryRun;
    private int processedCount;
    private List<Map<String, Object>> rows;

    public BulkUploadResponse() {
    }

    public BulkUploadResponse(String status, String mode, boolean dryRun, int processedCount, List<Map<String, Object>> rows) {
        this.status = status;
        this.mode = mode;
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

    public String getMode() {
        return mode;
    }

    public void setMode(String mode) {
        this.mode = mode;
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

    public List<Map<String, Object>> getRows() {
        return rows;
    }

    public void setRows(List<Map<String, Object>> rows) {
        this.rows = rows;
    }
}
