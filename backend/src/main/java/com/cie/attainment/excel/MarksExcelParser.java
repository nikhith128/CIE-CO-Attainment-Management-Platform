package com.cie.attainment.excel;

import com.cie.attainment.assessment.AssessmentQuestion;
import com.cie.attainment.common.error.ValidationException;
import com.cie.attainment.marks.MarkStatus;
import com.cie.attainment.student.UsnNormalizer;
import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.springframework.stereotype.Component;

/**
 * Parses and validates assessment marks workbooks using Apache POI as a file bridge only (no {@code
 * FormulaEvaluator} execution).
 */
@Component
public class MarksExcelParser {

    public record ParsedCell(
            UUID questionId,
            String questionLabel,
            BigDecimal obtainedMarks,
            MarkStatus status) {
    }

    public record ParsedStudentRow(int rowNumber, String usn, List<ParsedCell> cells) {
    }

    public record ParseResult(
            String sheetName,
            int totalRows,
            int recognizedQuestionColumns,
            List<ParsedStudentRow> validRows,
            List<RosterImportIssue> errors) {
    }

    public ParseResult parse(
            byte[] bytes,
            String fileName,
            String requestedSheetName,
            List<AssessmentQuestion> questions) {
        try (Workbook workbook = ExcelWorkbookSupport.openAndValidateWorkbook(bytes, fileName)) {
            Sheet sheet = ExcelWorkbookSupport.resolveSheet(workbook, requestedSheetName);
            Row header = ExcelWorkbookSupport.findFirstNonEmptyRow(sheet);
            if (header == null) {
                throw new ValidationException("file", "Marks workbook contains no header row.");
            }

            DataFormatter formatter = new DataFormatter(Locale.ROOT);
            int usnColumn = -1;
            Map<String, AssessmentQuestion> questionsByNormalizedLabel = new HashMap<>();
            for (AssessmentQuestion q : questions) {
                questionsByNormalizedLabel.put(normalizeHeader(q.questionLabel()), q);
            }

            Map<Integer, AssessmentQuestion> questionByCol = new LinkedHashMap<>();
            for (int c = 0; c < header.getLastCellNum(); c++) {
                String rawHeader = formatter.formatCellValue(header.getCell(c));
                String normalized = normalizeHeader(rawHeader);
                if (normalized.isEmpty()) {
                    continue;
                }
                if (normalized.equals("usn") || normalized.equals("university seat number")) {
                    usnColumn = c;
                    continue;
                }
                AssessmentQuestion matched = questionsByNormalizedLabel.get(normalized);
                if (matched == null && normalized.contains("(max")) {
                    String prefix = normalized.substring(0, normalized.indexOf("(max")).strip();
                    matched = questionsByNormalizedLabel.get(prefix);
                }
                if (matched != null) {
                    questionByCol.put(c, matched);
                }
            }

            if (usnColumn < 0) {
                throw new ValidationException("file", "Required 'USN' column is missing in header.");
            }
            if (questionByCol.isEmpty()) {
                throw new ValidationException(
                        "file", "No question columns matching assessment questions were found.");
            }

            List<ParsedStudentRow> validRows = new ArrayList<>();
            List<RosterImportIssue> errors = new ArrayList<>();
            Set<String> seenUsns = new HashSet<>();
            int totalRows = 0;

            for (int r = header.getRowNum() + 1; r <= sheet.getLastRowNum(); r++) {
                Row row = sheet.getRow(r);
                if (ExcelWorkbookSupport.isRowBlank(row, formatter)) {
                    continue;
                }
                totalRows++;
                int displayRow = r + 1;
                List<RosterImportIssue> rowErrors = new ArrayList<>();

                String rawUsn = ExcelWorkbookSupport.readCellText(
                        row.getCell(usnColumn), displayRow, "USN", formatter, rowErrors);
                String usn = "";
                if (rawUsn == null || rawUsn.isBlank()) {
                    rowErrors.add(new RosterImportIssue(
                            displayRow, "USN", "REQUIRED_FIELD_MISSING", "USN is required."));
                } else {
                    try {
                        usn = UsnNormalizer.normalize(rawUsn, "usn");
                        if (!seenUsns.add(usn)) {
                            rowErrors.add(new RosterImportIssue(
                                    displayRow, "USN", "ROSTER_DUPLICATE_USN",
                                    "Duplicate USN '" + usn + "' in workbook."));
                        }
                    } catch (ValidationException ex) {
                        rowErrors.add(new RosterImportIssue(
                                displayRow, "USN", "INVALID_FORMAT", ex.getMessage()));
                    }
                }

                List<ParsedCell> rowCells = new ArrayList<>();
                for (Map.Entry<Integer, AssessmentQuestion> entry : questionByCol.entrySet()) {
                    AssessmentQuestion q = entry.getValue();
                    Cell cell = row.getCell(entry.getKey());
                    String rawVal = ExcelWorkbookSupport.readCellText(
                            cell, displayRow, q.questionLabel(), formatter, rowErrors);
                    if (rawVal == null || rawVal.isBlank()) {
                        continue;
                    }
                    ParsedCell parsed = parseCellValue(rawVal.strip(), q, displayRow, rowErrors);
                    if (parsed != null) {
                        rowCells.add(parsed);
                    }
                }

                if (rowErrors.isEmpty()) {
                    validRows.add(new ParsedStudentRow(displayRow, usn, rowCells));
                } else {
                    errors.addAll(rowErrors);
                }
            }

            return new ParseResult(
                    sheet.getSheetName(), totalRows, questionByCol.size(), validRows, errors);
        } catch (IOException ex) {
            throw new ValidationException("file", "Unable to read uploaded marks workbook.");
        }
    }

    private ParsedCell parseCellValue(
            String text,
            AssessmentQuestion question,
            int displayRow,
            List<RosterImportIssue> rowErrors) {
        String upper = text.toUpperCase(Locale.ROOT);
        switch (upper) {
            case "AB", "ABS", "ABSENT" -> {
                return new ParsedCell(question.id(), question.questionLabel(), null, MarkStatus.ABSENT);
            }
            case "WH", "WITHHELD" -> {
                return new ParsedCell(question.id(), question.questionLabel(), null, MarkStatus.WITHHELD);
            }
            case "EX", "EXEMPT" -> {
                return new ParsedCell(question.id(), question.questionLabel(), null, MarkStatus.EXEMPT);
            }
            case "NE", "NOT_ENTERED" -> {
                return new ParsedCell(question.id(), question.questionLabel(), null, MarkStatus.NOT_ENTERED);
            }
            default -> {
                BigDecimal numeric;
                try {
                    numeric = new BigDecimal(text);
                } catch (NumberFormatException ex) {
                    rowErrors.add(new RosterImportIssue(
                            displayRow,
                            question.questionLabel(),
                            "INVALID_FORMAT",
                            "Invalid mark value '" + text + "'."));
                    return null;
                }
                if (numeric.compareTo(BigDecimal.ZERO) < 0) {
                    rowErrors.add(new RosterImportIssue(
                            displayRow,
                            question.questionLabel(),
                            "MARKS_NEGATIVE",
                            "Marks cannot be negative."));
                    return null;
                }
                if (numeric.compareTo(question.maxMarks()) > 0) {
                    rowErrors.add(new RosterImportIssue(
                            displayRow,
                            question.questionLabel(),
                            "MARKS_EXCEEDS_MAX",
                            "Marks (" + numeric + ") exceed max (" + question.maxMarks() + ")."));
                    return null;
                }
                if (numeric.stripTrailingZeros().scale() > 2) {
                    rowErrors.add(new RosterImportIssue(
                            displayRow,
                            question.questionLabel(),
                            "VALIDATION_FAILED",
                            "At most 2 decimal places are allowed."));
                    return null;
                }
                return new ParsedCell(
                        question.id(),
                        question.questionLabel(),
                        numeric.setScale(2, RoundingMode.UNNECESSARY),
                        MarkStatus.ENTERED);
            }
        }
    }

    private static String normalizeHeader(String raw) {
        return raw == null ? "" : raw.strip().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
    }
}
