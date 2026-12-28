package tr.org.tspb.web.api.v1.dto;

/**
 * Metadata for an exported file stored in the FMS export directory.
 */
public class ExportFileDto {

    private String name;
    private String downloadPath;
    private long sizeBytes;
    private String lastModified;

    public ExportFileDto() {
    }

    public ExportFileDto(String name, String downloadPath, long sizeBytes, String lastModified) {
        this.name = name;
        this.downloadPath = downloadPath;
        this.sizeBytes = sizeBytes;
        this.lastModified = lastModified;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getDownloadPath() {
        return downloadPath;
    }

    public void setDownloadPath(String downloadPath) {
        this.downloadPath = downloadPath;
    }

    public long getSizeBytes() {
        return sizeBytes;
    }

    public void setSizeBytes(long sizeBytes) {
        this.sizeBytes = sizeBytes;
    }

    public String getLastModified() {
        return lastModified;
    }

    public void setLastModified(String lastModified) {
        this.lastModified = lastModified;
    }
}
