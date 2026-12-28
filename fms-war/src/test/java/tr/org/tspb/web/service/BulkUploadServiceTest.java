package tr.org.tspb.web.service;

import static org.junit.Assert.*;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.apache.poi.xssf.usermodel.XSSFRow;
import org.apache.poi.xssf.usermodel.XSSFSheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.bson.Document;
import org.junit.Test;
import tr.org.tspb.service.BulkUploadService;
import tr.org.tspb.util.tools.MongoDbUtilIntr;

public class BulkUploadServiceTest {

    @Test
    public void parsesGenericXlsxAndExecutesUpsertAndDryRun() throws Exception {
        byte[] xlsxBytes;
        try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            XSSFSheet sheet = wb.createSheet("Data");
            XSSFRow header = sheet.createRow(0);
            header.createCell(0).setCellValue("code");
            header.createCell(1).setCellValue("amount");
            header.createCell(2).setCellValue("active");

            XSSFRow r1 = sheet.createRow(1);
            r1.createCell(0).setCellValue("A01");
            r1.createCell(1).setCellValue(100.5);
            r1.createCell(2).setCellValue(true);

            XSSFRow r2 = sheet.createRow(2);
            r2.createCell(0).setCellValue("A02");
            r2.createCell(1).setCellValue(250.0);
            r2.createCell(2).setCellValue(false);

            wb.write(out);
            xlsxBytes = out.toByteArray();
        }

        List<Document> upserted = new ArrayList<>();
        MongoDbUtilIntr fakeMongo = (MongoDbUtilIntr) Proxy.newProxyInstance(
                MongoDbUtilIntr.class.getClassLoader(),
                new Class<?>[]{MongoDbUtilIntr.class},
                (proxy, method, args) -> {
                    if ("upsertOne".equals(method.getName())) {
                        upserted.add((Document) args[3]);
                    }
                    return null;
                });

        BulkUploadService service = new BulkUploadService(fakeMongo);

        List<Map<String, Object>> parsed = service.parseXlsx(new ByteArrayInputStream(xlsxBytes));
        assertEquals(2, parsed.size());
        assertEquals("A01", parsed.get(0).get("code"));
        assertEquals(100.5, (Double) parsed.get(0).get("amount"), 0.001);
        assertEquals(Boolean.TRUE, parsed.get(0).get("active"));

        BulkUploadService.BulkUploadResult preview = service.executeBulkUpload(
                "uysdb", "tbl", "form1", BulkUploadService.MergeMode.UPSERT, List.of("code"), parsed, null, "alice", true);
        assertTrue(preview.isDryRun());
        assertEquals(2, preview.getProcessedCount());
        assertTrue(upserted.isEmpty());

        BulkUploadService.BulkUploadResult commit = service.executeBulkUpload(
                "uysdb", "tbl", "form1", BulkUploadService.MergeMode.UPSERT, List.of("code"), parsed, null, "alice", false);
        assertFalse(commit.isDryRun());
        assertEquals(2, commit.getProcessedCount());
        assertEquals(2, upserted.size());
        assertEquals("alice", upserted.get(0).get("updatedBy"));
    }
}
