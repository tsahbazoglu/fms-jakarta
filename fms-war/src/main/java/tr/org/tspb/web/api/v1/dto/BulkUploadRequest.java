package tr.org.tspb.web.api.v1.dto;

import java.util.List;
import java.util.Map;

/**
 * JSON request payload for {@code POST /api/v1/forms/{projectKey}/{formKey}/bulk-upload}.
 */
public class BulkUploadRequest {

    private String mode;
    private List<String> matchKeys;
    private boolean dryRun;
    private Map<String, Object> mergeDefaults;
    private List<Map<String, Object>> rows;

    public BulkUploadRequest() {
    }

    public String getMode() {
        return mode;
    }

    public void setMode(String mode) {
        this.mode = mode;
    }

    public List<String> getMatchKeys() {
        return matchKeys;
    }

    public void setMatchKeys(List<String> matchKeys) {
        this.matchKeys = matchKeys;
    }

    public boolean isDryRun() {
        return dryRun;
    }

    public void setDryRun(boolean dryRun) {
        this.dryRun = dryRun;
    }

    public Map<String, Object> getMergeDefaults() {
        return mergeDefaults;
    }

    public void setMergeDefaults(Map<String, Object> mergeDefaults) {
        this.mergeDefaults = mergeDefaults;
    }

    public List<Map<String, Object>> getRows() {
        return rows;
    }

    public void setRows(List<Map<String, Object>> rows) {
        this.rows = rows;
    }
}
