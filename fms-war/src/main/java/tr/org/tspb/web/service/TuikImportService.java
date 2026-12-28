package tr.org.tspb.web.service;

import static tr.org.tspb.constants.ProjectConstants.MONGO_ID;

import com.mongodb.client.model.UpdateOptions;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.xssf.usermodel.XSSFCell;
import org.apache.poi.xssf.usermodel.XSSFRow;
import org.apache.poi.xssf.usermodel.XSSFSheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.bson.Document;
import org.bson.types.ObjectId;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tr.org.tspb.common.services.AppScopeSrvCtrl;
import tr.org.tspb.datamodel.custom.TuikData;
import tr.org.tspb.util.qualifier.KeepOpenQualifier;
import tr.org.tspb.util.tools.MongoDbUtilIntr;
import tr.org.tspb.web.api.ApiException;
import tr.org.tspb.web.api.v1.dto.TuikImportResultDto;
import tr.org.tspb.web.api.v1.dto.TuikRowDto;

/**
 * Headless, stateless service for parsing and importing {@code imimTuik} XLSX/JSON batches.
 * <p>
 * Shared by both {@code TuikImportResource} (REST API) and {@code ImporController} (JSF bridge).
 */
@ApplicationScoped
public class TuikImportService {

    private static final Logger LOGGER = LoggerFactory.getLogger(TuikImportService.class);

    public static final String IMIM_TUIK_FORM_KEY = "imimTuik";

    @Inject
    @KeepOpenQualifier
    private MongoDbUtilIntr mongoDbUtil;

    @Inject
    private AppScopeSrvCtrl appScopeSrvCtrl;

    public TuikImportService() {
    }

    /** Package-private constructor for unit testing. */
    TuikImportService(MongoDbUtilIntr mongoDbUtil, AppScopeSrvCtrl appScopeSrvCtrl) {
        this.mongoDbUtil = mongoDbUtil;
        this.appScopeSrvCtrl = appScopeSrvCtrl;
    }

    /**
     * Parses an {@code .xlsx} workbook (first sheet, skipping header row 0) into {@link TuikData} rows.
     */
    public List<TuikData> parseXlsx(InputStream inputStream) {
        if (inputStream == null) {
            throw ApiException.badRequest("missing_file", "İçe aktarılacak dosya bulunamadı.");
        }
        List<TuikData> rows = new ArrayList<>();
        try (XSSFWorkbook workbook = new XSSFWorkbook(inputStream)) {
            if (workbook.getNumberOfSheets() == 0) {
                throw ApiException.badRequest("empty_workbook", "Excel dosyasında çalışma sayfası bulunamadı.");
            }
            XSSFSheet sheet = workbook.getSheetAt(0);
            int rowCount = sheet.getLastRowNum() + 1;
            for (int i = 1; i < rowCount; i++) {
                XSSFRow row = sheet.getRow(i);
                if (row == null || isBlankRow(row)) {
                    continue;
                }
                String ldapUid = readStringCell(row, 0, i);
                double periodValue = readNumericCell(row, 1, i);
                double genelYonetim = readNumericCell(row, 2, i);
                double personelGiderleri = readNumericCell(row, 3, i);
                double calisanSayisi = readNumericCell(row, 4, i);

                rows.add(new TuikData(ldapUid, periodValue, genelYonetim, personelGiderleri, calisanSayisi));
            }
        } catch (ApiException ex) {
            throw ex;
        } catch (IOException | RuntimeException ex) {
            LOGGER.error("Failed to parse imimTuik XLSX stream", ex);
            throw ApiException.badRequest("invalid_xlsx", "Excel dosyası okunamadı. Lütfen dosya formatını kontrol ediniz.");
        }
        return rows;
    }

    public List<TuikData> fromRowDtos(List<TuikRowDto> dtos) {
        if (dtos == null || dtos.isEmpty()) {
            throw ApiException.badRequest("empty_rows", "İçe aktarılacak kayıt bulunamadı.");
        }
        List<TuikData> result = new ArrayList<>(dtos.size());
        for (int i = 0; i < dtos.size(); i++) {
            TuikRowDto dto = dtos.get(i);
            if (dto == null || dto.getLdapUID() == null || dto.getLdapUID().isBlank()) {
                throw ApiException.badRequest("invalid_row", "Satır " + (i + 1) + " için kullanıcı kodu (ldapUID) zorunludur.");
            }
            result.add(new TuikData(
                    dto.getLdapUID().trim(),
                    dto.getPeriodValue(),
                    dto.getGenelYonetimGiderleri(),
                    dto.getPersonelGiderleri(),
                    dto.getCalisanSayisi()));
        }
        return result;
    }

    public List<TuikRowDto> toRowDtos(List<TuikData> records) {
        List<TuikRowDto> dtos = new ArrayList<>(records.size());
        for (TuikData item : records) {
            Document doc = item.toDoc();
            dtos.add(new TuikRowDto(
                    item.getLdapUID(),
                    item.getPeriodValue(),
                    asDouble(doc.get("genel_yonetim_giderleri")),
                    asDouble(doc.get("personel_giderleri")),
                    asDouble(doc.get("calisan_sayisi"))));
        }
        return dtos;
    }

    /**
     * Resolves member & period metadata and upserts {@link TuikData} records into MongoDB
     * (unless {@code dryRun} is {@code true}, in which case it only returns the parsed preview).
     */
    public TuikImportResultDto importRecords(
            String db,
            String table,
            String formKey,
            List<TuikData> records,
            boolean dryRun) {
        if (records == null || records.isEmpty()) {
            throw ApiException.badRequest("empty_rows", "İçe aktarılacak kayıt bulunamadı.");
        }

        String effectiveFormKey = (formKey == null || formKey.isBlank()) ? IMIM_TUIK_FORM_KEY : formKey.trim();

        if (dryRun) {
            return new TuikImportResultDto("PREVIEW", true, records.size(), toRowDtos(records));
        }

        if (db == null || db.isBlank() || table == null || table.isBlank()) {
            throw ApiException.badRequest("missing_target", "Hedef veritabanı ve tablo bilgisi zorunludur.");
        }

        if (appScopeSrvCtrl == null || mongoDbUtil == null) {
            LOGGER.error("TuikImportService dependencies not initialized (mongoDbUtil={}, appScopeSrvCtrl={})",
                    mongoDbUtil != null, appScopeSrvCtrl != null);
            throw ApiException.internalError(
                    "import_config_error",
                    "İçe aktarma işlemi sırasında bir hata oluştu.",
                    null);
        }

        try {
            appScopeSrvCtrl.initKpbMemberCache();
            for (TuikData tuikData : records) {
                Document memberDoc = appScopeSrvCtrl.cacheMemberByLdapUID(tuikData.getLdapUID());
                if (memberDoc == null || memberDoc.get(MONGO_ID) == null) {
                    throw ApiException.badRequest(
                            "member_not_found",
                            "Üye kaydı bulunamadı: " + tuikData.getLdapUID());
                }
                int periodInt = ((Number) tuikData.getPeriodValue()).intValue();
                Document periodDoc = appScopeSrvCtrl.cachePeriodByValue(periodInt);
                if (periodDoc == null || periodDoc.get(MONGO_ID) == null) {
                    throw ApiException.badRequest(
                            "period_not_found",
                            "Dönem kaydı bulunamadı: " + periodInt);
                }

                tuikData.createMeta(
                        (ObjectId) memberDoc.get(MONGO_ID),
                        (ObjectId) periodDoc.get(MONGO_ID),
                        effectiveFormKey);

                mongoDbUtil.updateMany(
                        db,
                        table,
                        tuikData.searchDoc(),
                        tuikData.toDoc(),
                        new UpdateOptions().upsert(true));
            }
            LOGGER.info("Imported {} imimTuik records into {}.{}", records.size(), db, table);
            return new TuikImportResultDto("OK", false, records.size(), toRowDtos(records));
        } catch (ApiException ex) {
            throw ex;
        } catch (Exception ex) {
            LOGGER.error("Failed to persist imimTuik records into {}.{}", db, table, ex);
            throw ApiException.internalError(
                    "import_failed",
                    "İçe aktarma işlemi sırasında bir hata oluştu.",
                    ex);
        }
    }

    private boolean isBlankRow(XSSFRow row) {
        XSSFCell first = row.getCell(0);
        return first == null || first.getCellType() == CellType.BLANK
                || (first.getCellType() == CellType.STRING && first.getStringCellValue().isBlank());
    }

    private String readStringCell(XSSFRow row, int colIdx, int rowIdx) {
        XSSFCell cell = row.getCell(colIdx);
        if (cell == null) {
            throw ApiException.badRequest("invalid_cell", "Satır " + (rowIdx + 1) + ", sütun " + (colIdx + 1) + " boş olamaz.");
        }
        String value = cell.getCellType() == CellType.NUMERIC
                ? String.valueOf((long) cell.getNumericCellValue())
                : cell.getStringCellValue();
        if (value == null || value.isBlank()) {
            throw ApiException.badRequest("invalid_cell", "Satır " + (rowIdx + 1) + ", sütun " + (colIdx + 1) + " boş olamaz.");
        }
        return value.trim();
    }

    private double readNumericCell(XSSFRow row, int colIdx, int rowIdx) {
        XSSFCell cell = row.getCell(colIdx);
        if (cell == null) {
            throw ApiException.badRequest("invalid_cell", "Satır " + (rowIdx + 1) + ", sütun " + (colIdx + 1) + " sayısal olmalıdır.");
        }
        if (cell.getCellType() == CellType.NUMERIC || cell.getCellType() == CellType.FORMULA) {
            return cell.getNumericCellValue();
        }
        if (cell.getCellType() == CellType.STRING) {
            try {
                return Double.parseDouble(cell.getStringCellValue().trim());
            } catch (NumberFormatException ex) {
                throw ApiException.badRequest("invalid_cell", "Satır " + (rowIdx + 1) + ", sütun " + (colIdx + 1) + " geçerli bir sayı değil.");
            }
        }
        throw ApiException.badRequest("invalid_cell", "Satır " + (rowIdx + 1) + ", sütun " + (colIdx + 1) + " sayısal olmalıdır.");
    }

    private double asDouble(Object val) {
        return val instanceof Number n ? n.doubleValue() : 0.0;
    }
}
