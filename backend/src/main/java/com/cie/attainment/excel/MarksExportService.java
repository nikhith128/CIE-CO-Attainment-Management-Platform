package com.cie.attainment.excel;

import com.cie.attainment.assessment.Assessment;
import com.cie.attainment.assessment.AssessmentQuestion;
import com.cie.attainment.assessment.AssessmentRepository;
import com.cie.attainment.audit.AuditAction;
import com.cie.attainment.audit.AuditService;
import com.cie.attainment.auth.permission.AuthorizationService;
import com.cie.attainment.auth.permission.Permission;
import com.cie.attainment.common.error.NotFoundException;
import com.cie.attainment.marks.MarkStatus;
import com.cie.attainment.marks.MarksService;
import com.cie.attainment.marks.MarksService.EnrolledStudentHeader;
import com.cie.attainment.marks.MarksService.MarksGrid;
import com.cie.attainment.marks.StudentMark;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Exports current assessment marks as a sanitized `.xlsx` workbook (`docs/10` §6.4 & §6.6).
 */
@Service
public class MarksExportService {

    public record ExportedWorkbook(String fileName, byte[] content) {
    }

    private final MarksService marksService;
    private final AssessmentRepository assessments;
    private final AuthorizationService authorization;
    private final AuditService audit;

    public MarksExportService(
            MarksService marksService,
            AssessmentRepository assessments,
            AuthorizationService authorization,
            AuditService audit) {
        this.marksService = marksService;
        this.assessments = assessments;
        this.authorization = authorization;
        this.audit = audit;
    }

    @Transactional
    public ExportedWorkbook exportMarksWorkbook(UUID assessmentId) {
        UUID institutionId = authorization.currentInstitutionId();
        Assessment assessment = assessments.findById(institutionId, assessmentId)
                .orElseThrow(() -> new NotFoundException("Assessment", assessmentId));
        authorization.requireCourse(
                Permission.MARKS_READ, assessment.courseId(), assessment.departmentId());

        MarksGrid grid = marksService.getMarksGrid(assessmentId);
        Map<String, StudentMark> cellMap = new HashMap<>();
        for (StudentMark mark : grid.marks()) {
            cellMap.put(mark.studentId() + ":" + mark.questionId(), mark);
        }

        byte[] bytes = buildWorkbookBytes(grid, cellMap);
        String filename = SpreadsheetSanitizer.sanitizeFilename(
                assessment.assessmentName() + "-marks", "assessment-marks") + ".xlsx";

        audit.record(
                AuditAction.EXPORT,
                "assessments",
                assessmentId,
                null,
                Map.<String, Object>of(
                        "courseId", assessment.courseId(),
                        "studentCount", grid.students().size(),
                        "questionCount", grid.questions().size()),
                "MARKS_EXPORTED");

        return new ExportedWorkbook(filename, bytes);
    }

    private byte[] buildWorkbookBytes(MarksGrid grid, Map<String, StudentMark> cellMap) {
        try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = wb.createSheet("Marks");
            Row header = sheet.createRow(0);
            header.createCell(0).setCellValue("USN");
            header.createCell(1).setCellValue("Full Name");

            List<AssessmentQuestion> questions = grid.questions();
            for (int i = 0; i < questions.size(); i++) {
                header.createCell(i + 2)
                        .setCellValue(SpreadsheetSanitizer.sanitizeCellText(
                                questions.get(i).questionLabel()));
            }

            int rowIdx = 1;
            for (EnrolledStudentHeader student : grid.students()) {
                Row row = sheet.createRow(rowIdx++);
                row.createCell(0).setCellValue(SpreadsheetSanitizer.sanitizeCellText(student.usn()));
                row.createCell(1).setCellValue(SpreadsheetSanitizer.sanitizeCellText(student.fullName()));
                for (int qIdx = 0; qIdx < questions.size(); qIdx++) {
                    StudentMark cell = cellMap.get(student.studentId() + ":" + questions.get(qIdx).id());
                    if (cell == null || cell.markStatus() == MarkStatus.NOT_ENTERED) {
                        continue;
                    }
                    if (cell.markStatus() == MarkStatus.ENTERED && cell.obtainedMarks() != null) {
                        row.createCell(qIdx + 2).setCellValue(cell.obtainedMarks().doubleValue());
                    } else {
                        row.createCell(qIdx + 2).setCellValue(cell.markStatus().name());
                    }
                }
            }

            wb.write(out);
            return out.toByteArray();
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to build marks export workbook.", ex);
        }
    }
}
