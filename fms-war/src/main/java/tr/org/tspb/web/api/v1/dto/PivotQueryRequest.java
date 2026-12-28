package tr.org.tspb.web.api.v1.dto;

import java.util.Map;

/**
 * Request payload for {@code POST /api/v1/forms/{projectKey}/{formKey}/pivot/query}.
 */
public class PivotQueryRequest {

    private Map<String, Object> zFilter;

    public PivotQueryRequest() {
    }

    public Map<String, Object> getZFilter() {
        return zFilter;
    }

    public void setZFilter(Map<String, Object> zFilter) {
        this.zFilter = zFilter;
    }
}
