package com.cie.attainment.excel;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cie.attainment.assessment.AssessmentQuestion;
import com.cie.attainment.common.error.ValidationException;
import com.cie.attainment.excel.MarksExcelParser.ParseResult;
import com.cie.attainment.marks.MarkStatus;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;

class MarksExcelParserTest {

    private static final Instant NOW = Instant.parse("2026-12-16T00:00:00Z");
    private final MarksExcelParser parser = new MarksExcelParser();

    @Test
    void parsesValidMarksAbsentZeroAndRejectsBadCells() throws IOException {
        UUID assessmentId = UUID.randomUUID();
        List<AssessmentQuestion> questions = List.of(
                new AssessmentQuestion(UUID.randomUUID(), assessmentId, null, null, 1, "1a", 1, "a", null, new BigDecimal("8.00"), NOW, NOW),
                new AssessmentQuestion(UUID.randomUUID(), assessmentId, null, null, 2, "1b", 1, "b", null, new BigDecimal("7.00"), NOW, NOW));

        byte[] bytes = buildWorkbook(wb -> {
            Sheet s = wb.createSheet("CIE-I");
            Row h = s.createRow(0);
            h.createCell(0).setCellValue("USN");
            h.createCell(1).setCellValue("1a");
            h.createCell(2).setCellValue("1b");

            Row r1 = s.createRow(1);
            r1.createCell(0).setCellValue(" 1bm24cs001 ");
            r1.createCell(1).setCellValue(0);
            r1.createCell(2).setCellValue("AB");

            Row r2 = s.createRow(2);
            r2.createCell(0).setCellValue("1BM24CS002");
            r2.createCell(1).setCellValue(9.5); // over max 8.00
            r2.createCell(2).setCellValue(-1);  // negative

            Row r3 = s.createRow(3);
            r3.createCell(0).setCellValue("1BM24CS001"); // duplicate USN
            r3.createCell(1).setCellValue(5);
        });

        ParseResult result = parser.parse(bytes, "cie1.xlsx", null, questions);
        assertThat(result.sheetName()).isEqualTo("CIE-I");
        assertThat(result.totalRows()).isEqualTo(3);
        assertThat(result.validRows()).hasSize(1);
        assertThat(result.validRows().get(0).usn()).isEqualTo("1BM24CS001");
        assertThat(result.validRows().get(0).cells()).extracting(c -> c.status())
                .containsExactly(MarkStatus.ENTERED, MarkStatus.ABSENT);
        assertThat(result.errors()).extracting(RosterImportIssue::code)
                .contains("MARKS_EXCEEDS_MAX", "MARKS_NEGATIVE", "ROSTER_DUPLICATE_USN");
    }

    @Test
    void rejectsMacrosAndFormulaCellsWithoutCachedValue() throws IOException {
        List<AssessmentQuestion> questions = List.of(
                new AssessmentQuestion(UUID.randomUUID(), UUID.randomUUID(), null, null, 1, "1a", 1, "a", null, new BigDecimal("8.00"), NOW, NOW));

        byte[] dummy = buildWorkbook(wb -> wb.createSheet("CIE-I"));
        assertThatThrownBy(() -> parser.parse(dummy, "cie1.xlsm", null, questions))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("Macro-enabled");

        byte[] formulaBytes = buildWorkbook(wb -> {
            Sheet s = wb.createSheet("CIE-I");
            Row h = s.createRow(0);
            h.createCell(0).setCellValue("USN");
            h.createCell(1).setCellValue("1a");
            Row r1 = s.createRow(1);
            r1.createCell(0).setCellValue("1BM24CS001");
            r1.createCell(1).setCellFormula("SUM(A1:A2)");
        });

        ParseResult result = parser.parse(formulaBytes, "cie1.xlsx", null, questions);
        assertThat(result.errors()).extracting(RosterImportIssue::code)
                .containsExactly("IMPORT_FORMULA_WITHOUT_CACHED_VALUE");
    }

    @Test
    void sanitizesFormulaInjectionOnExportText() {
        assertThat(SpreadsheetSanitizer.sanitizeCellText("=cmd|' /C calc'!A0")).startsWith("'=cmd");
        assertThat(SpreadsheetSanitizer.sanitizeCellText("+SUM(1,2)")).startsWith("'+");
        assertThat(SpreadsheetSanitizer.sanitizeCellText("-1+1")).startsWith("'-");
        assertThat(SpreadsheetSanitizer.sanitizeCellText("@SUM")).startsWith("'@");
        assertThat(SpreadsheetSanitizer.sanitizeCellText("1BM24CS001")).isEqualTo("1BM24CS001");
    }

    private interface WorkbookWriter {
        void write(XSSFWorkbook wb);
    }

    private static byte[] buildWorkbook(WorkbookWriter writer) throws IOException {
        try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            writer.write(wb);
            wb.write(out);
            return out.toByteArray();
        }
    }
}
