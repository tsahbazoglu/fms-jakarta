package tr.org.tspb.web.service;

import static org.junit.Assert.*;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.List;
import org.apache.poi.xssf.usermodel.XSSFRow;
import org.apache.poi.xssf.usermodel.XSSFSheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.Test;
import tr.org.tspb.datamodel.custom.TuikData;
import tr.org.tspb.web.api.ApiException;
import tr.org.tspb.web.api.v1.dto.TuikImportResultDto;
import tr.org.tspb.web.api.v1.dto.TuikRowDto;

public class TuikImportServiceTest {

    private final TuikImportService service = new TuikImportService();

    @Test
    public void parsesValidXlsxAndSkipsBlankRows() throws Exception {
        byte[] xlsxBytes = createSampleXlsx();

        List<TuikData> rows = service.parseXlsx(new ByteArrayInputStream(xlsxBytes));

        assertEquals(2, rows.size());
        assertEquals("MEMBER_01", rows.get(0).getLdapUID());
        assertEquals(202601.0, rows.get(0).getPeriodValue(), 0.001);
        assertEquals("MEMBER_02", rows.get(1).getLdapUID());
        assertEquals(202602.0, rows.get(1).getPeriodValue(), 0.001);
    }

    @Test
    public void dryRunReturnsPreviewWithoutDatabaseAccess() throws Exception {
        List<TuikData> rows = service.parseXlsx(new ByteArrayInputStream(createSampleXlsx()));

        TuikImportResultDto result = service.importRecords(null, null, null, rows, true);

        assertEquals("PREVIEW", result.getStatus());
        assertTrue(result.isDryRun());
        assertEquals(2, result.getProcessedCount());
        assertEquals(2, result.getRows().size());
        assertEquals(1500.5, result.getRows().get(0).getGenelYonetimGiderleri(), 0.001);
    }

    @Test
    public void rejectsBlankRowsAndInvalidDto() {
        try {
            service.fromRowDtos(List.of(new TuikRowDto("  ", 202601, 10, 20, 5)));
            fail("Expected 400 ApiException");
        } catch (ApiException ex) {
            assertEquals(400, ex.getStatus());
            assertEquals("invalid_row", ex.getErrorCode());
        }
    }

    @Test
    public void rejectsCorruptXlsxStream() {
        try {
            service.parseXlsx(new ByteArrayInputStream("not-an-xlsx".getBytes()));
            fail("Expected 400 ApiException");
        } catch (ApiException ex) {
            assertEquals(400, ex.getStatus());
            assertEquals("invalid_xlsx", ex.getErrorCode());
        }
    }

    private byte[] createSampleXlsx() throws Exception {
        try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            XSSFSheet sheet = wb.createSheet("TUIK");
            XSSFRow header = sheet.createRow(0);
            header.createCell(0).setCellValue("ldapUID");
            header.createCell(1).setCellValue("period");
            header.createCell(2).setCellValue("genel_yonetim_giderleri");
            header.createCell(3).setCellValue("personel_giderleri");
            header.createCell(4).setCellValue("calisan_sayisi");

            XSSFRow r1 = sheet.createRow(1);
            r1.createCell(0).setCellValue("MEMBER_01");
            r1.createCell(1).setCellValue(202601);
            r1.createCell(2).setCellValue(1500.5);
            r1.createCell(3).setCellValue(2500.0);
            r1.createCell(4).setCellValue(42);

            // Blank row should be skipped
            sheet.createRow(2);

            XSSFRow r3 = sheet.createRow(3);
            r3.createCell(0).setCellValue("MEMBER_02");
            r3.createCell(1).setCellValue(202602);
            r3.createCell(2).setCellValue(3000.0);
            r3.createCell(3).setCellValue(4000.0);
            r3.createCell(4).setCellValue(80);

            wb.write(out);
            return out.toByteArray();
        }
    }
}
