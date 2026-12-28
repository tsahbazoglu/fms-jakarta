package tr.org.tspb.web.service;

import static org.junit.Assert.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import tr.org.tspb.web.api.ApiException;
import tr.org.tspb.web.api.v1.dto.ExportFileDto;

public class ExportFileServiceTest {

    private Path tempDir;
    private ExportFileService service;

    @Before
    public void setUp() throws Exception {
        tempDir = Files.createTempDirectory("fms-export-test-");
        service = new ExportFileService(tempDir);
    }

    @After
    public void tearDown() throws Exception {
        if (tempDir != null && Files.exists(tempDir)) {
            try (var stream = Files.list(tempDir)) {
                for (Path p : stream.toList()) {
                    Files.deleteIfExists(p);
                }
            }
            Files.deleteIfExists(tempDir);
        }
    }

    @Test
    public void listsSortedFilesAndDeletesValidFile() throws Exception {
        Files.writeString(tempDir.resolve("b-report.xlsx"), "data-b");
        Files.writeString(tempDir.resolve("a-report.csv"), "data-a");

        List<ExportFileDto> list = service.listExportFiles();
        assertEquals(2, list.size());
        assertEquals("a-report.csv", list.get(0).getName());
        assertEquals("uysexport/a-report.csv", list.get(0).getDownloadPath());
        assertEquals("b-report.xlsx", list.get(1).getName());

        service.deleteExportFile("a-report.csv");
        assertFalse(Files.exists(tempDir.resolve("a-report.csv")));
        assertEquals(1, service.listExportFiles().size());
    }

    @Test
    public void rejectsPathTraversalAndMissingFiles() {
        try {
            service.deleteExportFile("../etc/passwd");
            fail("Expected 400 ApiException");
        } catch (ApiException ex) {
            assertEquals(400, ex.getStatus());
            assertEquals("invalid_filename", ex.getErrorCode());
        }

        try {
            service.deleteExportFile("does-not-exist.xlsx");
            fail("Expected 404 ApiException");
        } catch (ApiException ex) {
            assertEquals(404, ex.getStatus());
            assertEquals("export_file_not_found", ex.getErrorCode());
        }
    }
}
