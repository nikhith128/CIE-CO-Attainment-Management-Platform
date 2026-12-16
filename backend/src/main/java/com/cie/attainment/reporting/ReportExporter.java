package com.cie.attainment.reporting;

import com.cie.attainment.excel.SpreadsheetSanitizer;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Component;

/** Renders immutable {@link ReportSnapshot} payloads to sanitized XLSX or CSV bytes. */
@Component
public class ReportExporter {

    private static final List<String> CO_HEADERS = List.of(
            "CO Code",
            "Students Counted",
            "Students Meeting Target",
            "Formative %",
            "Formative Level",
            "Summative %",
            "Summative Level",
            "Direct Attainment",
            "Indirect %",
            "Indirect Level",
            "Final Attainment",
            "Target %",
            "Gap %");

    public byte[] render(ReportSnapshot snapshot, ExportFormat format) {
        return switch (format) {
            case XLSX -> renderXlsx(snapshot);
            case CSV -> renderCsv(snapshot);
        };
    }

    private byte[] renderXlsx(ReportSnapshot snapshot) {
        try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = wb.createSheet("Report");
            int rowIdx = 0;
            for (List<String> metaRow : metadataRows(snapshot)) {
                Row row = sheet.createRow(rowIdx++);
                for (int c = 0; c < metaRow.size(); c++) {
                    row.createCell(c).setCellValue(SpreadsheetSanitizer.sanitizeCellText(metaRow.get(c)));
                }
            }
            rowIdx++; // blank separator

            Row header = sheet.createRow(rowIdx++);
            for (int c = 0; c < CO_HEADERS.size(); c++) {
                header.createCell(c).setCellValue(SpreadsheetSanitizer.sanitizeCellText(CO_HEADERS.get(c)));
            }

            for (List<String> dataRow : coDataRows(snapshot)) {
                Row row = sheet.createRow(rowIdx++);
                for (int c = 0; c < dataRow.size(); c++) {
                    row.createCell(c).setCellValue(SpreadsheetSanitizer.sanitizeCellText(dataRow.get(c)));
                }
            }
            wb.write(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException("Failed to generate XLSX export", e);
        }
    }

    private byte[] renderCsv(ReportSnapshot snapshot) {
        StringBuilder sb = new StringBuilder();
        for (List<String> metaRow : metadataRows(snapshot)) {
            appendCsvLine(sb, metaRow);
        }
        sb.append('\n');
        appendCsvLine(sb, CO_HEADERS);
        for (List<String> dataRow : coDataRows(snapshot)) {
            appendCsvLine(sb, dataRow);
        }
        return sb.toString().getBytes(StandardCharsets.UTF_8);
    }

    private static void appendCsvLine(StringBuilder sb, List<String> cells) {
        for (int i = 0; i < cells.size(); i++) {
            if (i > 0) {
                sb.append(',');
            }
            String safe = SpreadsheetSanitizer.sanitizeCellText(cells.get(i));
            boolean quote = safe.contains(",") || safe.contains("\"") || safe.contains("\n") || safe.contains("\r");
            if (quote) {
                sb.append('"').append(safe.replace("\"", "\"\"")).append('"');
            } else {
                sb.append(safe);
            }
        }
        sb.append('\n');
    }

    private static List<List<String>> metadataRows(ReportSnapshot s) {
        Map<String, Object> data = s.reportData() == null ? Map.of() : s.reportData();
        Map<String, Object> policy = s.policyUsed() == null ? Map.of() : s.policyUsed();
        return List.of(
                List.of("Report Type", s.reportType().name()),
                List.of("Course Code", str(data.get("courseCode"))),
                List.of("Course Title", str(data.get("courseTitle"))),
                List.of("Snapshot ID", s.id().toString()),
                List.of("Snapshot Version", String.valueOf(s.versionNo())),
                List.of("Calculation Run ID", s.calculationRunId() == null ? "" : s.calculationRunId().toString()),
                List.of("Policy Version", str(policy.get("versionName"))),
                List.of("Generated At (UTC)", s.generatedAt().toString()));
    }

    @SuppressWarnings("unchecked")
    private static List<List<String>> coDataRows(ReportSnapshot s) {
        Map<String, Object> data = s.reportData() == null ? Map.of() : s.reportData();
        Object raw = data.get("coAttainments");
        if (!(raw instanceof List<?> items)) {
            return List.of();
        }
        return items.stream()
                .filter(Map.class::isInstance)
                .map(m -> (Map<String, Object>) m)
                .map(row -> List.of(
                        str(row.get("coCode")),
                        str(row.get("studentsCounted")),
                        str(row.get("studentsMeetingTarget")),
                        str(row.get("formativePercent")),
                        str(row.get("formativeLevel")),
                        str(row.get("summativePercent")),
                        str(row.get("summativeLevel")),
                        str(row.get("directAttainment")),
                        str(row.get("indirectPercent")),
                        str(row.get("indirectLevel")),
                        str(row.get("finalAttainment")),
                        str(row.get("targetLevel")),
                        str(row.get("gapToTarget"))))
                .toList();
    }

    private static String str(Object value) {
        return value == null ? "" : String.valueOf(value);
    }
}
