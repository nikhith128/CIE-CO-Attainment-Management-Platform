package com.cie.attainment.excel;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cie.attainment.common.error.ValidationException;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;

class RosterExcelParserTest {

    private final RosterExcelParser parser = new RosterExcelParser();

    @Test
    void parsesValidWorkbookNormalizesUsnsAndSkipsBlankRows() throws IOException {
        byte[] bytes = workbook(sheet -> {
            Row header = sheet.createRow(0);
            header.createCell(0).setCellValue("USN");
            header.createCell(1).setCellValue("Full Name");
            header.createCell(2).setCellValue("Email");
            header.createCell(3).setCellValue("Admission Year");

            Row r1 = sheet.createRow(1);
            r1.createCell(0).setCellValue(" 1rv23 cs001 ");
            r1.createCell(1).setCellValue("  Asha K  ");
            r1.createCell(2).setCellValue("ASHA@EXAMPLE.EDU");
            r1.createCell(3).setCellValue(2023);

            // Row 2 deliberately left blank (e.g. trailing/sparse gap)
            sheet.createRow(2);

            Row r3 = sheet.createRow(3);
            r3.createCell(0).setCellValue("1RV23CS002");
            r3.createCell(1).setCellValue("Bharath");
        });

        RosterExcelParser.ParseResult result = parser.parse(bytes, "roster.xlsx", null);

        assertThat(result.totalRows()).isEqualTo(2);
        assertThat(result.errors()).isEmpty();
        assertThat(result.validRows()).hasSize(2);
        assertThat(result.validRows().get(0).usn()).isEqualTo("1RV23CS001");
        assertThat(result.validRows().get(0).fullName()).isEqualTo("Asha K");
        assertThat(result.validRows().get(0).email()).isEqualTo("asha@example.edu");
        assertThat(result.validRows().get(0).admissionYear()).isEqualTo(2023);
    }

    @Test
    void flagsDuplicateUsnInSameFile() throws IOException {
        byte[] bytes = workbook(sheet -> {
            Row header = sheet.createRow(0);
            header.createCell(0).setCellValue("USN");
            header.createCell(1).setCellValue("Name");

            Row r1 = sheet.createRow(1);
            r1.createCell(0).setCellValue("1RV23CS001");
            r1.createCell(1).setCellValue("Asha");

            Row r2 = sheet.createRow(2);
            r2.createCell(0).setCellValue("1rv23 cs001");
            r2.createCell(1).setCellValue("Duplicate");
        });

        RosterExcelParser.ParseResult result = parser.parse(bytes, "roster.xlsx", null);

        assertThat(result.totalRows()).isEqualTo(2);
        assertThat(result.errors()).hasSize(1);
        assertThat(result.errors().get(0).code()).isEqualTo("ROSTER_DUPLICATE_USN");
    }

    @Test
    void rejectsFormulaCellWithoutCachedValue() throws IOException {
        byte[] bytes = workbook(sheet -> {
            Row header = sheet.createRow(0);
            header.createCell(0).setCellValue("USN");
            header.createCell(1).setCellValue("Full Name");

            Row r1 = sheet.createRow(1);
            r1.createCell(0).setCellFormula("CONCAT(\"1RV\", \"23CS001\")");
            r1.createCell(1).setCellValue("Asha");
        });

        RosterExcelParser.ParseResult result = parser.parse(bytes, "roster.xlsx", null);

        assertThat(result.errors()).hasSize(1);
        assertThat(result.errors().get(0).code()).isEqualTo("IMPORT_FORMULA_WITHOUT_CACHED_VALUE");
    }

    @Test
    void rejectsMacroEnabledExtension() {
        assertThatThrownBy(() -> parser.parse(new byte[] {1, 2}, "roster.xlsm", null))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("Macro-enabled");
    }

    @Test
    void rejectsMissingRequiredHeaderColumns() throws IOException {
        byte[] bytes = workbook(sheet -> {
            Row header = sheet.createRow(0);
            header.createCell(0).setCellValue("Email");
            Row r1 = sheet.createRow(1);
            r1.createCell(0).setCellValue("a@example.edu");
        });

        assertThatThrownBy(() -> parser.parse(bytes, "roster.xlsx", null))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("USN");
    }

    private static byte[] workbook(java.util.function.Consumer<Sheet> populator) throws IOException {
        try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = wb.createSheet("Roster");
            populator.accept(sheet);
            wb.write(out);
            return out.toByteArray();
        }
    }
}
