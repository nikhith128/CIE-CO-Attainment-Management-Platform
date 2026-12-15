package com.cie.attainment.excel;

import com.cie.attainment.common.error.ValidationException;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import org.apache.poi.openxml4j.exceptions.InvalidFormatException;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.apache.poi.xssf.usermodel.XSSFCell;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

/**
 * Shared Apache POI workbook reading, macro-rejection, blank-row detection, and formula-cell
 * validation helpers (file bridge only; never executes {@code FormulaEvaluator}).
 */
final class ExcelWorkbookSupport {

    private ExcelWorkbookSupport() {
    }

    static Workbook openAndValidateWorkbook(byte[] bytes, String fileName) throws IOException {
        validateFileName(fileName);
        if (bytes == null || bytes.length == 0) {
            throw new ValidationException("file", "Uploaded workbook must not be empty.");
        }
        Workbook workbook = WorkbookFactory.create(new ByteArrayInputStream(bytes));
        try {
            rejectMacrosIfPresent(workbook);
            return workbook;
        } catch (RuntimeException exception) {
            workbook.close();
            throw exception;
        }
    }

    static void validateFileName(String fileName) {
        if (fileName == null || fileName.isBlank()) {
            throw new ValidationException("file", "Workbook filename is required.");
        }
        String lower = fileName.strip().toLowerCase(Locale.ROOT);
        if (lower.endsWith(".xlsm")) {
            throw new ValidationException("file", "Macro-enabled workbooks (.xlsm) are rejected.");
        }
        if (!lower.endsWith(".xlsx") && !lower.endsWith(".xls")) {
            throw new ValidationException("file", "Only .xlsx or .xls workbooks are supported.");
        }
    }

    static void rejectMacrosIfPresent(Workbook workbook) {
        if (workbook instanceof XSSFWorkbook xssf) {
            try {
                boolean hasVba = xssf.getPackage().getParts().stream()
                        .anyMatch(part -> part.getPartName().getName().toLowerCase(Locale.ROOT)
                                .contains("vbaproject"));
                if (hasVba) {
                    throw new ValidationException(
                            "file", "Workbooks containing VBA macros are rejected.");
                }
            } catch (InvalidFormatException exception) {
                throw new ValidationException("file", "Unable to inspect workbook package.");
            }
        }
    }

    static Sheet resolveSheet(Workbook workbook, String requestedSheetName) {
        if (workbook.getNumberOfSheets() == 0) {
            throw new ValidationException("file", "Workbook contains no sheets.");
        }
        if (requestedSheetName != null && !requestedSheetName.isBlank()) {
            Sheet named = workbook.getSheet(requestedSheetName.strip());
            if (named == null) {
                throw new ValidationException(
                        "sheetName", "Sheet '" + requestedSheetName.strip() + "' was not found.");
            }
            return named;
        }
        return workbook.getSheetAt(0);
    }

    static Row findFirstNonEmptyRow(Sheet sheet) {
        for (int i = sheet.getFirstRowNum(); i <= sheet.getLastRowNum(); i++) {
            Row row = sheet.getRow(i);
            if (row != null && row.getLastCellNum() > 0) {
                for (int c = 0; c < row.getLastCellNum(); c++) {
                    Cell cell = row.getCell(c);
                    if (cell != null && cell.getCellType() != CellType.BLANK) {
                        return row;
                    }
                }
            }
        }
        return null;
    }

    static boolean isRowBlank(Row row, DataFormatter formatter) {
        if (row == null) {
            return true;
        }
        for (int c = 0; c < row.getLastCellNum(); c++) {
            Cell cell = row.getCell(c);
            if (cell != null && cell.getCellType() != CellType.BLANK) {
                if (cell.getCellType() == CellType.FORMULA
                        || !formatter.formatCellValue(cell).isBlank()) {
                    return false;
                }
            }
        }
        return true;
    }

    static String readCellText(
            Cell cell,
            int displayRow,
            String columnName,
            DataFormatter formatter,
            List<RosterImportIssue> rowErrors) {

        if (cell == null || cell.getCellType() == CellType.BLANK) {
            return null;
        }
        if (cell.getCellType() == CellType.FORMULA) {
            if (cell instanceof XSSFCell xssfCell && !xssfCell.getCTCell().isSetV()) {
                rowErrors.add(new RosterImportIssue(
                        displayRow,
                        columnName,
                        "IMPORT_FORMULA_WITHOUT_CACHED_VALUE",
                        "Formula cell has no usable cached value."));
                return null;
            }
            CellType cached = cell.getCachedFormulaResultType();
            if (cached == CellType.STRING) {
                return cell.getStringCellValue();
            }
            if (cached == CellType.NUMERIC) {
                return formatter.formatCellValue(cell);
            }
            rowErrors.add(new RosterImportIssue(
                    displayRow,
                    columnName,
                    "IMPORT_FORMULA_WITHOUT_CACHED_VALUE",
                    "Formula cell has no usable cached value."));
            return null;
        }
        if (cell.getCellType() == CellType.ERROR) {
            rowErrors.add(new RosterImportIssue(
                    displayRow, columnName, "INVALID_FORMAT", "Cell contains an Excel error value."));
            return null;
        }
        return formatter.formatCellValue(cell);
    }

    static String sha256Hex(byte[] bytes) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(bytes == null ? new byte[0] : bytes));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 unavailable", exception);
        }
    }

    static String normalizeEmail(String rawEmail) {
        return rawEmail == null ? "" : rawEmail.strip().toLowerCase(Locale.ROOT);
    }

    static boolean isValidEmail(String normalizedEmail, int maxLength) {
        return !normalizedEmail.isEmpty()
                && normalizedEmail.length() <= maxLength
                && !normalizedEmail.contains(" ")
                && normalizedEmail.indexOf('@') > 0
                && normalizedEmail.indexOf('@') < normalizedEmail.length() - 1;
    }

    static String sha256TextHex(String value) {
        return sha256Hex(value.getBytes(StandardCharsets.UTF_8));
    }
}
