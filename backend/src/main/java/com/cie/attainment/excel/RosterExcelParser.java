package com.cie.attainment.excel;

import com.cie.attainment.common.error.ValidationException;
import com.cie.attainment.student.UsnNormalizer;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.springframework.stereotype.Component;

/**
 * Parses uploaded Excel workbooks into normalized roster rows using Apache POI as a file bridge
 * only (never executes {@code FormulaEvaluator}).
 */
@Component
public class RosterExcelParser {

    private static final int MAX_NAME_LENGTH = 200;
    private static final int MAX_EMAIL_LENGTH = 254;

    public record ParseResult(
            String sheetName,
            int totalRows,
            List<RosterImportRow> validRows,
            List<RosterImportIssue> errors) {
    }

    public ParseResult parse(byte[] bytes, String fileName, String requestedSheetName) {
        try (Workbook workbook = ExcelWorkbookSupport.openAndValidateWorkbook(bytes, fileName)) {
            Sheet sheet = ExcelWorkbookSupport.resolveSheet(workbook, requestedSheetName);
            return parseSheet(sheet);
        } catch (ValidationException exception) {
            throw exception;
        } catch (IOException | RuntimeException exception) {
            throw new ValidationException(
                    "file", "Unable to read workbook; ensure it is a valid .xlsx or .xls file.");
        }
    }

    private static ParseResult parseSheet(Sheet sheet) {
        DataFormatter formatter = new DataFormatter(Locale.ROOT);
        Row headerRow = ExcelWorkbookSupport.findFirstNonEmptyRow(sheet);
        if (headerRow == null) {
            throw new ValidationException("file", "Sheet '" + sheet.getSheetName() + "' is empty.");
        }

        Map<String, Integer> columns = mapHeaderColumns(headerRow, formatter);
        Integer usnCol = columns.get("USN");
        Integer nameCol = columns.get("FULL_NAME");
        if (usnCol == null || nameCol == null) {
            throw new ValidationException(
                    "file", "Header row must include 'USN' and 'Full Name' (or 'Name') columns.");
        }
        Integer emailCol = columns.get("EMAIL");
        Integer yearCol = columns.get("ADMISSION_YEAR");

        List<RosterImportRow> validRows = new ArrayList<>();
        List<RosterImportIssue> errors = new ArrayList<>();
        Set<String> seenUsns = new HashSet<>();
        int totalRows = 0;

        for (int rowIndex = headerRow.getRowNum() + 1; rowIndex <= sheet.getLastRowNum(); rowIndex++) {
            Row row = sheet.getRow(rowIndex);
            if (ExcelWorkbookSupport.isRowBlank(row, formatter)) {
                continue;
            }
            totalRows++;
            int displayRow = rowIndex + 1;

            List<RosterImportIssue> rowErrors = new ArrayList<>();
            String rawUsn = ExcelWorkbookSupport.readCellText(
                    row.getCell(usnCol), displayRow, "USN", formatter, rowErrors);
            String rawName = ExcelWorkbookSupport.readCellText(
                    row.getCell(nameCol), displayRow, "Full Name", formatter, rowErrors);
            String rawEmail = emailCol == null
                    ? null
                    : ExcelWorkbookSupport.readCellText(
                            row.getCell(emailCol), displayRow, "Email", formatter, rowErrors);
            String rawYear = yearCol == null
                    ? null
                    : ExcelWorkbookSupport.readCellText(
                            row.getCell(yearCol), displayRow, "Admission Year", formatter, rowErrors);

            String normalizedUsn = null;
            if (rowErrors.stream().noneMatch(e -> "USN".equals(e.column()))) {
                if (rawUsn == null || rawUsn.isBlank()) {
                    rowErrors.add(new RosterImportIssue(
                            displayRow, "USN", "REQUIRED_FIELD_MISSING", "USN is required."));
                } else {
                    try {
                        normalizedUsn = UsnNormalizer.normalize(rawUsn, "usn");
                        if (!seenUsns.add(normalizedUsn)) {
                            rowErrors.add(new RosterImportIssue(
                                    displayRow,
                                    "USN",
                                    "ROSTER_DUPLICATE_USN",
                                    "Duplicate USN '" + normalizedUsn + "' in uploaded file."));
                        }
                    } catch (ValidationException exception) {
                        rowErrors.add(new RosterImportIssue(
                                displayRow, "USN", "INVALID_FORMAT", exception.getMessage()));
                    }
                }
            }

            String normalizedName = null;
            if (rowErrors.stream().noneMatch(e -> "Full Name".equals(e.column()))) {
                if (rawName == null || rawName.isBlank()) {
                    rowErrors.add(new RosterImportIssue(
                            displayRow, "Full Name", "REQUIRED_FIELD_MISSING", "Full name is required."));
                } else {
                    normalizedName = rawName.strip();
                    if (normalizedName.length() > MAX_NAME_LENGTH) {
                        rowErrors.add(new RosterImportIssue(
                                displayRow,
                                "Full Name",
                                "INVALID_FORMAT",
                                "Full name must be at most " + MAX_NAME_LENGTH + " characters."));
                    }
                }
            }

            String normalizedEmail = null;
            if (rawEmail != null && !rawEmail.isBlank()) {
                normalizedEmail = ExcelWorkbookSupport.normalizeEmail(rawEmail);
                if (!ExcelWorkbookSupport.isValidEmail(normalizedEmail, MAX_EMAIL_LENGTH)) {
                    rowErrors.add(new RosterImportIssue(
                            displayRow, "Email", "INVALID_FORMAT", "Email address is invalid."));
                }
            }

            Integer admissionYear = null;
            if (rawYear != null && !rawYear.isBlank()) {
                try {
                    admissionYear = Integer.parseInt(rawYear.strip());
                    if (admissionYear < 1950 || admissionYear > 2100) {
                        rowErrors.add(new RosterImportIssue(
                                displayRow,
                                "Admission Year",
                                "INVALID_FORMAT",
                                "Admission year must be between 1950 and 2100."));
                    }
                } catch (NumberFormatException exception) {
                    rowErrors.add(new RosterImportIssue(
                            displayRow,
                            "Admission Year",
                            "INVALID_FORMAT",
                            "Admission year must be an integer."));
                }
            }

            if (rowErrors.isEmpty()) {
                validRows.add(new RosterImportRow(
                        displayRow, normalizedUsn, normalizedName, normalizedEmail, admissionYear));
            } else {
                errors.addAll(rowErrors);
            }
        }

        if (totalRows == 0) {
            throw new ValidationException("file", "No student rows found below the header.");
        }

        return new ParseResult(sheet.getSheetName(), totalRows, validRows, errors);
    }

    private static Map<String, Integer> mapHeaderColumns(Row headerRow, DataFormatter formatter) {
        Map<String, Integer> map = new HashMap<>();
        for (int c = 0; c < headerRow.getLastCellNum(); c++) {
            Cell cell = headerRow.getCell(c);
            if (cell == null) {
                continue;
            }
            String header = formatter.formatCellValue(cell).strip().toLowerCase(Locale.ROOT);
            switch (header) {
                case "usn", "university seat number", "reg no", "register no" -> map.put("USN", c);
                case "name", "full name", "student name", "fullname" -> map.put("FULL_NAME", c);
                case "email", "email id", "e-mail" -> map.put("EMAIL", c);
                case "admission year", "year", "batch" -> map.put("ADMISSION_YEAR", c);
                default -> { }
            }
        }
        return map;
    }
}
