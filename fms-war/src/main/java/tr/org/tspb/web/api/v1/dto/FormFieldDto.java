package tr.org.tspb.web.api.v1.dto;

import java.util.List;
import java.util.Map;

/**
 * Field definition metadata inside a {@link FormDefinitionDto}.
 */
public class FormFieldDto {

    private String key;
    private String name;
    private String rawName;
    private String shortName;
    private String componentType;
    private String valueType;
    private int order;
    private Integer width;
    private boolean required;
    private boolean readonly;
    private boolean rendered;
    private String mask;
    private String datePattern;
    private String description;
    private String fieldNote;
    private String ndAxis;
    private String ndType;
    private Object defaultValue;
    private String lookupDb;
    private String lookupCollection;
    private List<String> lookupViewFields;
    private Map<String, String> staticOptions;

    public FormFieldDto() {
    }

    public String getKey() {
        return key;
    }

    public void setKey(String key) {
        this.key = key;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getRawName() {
        return rawName;
    }

    public void setRawName(String rawName) {
        this.rawName = rawName;
    }

    public String getShortName() {
        return shortName;
    }

    public void setShortName(String shortName) {
        this.shortName = shortName;
    }

    public String getComponentType() {
        return componentType;
    }

    public void setComponentType(String componentType) {
        this.componentType = componentType;
    }

    public String getValueType() {
        return valueType;
    }

    public void setValueType(String valueType) {
        this.valueType = valueType;
    }

    public int getOrder() {
        return order;
    }

    public void setOrder(int order) {
        this.order = order;
    }

    public Integer getWidth() {
        return width;
    }

    public void setWidth(Integer width) {
        this.width = width;
    }

    public boolean isRequired() {
        return required;
    }

    public void setRequired(boolean required) {
        this.required = required;
    }

    public boolean isReadonly() {
        return readonly;
    }

    public void setReadonly(boolean readonly) {
        this.readonly = readonly;
    }

    public boolean isRendered() {
        return rendered;
    }

    public void setRendered(boolean rendered) {
        this.rendered = rendered;
    }

    public String getMask() {
        return mask;
    }

    public void setMask(String mask) {
        this.mask = mask;
    }

    public String getDatePattern() {
        return datePattern;
    }

    public void setDatePattern(String datePattern) {
        this.datePattern = datePattern;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public String getFieldNote() {
        return fieldNote;
    }

    public void setFieldNote(String fieldNote) {
        this.fieldNote = fieldNote;
    }

    public String getNdAxis() {
        return ndAxis;
    }

    public void setNdAxis(String ndAxis) {
        this.ndAxis = ndAxis;
    }

    public String getNdType() {
        return ndType;
    }

    public void setNdType(String ndType) {
        this.ndType = ndType;
    }

    public Object getDefaultValue() {
        return defaultValue;
    }

    public void setDefaultValue(Object defaultValue) {
        this.defaultValue = defaultValue;
    }

    public String getLookupDb() {
        return lookupDb;
    }

    public void setLookupDb(String lookupDb) {
        this.lookupDb = lookupDb;
    }

    public String getLookupCollection() {
        return lookupCollection;
    }

    public void setLookupCollection(String lookupCollection) {
        this.lookupCollection = lookupCollection;
    }

    public List<String> getLookupViewFields() {
        return lookupViewFields;
    }

    public void setLookupViewFields(List<String> lookupViewFields) {
        this.lookupViewFields = lookupViewFields;
    }

    public Map<String, String> getStaticOptions() {
        return staticOptions;
    }

    public void setStaticOptions(Map<String, String> staticOptions) {
        this.staticOptions = staticOptions;
    }
}
