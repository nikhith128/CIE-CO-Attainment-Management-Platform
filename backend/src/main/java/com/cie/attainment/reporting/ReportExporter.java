package com.cie.attainment.reporting;

import com.cie.attainment.excel.SpreadsheetSanitizer;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Component;

/** Renders immutable {@link ReportSnapshot} payloads to sanitized XLSX, CSV, or PDF (PDFBox) bytes. */
@Component
public class ReportExporter {

    static {
        if (System.getProperty("pdfbox.fontcache") == null) {
            System.setProperty("pdfbox.fontcache", System.getProperty("java.io.tmpdir"));
        }
    }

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

    private static final List<String> PO_HEADERS = List.of(
            "Type", "Code", "Basis", "Weighted Sum", "Max Weight", "Percentage %", "Grade");

    public byte[] render(ReportSnapshot snapshot, ExportFormat format) {
        return switch (format) {
            case XLSX -> renderXlsx(snapshot);
            case CSV -> renderCsv(snapshot);
            case PDF -> renderPdf(snapshot);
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
            rowIdx++;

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

            List<List<String>> poRows = poDataRows(snapshot);
            if (!poRows.isEmpty()) {
                rowIdx++;
                Row poHeader = sheet.createRow(rowIdx++);
                for (int c = 0; c < PO_HEADERS.size(); c++) {
                    poHeader.createCell(c).setCellValue(SpreadsheetSanitizer.sanitizeCellText(PO_HEADERS.get(c)));
                }
                for (List<String> poRow : poRows) {
                    Row row = sheet.createRow(rowIdx++);
                    for (int c = 0; c < poRow.size(); c++) {
                        row.createCell(c).setCellValue(SpreadsheetSanitizer.sanitizeCellText(poRow.get(c)));
                    }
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
        List<List<String>> poRows = poDataRows(snapshot);
        if (!poRows.isEmpty()) {
            sb.append('\n');
            appendCsvLine(sb, PO_HEADERS);
            for (List<String> poRow : poRows) {
                appendCsvLine(sb, poRow);
            }
        }
        return sb.toString().getBytes(StandardCharsets.UTF_8);
    }

    private byte[] renderPdf(ReportSnapshot snapshot) {
        try (PDDocument doc = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            PDType1Font boldFont = new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD);
            PDType1Font regularFont = new PDType1Font(Standard14Fonts.FontName.HELVETICA);

            PdfCursor cursor = new PdfCursor(doc, boldFont, regularFont);
            cursor.writeLine("CIE & CO Attainment Management Platform - Official Report [PROVISIONAL]", true, 12);
            cursor.advance(6);

            for (List<String> meta : metadataRows(snapshot)) {
                cursor.writeLine(meta.get(0) + ": " + sanitizePdfText(meta.get(1)), false, 9);
            }
            cursor.advance(10);

            cursor.writeLine("Course Outcome (CO) Attainment", true, 11);
            cursor.writeLine("CO   | Count | Meet | Form % | FLvl | Summ % | SLvl | Direct | Indir % | ILvl | Target | Gap", true, 8);
            for (List<String> r : coDataRows(snapshot)) {
                String line = String.format(
                        "%-4s | %-5s | %-4s | %-6s | %-4s | %-6s | %-4s | %-6s | %-7s | %-4s | %-6s | %s",
                        r.get(0), r.get(1), r.get(2), r.get(3), r.get(4), r.get(5),
                        r.get(6), r.get(7), r.get(8), r.get(9), r.get(11), r.get(12));
                cursor.writeLine(sanitizePdfText(line), false, 8);
            }

            List<List<String>> poRows = poDataRows(snapshot);
            if (!poRows.isEmpty()) {
                cursor.advance(10);
                cursor.writeLine("PO / PSO Attainment (Direct & Indirect Separated)", true, 11);
                cursor.writeLine("Type | Code  | Basis    | Weighted Sum | Max Weight | Pct %   | Grade", true, 8);
                for (List<String> r : poRows) {
                    String line = String.format(
                            "%-4s | %-5s | %-8s | %-12s | %-10s | %-7s | %s",
                            r.get(0), r.get(1), r.get(2), r.get(3), r.get(4), r.get(5), r.get(6));
                    cursor.writeLine(sanitizePdfText(line), false, 8);
                }
            }

            cursor.close();
            doc.save(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException("Failed to generate PDF export", e);
        }
    }

    private static String sanitizePdfText(String text) {
        if (text == null) {
            return "";
        }
        // Standard 14 Helvetica uses WinAnsiEncoding; replace unsupported control/non-ASCII chars cleanly.
        return text.replaceAll("[\\p{Cntrl}&&[^\t]]", " ")
                .replaceAll("[^\\x20-\\x7E]", "?");
    }

    private static final class PdfCursor {
        private static final float MARGIN_X = 40f;
        private static final float START_Y = 795f;
        private static final float MIN_Y = 50f;
        private final PDDocument doc;
        private final PDType1Font bold;
        private final PDType1Font regular;
        private PDPageContentStream stream;
        private float y;
        private int pageNumber = 0;

        private PdfCursor(PDDocument doc, PDType1Font bold, PDType1Font regular) throws IOException {
            this.doc = doc;
            this.bold = bold;
            this.regular = regular;
            newPage();
        }

        private void newPage() throws IOException {
            if (stream != null) {
                stream.close();
            }
            pageNumber++;
            PDPage page = new PDPage(PDRectangle.A4);
            doc.addPage(page);
            stream = new PDPageContentStream(doc, page);
            y = START_Y;
            stream.beginText();
            stream.setFont(regular, 8);
            stream.newLineAtOffset(MARGIN_X, 25f);
            stream.showText("Page " + pageNumber + " | Policy-versioned snapshot export");
            stream.endText();
        }

        private void writeLine(String text, boolean isBold, int fontSize) throws IOException {
            float lineHeight = fontSize + 5f;
            if (y - lineHeight < MIN_Y) {
                newPage();
            }
            stream.beginText();
            stream.setFont(isBold ? bold : regular, fontSize);
            stream.newLineAtOffset(MARGIN_X, y);
            stream.showText(text);
            stream.endText();
            y -= lineHeight;
        }

        private void advance(float pts) {
            y -= pts;
        }

        private void close() throws IOException {
            if (stream != null) {
                stream.close();
            }
        }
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
                List.of("Snapshot Status", s.status().name()),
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

    @SuppressWarnings("unchecked")
    private static List<List<String>> poDataRows(ReportSnapshot s) {
        Map<String, Object> data = s.reportData() == null ? Map.of() : s.reportData();
        Object raw = data.get("poPsoResults");
        if (!(raw instanceof List<?> items)) {
            return List.of();
        }
        return items.stream()
                .filter(Map.class::isInstance)
                .map(m -> (Map<String, Object>) m)
                .map(row -> List.of(
                        str(row.get("targetType")),
                        str(row.get("targetCode")),
                        str(row.get("basis")),
                        str(row.get("weightedSum")),
                        str(row.get("maxWeight")),
                        str(row.get("percentage")),
                        str(row.get("grade"))))
                .toList();
    }

    private static String str(Object value) {
        return value == null ? "" : String.valueOf(value);
    }
}
