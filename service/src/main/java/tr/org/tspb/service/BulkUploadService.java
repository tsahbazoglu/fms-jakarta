package tr.org.tspb.service;

import static tr.org.tspb.constants.ProjectConstants.FORMS;
import static tr.org.tspb.constants.ProjectConstants.MONGO_ID;
import static tr.org.tspb.constants.ProjectConstants.RETVAL;
import static tr.org.tspb.constants.ProjectConstants.STYLE;
import static tr.org.tspb.constants.ProjectConstants.TYPE;
import static tr.org.tspb.constants.ProjectConstants.VALUE;

import com.mongodb.client.model.UpdateOptions;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.xssf.usermodel.XSSFRow;
import org.apache.poi.xssf.usermodel.XSSFSheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.bson.Document;
import org.bson.types.ObjectId;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tr.org.tspb.constants.exceptions.NullNotExpectedException;
import tr.org.tspb.datamodel.dao.FmsForm;
import tr.org.tspb.util.qualifier.KeepOpenQualifier;
import tr.org.tspb.util.tools.DocumentRecursive;
import tr.org.tspb.util.tools.MongoDbUtilIntr;

/**
 * Headless, stateless service for generic XLSX/JSON bulk upload (INSERT, UPDATE, UPSERT)
 * into dynamic FMS form collections.
 * <p>
 * Shared by both {@code FmsBulkUpload} (JSF bridge in {@code table}) and
 * {@code BulkUploadResource} (REST API in {@code fms-war}).
 */
@ApplicationScoped
public class BulkUploadService {

    private static final Logger LOGGER = LoggerFactory.getLogger(BulkUploadService.class);

    public enum MergeMode {
        INSERT, UPDATE, UPSERT
    }

    public static class BulkUploadValidationException extends RuntimeException {
        private final String errorCode;

        public BulkUploadValidationException(String errorCode, String userMessage) {
            super(userMessage);
            this.errorCode = errorCode;
        }

        public String getErrorCode() {
            return errorCode;
        }
    }

    public static class BulkUploadResult {
        private final String mode;
        private final boolean dryRun;
        private final int processedCount;
        private final List<Map<String, Object>> previewRows;

        public BulkUploadResult(String mode, boolean dryRun, int processedCount, List<Map<String, Object>> previewRows) {
            this.mode = mode;
            this.dryRun = dryRun;
            this.processedCount = processedCount;
            this.previewRows = previewRows;
        }

        public String getMode() {
            return mode;
        }

        public boolean isDryRun() {
            return dryRun;
        }

        public int getProcessedCount() {
            return processedCount;
        }

        public List<Map<String, Object>> getPreviewRows() {
            return previewRows;
        }
    }

    @Inject
    @KeepOpenQualifier
    private MongoDbUtilIntr mongoDbUtil;

    public BulkUploadService() {
    }

    /** Constructor for unit testing. */
    public BulkUploadService(MongoDbUtilIntr mongoDbUtil) {
        this.mongoDbUtil = mongoDbUtil;
    }

    /**
     * Parses the first sheet of an {@code .xlsx} workbook using row 0 as column keys.
     */
    public List<Map<String, Object>> parseXlsx(InputStream inputStream) {
        if (inputStream == null) {
            throw new BulkUploadValidationException("missing_file", "Yüklenecek Excel dosyası bulunamadı.");
        }
        try (XSSFWorkbook workbook = new XSSFWorkbook(inputStream)) {
            if (workbook.getNumberOfSheets() == 0) {
                throw new BulkUploadValidationException("empty_workbook", "Excel dosyasında çalışma sayfası bulunamadı.");
            }
            XSSFSheet sheet = workbook.getSheetAt(0);
            XSSFRow headerRow = sheet.getRow(0);
            if (headerRow == null) {
                throw new BulkUploadValidationException("missing_header", "Excel başlık satırı bulunamadı.");
            }

            List<String> headers = new ArrayList<>();
            int colCount = headerRow.getLastCellNum();
            for (int c = 0; c < colCount; c++) {
                Cell cell = headerRow.getCell(c);
                String name = cell != null ? cell.toString().trim() : "";
                headers.add(name);
            }

            List<Map<String, Object>> rows = new ArrayList<>();
            int rowCount = sheet.getLastRowNum() + 1;
            for (int r = 1; r < rowCount; r++) {
                XSSFRow row = sheet.getRow(r);
                if (row == null) {
                    continue;
                }
                Map<String, Object> rowMap = new LinkedHashMap<>();
                boolean hasNonEmpty = false;
                for (int c = 0; c < headers.size(); c++) {
                    String key = headers.get(c);
                    if (key.isEmpty()) {
                        continue;
                    }
                    Object val = readCellValue(row.getCell(c));
                    if (val != null && !(val instanceof String s && s.isBlank())) {
                        hasNonEmpty = true;
                    }
                    rowMap.put(key, val);
                }
                if (hasNonEmpty) {
                    rows.add(rowMap);
                }
            }
            return rows;
        } catch (BulkUploadValidationException ex) {
            throw ex;
        } catch (IOException | RuntimeException ex) {
            LOGGER.error("Failed to parse bulk upload XLSX stream", ex);
            throw new BulkUploadValidationException(
                    "invalid_xlsx",
                    "Excel dosyası okunamadı. Lütfen dosya formatını kontrol ediniz.");
        }
    }

    public BulkUploadResult executeBulkUpload(
            String db,
            String collection,
            String formKey,
            MergeMode mode,
            List<String> matchKeys,
            List<Map<String, Object>> rows,
            Map<String, Object> mergeDefaults,
            String username,
            boolean dryRun) {

        if (rows == null || rows.isEmpty()) {
            throw new BulkUploadValidationException("empty_rows", "Yüklenecek kayıt bulunamadı.");
        }
        MergeMode effectiveMode = mode != null ? mode : MergeMode.UPSERT;

        if (dryRun) {
            return new BulkUploadResult(effectiveMode.name(), true, rows.size(), rows);
        }
        if (db == null || db.isBlank() || collection == null || collection.isBlank()) {
            throw new BulkUploadValidationException("missing_target", "Hedef veritabanı ve koleksiyon tanımlı değil.");
        }

        Date now = new Date();
        int count = 0;
        for (Map<String, Object> row : rows) {
            Document dbo = new Document();
            if (mergeDefaults != null) {
                dbo.putAll(mergeDefaults);
            }
            for (Map.Entry<String, Object> entry : row.entrySet()) {
                if (!MONGO_ID.equals(entry.getKey())) {
                    dbo.put(entry.getKey(), entry.getValue());
                }
            }
            if (formKey != null && !formKey.isBlank()) {
                dbo.putIfAbsent(FORMS, formKey);
            }
            if (username != null && !username.isBlank()) {
                dbo.put("updatedBy", username);
            }
            dbo.put("updatedAt", now);

            switch (effectiveMode) {
                case INSERT -> {
                    if (username != null && !username.isBlank()) {
                        dbo.putIfAbsent("createdBy", username);
                    }
                    dbo.putIfAbsent("createdAt", now);
                    mongoDbUtil.insertOne(db, collection, dbo);
                }
                case UPDATE -> {
                    Document search = buildSearchFilter(formKey, matchKeys, dbo);
                    mongoDbUtil.updateMany(db, collection, search, dbo);
                }
                case UPSERT -> {
                    Document search = buildSearchFilter(formKey, matchKeys, dbo);
                    mongoDbUtil.upsertOne(db, collection, search, dbo);
                }
            }
            count++;
        }

        LOGGER.info("Bulk uploaded {} rows into {}.{} (mode={})", count, db, collection, effectiveMode);
        return new BulkUploadResult(effectiveMode.name(), false, count, rows);
    }

    private Document buildSearchFilter(String formKey, List<String> matchKeys, Document dbo) {
        Document search = new Document();
        if (formKey != null && !formKey.isBlank()) {
            search.put(FORMS, formKey);
        }
        if (matchKeys != null && !matchKeys.isEmpty()) {
            for (String key : matchKeys) {
                if (key != null && !key.isBlank()) {
                    search.put(key.trim(), dbo.get(key.trim()));
                }
            }
        } else {
            search.putAll(dbo);
        }
        return search;
    }

    private Object readCellValue(Cell cell) {
        if (cell == null) {
            return null;
        }
        CellType type = cell.getCellType() == CellType.FORMULA
                ? cell.getCachedFormulaResultType()
                : cell.getCellType();
        return switch (type) {
            case STRING -> cell.getStringCellValue().trim();
            case NUMERIC -> DateUtil.isCellDateFormatted(cell)
                    ? cell.getDateCellValue()
                    : cell.getNumericCellValue();
            case BOOLEAN -> cell.getBooleanCellValue();
            default -> null;
        };
    }

    /**
     * Marks each parsed upload row as {@code css-new} or {@code css-update} based on
     * the form's {@code uploadMerge} configuration and wraps rows into {@link DocumentRecursive}.
     */
    public List<DocumentRecursive> prepareAndWrapPreviewRows(
            FmsForm myForm,
            List<Document> listOfToBeUpsert,
            Map<String, Object> uploadedMergeObject) throws NullNotExpectedException {
        if (myForm.getUploadMerge().isInsert()) {
            for (Document dbo : listOfToBeUpsert) {
                dbo.putAll(uploadedMergeObject);
                dbo.put(STYLE, "css-new");
            }
        } else if (myForm.getUploadMerge().isUpdate()) {
            String loginFkFieldKey = myForm.getLoginFkField();
            for (Document dbo : listOfToBeUpsert) {
                Document filter = new Document();
                filter.put(loginFkFieldKey, dbo.get(loginFkFieldKey));
                filter.putAll(uploadedMergeObject);
                Document record = mongoDbUtil.findOne(
                        myForm.getUploadMerge().getToDb(),
                        myForm.getUploadMerge().getToCollection(),
                        filter);
                dbo.putAll(uploadedMergeObject);
                dbo.put(STYLE, record == null ? "css-new" : "css-update");
            }
        } else if (myForm.getUploadMerge().isUpsert()) {
            for (Document dbo : listOfToBeUpsert) {
                dbo.putAll(uploadedMergeObject);
                Document filter = new Document();
                for (String key : myForm.getUploadMerge().getUpsertFilterKeys()) {
                    filter.put(key, dbo.get(key));
                }
                Document record = mongoDbUtil.findOne(
                        myForm.getUploadMerge().getToDb(),
                        myForm.getUploadMerge().getToCollection(),
                        filter);
                dbo.put(STYLE, record == null ? "css-new" : "css-update");
            }
        }

        List<DocumentRecursive> wrapped = new ArrayList<>(listOfToBeUpsert.size());
        for (Document dbo : listOfToBeUpsert) {
            wrapped.add(mongoDbUtil.wrapIt(myForm, dbo));
        }
        return wrapped;
    }

    /**
     * Evaluates a MongoDB converter command for an uploaded Excel cell value and
     * converts {@code type="objectid"} wrapper documents into {@link ObjectId}.
     */
    public Object convertCellValueWithCommand(String db, String op, Object value, String memberType) {
        Document commandResult = mongoDbUtil.runCommand(db, op, value, memberType);
        Object resolvedValue = commandResult != null ? commandResult.get(RETVAL) : null;
        if (resolvedValue instanceof Document resolvedDoc && "objectid".equals(resolvedDoc.getString(TYPE))) {
            return new ObjectId(resolvedDoc.getString(VALUE));
        }
        return resolvedValue;
    }

    /**
     * Upserts a merged document into the target collection during multi-form bulk upload.
     */
    public void upsertMergedRow(String db, String collection, Document search, Document dbo) {
        mongoDbUtil.updateMany(db, collection, search, dbo, new UpdateOptions().upsert(true));
    }
}
