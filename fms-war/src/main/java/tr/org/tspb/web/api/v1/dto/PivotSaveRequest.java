package tr.org.tspb.web.api.v1.dto;

import java.util.List;
import java.util.Map;

/**
 * Request payload for {@code PUT /api/v1/forms/{projectKey}/{formKey}/pivot/cells}.
 */
public class PivotSaveRequest {

    private Map<String, Object> zFilter;
    private List<Map<String, Object>> cells;

    public PivotSaveRequest() {
    }

    public Map<String, Object> getZFilter() {
        return zFilter;
    }

    public void setZFilter(Map<String, Object> zFilter) {
        this.zFilter = zFilter;
    }

    public List<Map<String, Object>> getCells() {
        return cells;
    }

    public void setCells(List<Map<String, Object>> cells) {
        this.cells = cells;
    }
}
