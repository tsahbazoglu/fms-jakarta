package tr.org.tspb.web.service;

import static tr.org.tspb.constants.ProjectConstants.FORM_KEY;
import static tr.org.tspb.constants.ProjectConstants.PATH_UYS_EXPORT;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;
import org.bson.Document;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tr.org.tspb.util.qualifier.KeepOpenQualifier;
import tr.org.tspb.util.tools.MongoDbUtilIntr;
import tr.org.tspb.web.api.ApiException;
import tr.org.tspb.web.api.v1.dto.ExportFileDto;

/**
 * Stateless, JSF-free service for listing and deleting exported files safely
 * (with path-traversal protection).
 * <p>
 * Shared by both {@code ExportFileResource} (REST API) and {@code MainFrame} (JSF bridge).
 */
@ApplicationScoped
public class ExportFileService {

    private static final Logger LOGGER = LoggerFactory.getLogger(ExportFileService.class);

    public static final String DEFAULT_EXPORT_DIR = "/tmp/fms/download";
    private static final String DOWNLOAD_PREFIX = "uysexport/";

    @Inject
    @KeepOpenQualifier
    private MongoDbUtilIntr mongoDbUtil;

    private final Path overrideBaseDir;

    public ExportFileService() {
        this.overrideBaseDir = null;
    }

    /** Package-private constructor for unit testing against a temporary directory. */
    ExportFileService(Path overrideBaseDir) {
        this.overrideBaseDir = overrideBaseDir;
    }

    public List<ExportFileDto> listExportFiles() {
        Path baseDir = resolveExportDirectory();
        try {
            if (!Files.exists(baseDir)) {
                Files.createDirectories(baseDir);
            }
            if (!Files.isDirectory(baseDir) || !Files.isReadable(baseDir)) {
                LOGGER.error("Export directory [{}] is not a readable directory", baseDir);
                throw ApiException.internalError(
                        "export_dir_unreadable",
                        "Dışa aktarılan dosyalar listelenirken bir hata oluştu.",
                        null);
            }

            List<ExportFileDto> files = new ArrayList<>();
            try (Stream<Path> stream = Files.list(baseDir)) {
                stream.filter(Files::isRegularFile)
                        .sorted(Comparator.comparing(p -> p.getFileName().toString()))
                        .forEach(p -> {
                            String name = p.getFileName().toString();
                            String encoded = URLEncoder.encode(name, StandardCharsets.UTF_8);
                            long size = 0L;
                            String modified = null;
                            try {
                                size = Files.size(p);
                                modified = Instant.ofEpochMilli(Files.getLastModifiedTime(p).toMillis()).toString();
                            } catch (IOException ignored) {
                            }
                            files.add(new ExportFileDto(name, DOWNLOAD_PREFIX + encoded, size, modified));
                        });
            }
            return files;
        } catch (ApiException ex) {
            throw ex;
        } catch (Exception ex) {
            LOGGER.error("Failed to list export files in [{}]", baseDir, ex);
            throw ApiException.internalError(
                    "export_list_failed",
                    "Dışa aktarılan dosyalar listelenirken bir hata oluştu.",
                    ex);
        }
    }

    public void deleteExportFile(String fileName) {
        if (fileName == null || fileName.isBlank()) {
            throw ApiException.badRequest("invalid_filename", "Dosya adı zorunludur.");
        }
        String trimmed = fileName.trim();
        if (trimmed.contains("/") || trimmed.contains("\\") || trimmed.contains("..")) {
            throw ApiException.badRequest("invalid_filename", "Geçersiz dosya adı.");
        }

        Path baseDir = resolveExportDirectory().toAbsolutePath().normalize();
        Path target = baseDir.resolve(trimmed).normalize();
        if (!target.startsWith(baseDir) || target.equals(baseDir)) {
            throw ApiException.badRequest("invalid_filename", "Geçersiz dosya adı.");
        }

        if (!Files.exists(target) || !Files.isRegularFile(target)) {
            throw ApiException.notFound("export_file_not_found", "Silinecek dosya bulunamadı.");
        }

        try {
            Files.delete(target);
            LOGGER.info("Deleted export file [{}]", target);
        } catch (IOException ex) {
            LOGGER.error("Failed to delete export file [{}]", target, ex);
            throw ApiException.internalError(
                    "export_delete_failed",
                    "Dosya silme işlemi sırasında bir hata oluştu.",
                    ex);
        }
    }

    private Path resolveExportDirectory() {
        if (overrideBaseDir != null) {
            return overrideBaseDir;
        }
        if (mongoDbUtil != null) {
            try {
                Document props = mongoDbUtil.findOne(
                        BrandingService.PROPERTIES_DB,
                        BrandingService.PROPERTIES_COLLECTION,
                        new Document(FORM_KEY, "product"));
                if (props != null && props.get(PATH_UYS_EXPORT) != null) {
                    String configured = props.get(PATH_UYS_EXPORT).toString().trim();
                    if (!configured.isEmpty()) {
                        return Paths.get(configured);
                    }
                }
            } catch (Exception ex) {
                LOGGER.warn("Could not read export directory from configdb.properties; falling back to default", ex);
            }
        }
        return Paths.get(DEFAULT_EXPORT_DIR);
    }
}
