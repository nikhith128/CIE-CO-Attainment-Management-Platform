package com.cie.attainment.excel;

import com.cie.attainment.auth.identity.RoleCode;
import com.cie.attainment.auth.identity.ScopeType;
import com.cie.attainment.common.error.ValidationException;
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
 * Parses uploaded user-import Excel workbooks (FR-USER-006) using Apache POI as a file bridge
 * only.
 */
@Component
public class UserExcelParser {

    private static final int MAX_NAME_LENGTH = 200;
    private static final int MAX_EMAIL_LENGTH = 254;
    private static final int MAX_PHONE_LENGTH = 30;

    public record ParseResult(
            String sheetName,
            int totalRows,
            List<UserImportRow> validRows,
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
        Integer nameCol = columns.get("FULL_NAME");
        Integer emailCol = columns.get("EMAIL");
        if (nameCol == null || emailCol == null) {
            throw new ValidationException(
                    "file", "Header row must include 'Full Name' (or 'Name') and 'Email' columns.");
        }
        Integer deptCol = columns.get("DEPARTMENT_CODE");
        Integer phoneCol = columns.get("PHONE");
        Integer roleCol = columns.get("ROLE");
        Integer scopeCol = columns.get("SCOPE");

        List<UserImportRow> validRows = new ArrayList<>();
        List<RosterImportIssue> errors = new ArrayList<>();
        Set<String> seenEmails = new HashSet<>();
        int totalRows = 0;

        for (int rowIndex = headerRow.getRowNum() + 1; rowIndex <= sheet.getLastRowNum(); rowIndex++) {
            Row row = sheet.getRow(rowIndex);
            if (ExcelWorkbookSupport.isRowBlank(row, formatter)) {
                continue;
            }
            totalRows++;
            int displayRow = rowIndex + 1;

            List<RosterImportIssue> rowErrors = new ArrayList<>();
            String rawName = ExcelWorkbookSupport.readCellText(
                    row.getCell(nameCol), displayRow, "Full Name", formatter, rowErrors);
            String rawEmail = ExcelWorkbookSupport.readCellText(
                    row.getCell(emailCol), displayRow, "Email", formatter, rowErrors);
            String rawDept = deptCol == null ? null : ExcelWorkbookSupport.readCellText(
                    row.getCell(deptCol), displayRow, "Department Code", formatter, rowErrors);
            String rawPhone = phoneCol == null ? null : ExcelWorkbookSupport.readCellText(
                    row.getCell(phoneCol), displayRow, "Phone", formatter, rowErrors);
            String rawRole = roleCol == null ? null : ExcelWorkbookSupport.readCellText(
                    row.getCell(roleCol), displayRow, "Role", formatter, rowErrors);
            String rawScope = scopeCol == null ? null : ExcelWorkbookSupport.readCellText(
                    row.getCell(scopeCol), displayRow, "Scope", formatter, rowErrors);

            String normalizedName = null;
            if (rowErrors.stream().noneMatch(e -> "Full Name".equals(e.column()))) {
                if (rawName == null || rawName.isBlank()) {
                    rowErrors.add(new RosterImportIssue(
                            displayRow, "Full Name", "REQUIRED_FIELD_MISSING", "Full name is required."));
                } else {
                    normalizedName = rawName.strip();
                    if (normalizedName.length() > MAX_NAME_LENGTH) {
                        rowErrors.add(new RosterImportIssue(
                                displayRow, "Full Name", "INVALID_FORMAT",
                                "Full name must be at most " + MAX_NAME_LENGTH + " characters."));
                    }
                }
            }

            String normalizedEmail = null;
            if (rowErrors.stream().noneMatch(e -> "Email".equals(e.column()))) {
                normalizedEmail = ExcelWorkbookSupport.normalizeEmail(rawEmail);
                if (normalizedEmail.isEmpty()) {
                    rowErrors.add(new RosterImportIssue(
                            displayRow, "Email", "REQUIRED_FIELD_MISSING", "Email is required."));
                } else if (!ExcelWorkbookSupport.isValidEmail(normalizedEmail, MAX_EMAIL_LENGTH)) {
                    rowErrors.add(new RosterImportIssue(
                            displayRow, "Email", "INVALID_FORMAT", "Email address is invalid."));
                } else if (!seenEmails.add(normalizedEmail)) {
                    rowErrors.add(new RosterImportIssue(
                            displayRow, "Email", "USER_DUPLICATE_EMAIL",
                            "Duplicate email '" + normalizedEmail + "' in uploaded file."));
                }
            }

            String deptCode = rawDept == null || rawDept.isBlank()
                    ? null
                    : rawDept.strip().toUpperCase(Locale.ROOT);

            String phone = null;
            if (rawPhone != null && !rawPhone.isBlank()) {
                phone = rawPhone.strip();
                if (phone.length() > MAX_PHONE_LENGTH) {
                    rowErrors.add(new RosterImportIssue(
                            displayRow, "Phone", "INVALID_FORMAT",
                            "Phone must be at most " + MAX_PHONE_LENGTH + " characters."));
                }
            }

            RoleCode role = null;
            if (rawRole != null && !rawRole.isBlank()) {
                try {
                    role = RoleCode.valueOf(rawRole.strip().toUpperCase(Locale.ROOT));
                } catch (IllegalArgumentException exception) {
                    rowErrors.add(new RosterImportIssue(
                            displayRow, "Role", "INVALID_FORMAT",
                            "Unknown role '" + rawRole.strip() + "'."));
                }
            }

            ScopeType scope = null;
            if (rawScope != null && !rawScope.isBlank()) {
                try {
                    scope = ScopeType.valueOf(rawScope.strip().toUpperCase(Locale.ROOT));
                    if (scope != ScopeType.GLOBAL && scope != ScopeType.DEPARTMENT) {
                        rowErrors.add(new RosterImportIssue(
                                displayRow, "Scope", "INVALID_FORMAT",
                                "Bulk user import supports GLOBAL or DEPARTMENT scope only."));
                    }
                } catch (IllegalArgumentException exception) {
                    rowErrors.add(new RosterImportIssue(
                            displayRow, "Scope", "INVALID_FORMAT",
                            "Unknown scope '" + rawScope.strip() + "'."));
                }
            } else if (role != null) {
                scope = deptCode != null ? ScopeType.DEPARTMENT : ScopeType.GLOBAL;
            }

            if (scope == ScopeType.DEPARTMENT && deptCode == null) {
                rowErrors.add(new RosterImportIssue(
                        displayRow, "Department Code", "REQUIRED_FIELD_MISSING",
                        "Department Code is required for DEPARTMENT scope."));
            }
            if (scope != null && role == null) {
                rowErrors.add(new RosterImportIssue(
                        displayRow, "Role", "REQUIRED_FIELD_MISSING",
                        "Role is required when Scope is specified."));
            }

            if (rowErrors.isEmpty()) {
                validRows.add(new UserImportRow(
                        displayRow, normalizedName, normalizedEmail, deptCode, phone, role, scope));
            } else {
                errors.addAll(rowErrors);
            }
        }

        if (totalRows == 0) {
            throw new ValidationException("file", "No user rows found below the header.");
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
                case "name", "full name", "fullname" -> map.put("FULL_NAME", c);
                case "email", "email id", "e-mail" -> map.put("EMAIL", c);
                case "department", "department code", "dept", "dept code" -> map.put("DEPARTMENT_CODE", c);
                case "phone", "mobile" -> map.put("PHONE", c);
                case "role", "role code" -> map.put("ROLE", c);
                case "scope", "scope type" -> map.put("SCOPE", c);
                default -> { }
            }
        }
        return map;
    }
}
