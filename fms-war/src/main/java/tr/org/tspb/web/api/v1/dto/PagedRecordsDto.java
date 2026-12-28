package tr.org.tspb.web.api.v1.dto;

import java.util.List;
import java.util.Map;

/**
 * Paginated list of dynamic form records returned by
 * {@code GET /api/v1/forms/{projectKey}/{formKey}/records}.
 */
public class PagedRecordsDto {

    private String projectKey;
    private String formKey;
    private int skip;
    private int limit;
    private long total;
    private List<Map<String, Object>> items;

    public PagedRecordsDto() {
    }

    public PagedRecordsDto(
            String projectKey,
            String formKey,
            int skip,
            int limit,
            long total,
            List<Map<String, Object>> items) {
        this.projectKey = projectKey;
        this.formKey = formKey;
        this.skip = skip;
        this.limit = limit;
        this.total = total;
        this.items = items;
    }

    public String getProjectKey() {
        return projectKey;
    }

    public void setProjectKey(String projectKey) {
        this.projectKey = projectKey;
    }

    public String getFormKey() {
        return formKey;
    }

    public void setFormKey(String formKey) {
        this.formKey = formKey;
    }

    public int getSkip() {
        return skip;
    }

    public void setSkip(int skip) {
        this.skip = skip;
    }

    public int getLimit() {
        return limit;
    }

    public void setLimit(int limit) {
        this.limit = limit;
    }

    public long getTotal() {
        return total;
    }

    public void setTotal(long total) {
        this.total = total;
    }

    public List<Map<String, Object>> getItems() {
        return items;
    }

    public void setItems(List<Map<String, Object>> items) {
        this.items = items;
    }
}
