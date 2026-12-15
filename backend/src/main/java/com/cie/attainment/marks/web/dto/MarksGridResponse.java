package com.cie.attainment.marks.web.dto;

import com.cie.attainment.assessment.AssessmentStatus;
import com.cie.attainment.assessment.web.dto.AssessmentQuestionResponse;
import com.cie.attainment.marks.EntrySource;
import com.cie.attainment.marks.MarkStatus;
import com.cie.attainment.marks.MarksService.EnrolledStudentHeader;
import com.cie.attainment.marks.MarksService.MarksGrid;
import com.cie.attainment.marks.StudentMark;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Assessment marks grid response preserving explicit mark states ({@code docs/10} §6.4). */
public record MarksGridResponse(
        UUID assessmentId,
        UUID courseId,
        AssessmentStatus assessmentStatus,
        long version,
        List<EnrolledStudentHeader> students,
        List<AssessmentQuestionResponse> questions,
        List<MarkCellItem> marks) {

    public record MarkCellItem(
            UUID id,
            UUID studentId,
            UUID questionId,
            BigDecimal obtainedMarks,
            BigDecimal maxMarks,
            MarkStatus status,
            EntrySource entrySource,
            String remarks,
            Instant updatedAt) {

        public static MarkCellItem from(StudentMark mark) {
            return new MarkCellItem(
                    mark.id(),
                    mark.studentId(),
                    mark.questionId(),
                    mark.obtainedMarks(),
                    mark.maxMarks(),
                    mark.markStatus(),
                    mark.entrySource(),
                    mark.remarks(),
                    mark.updatedAt());
        }
    }

    public static MarksGridResponse from(MarksGrid grid) {
        return new MarksGridResponse(
                grid.assessmentId(),
                grid.courseId(),
                grid.assessmentStatus(),
                grid.version(),
                grid.students(),
                grid.questions().stream().map(AssessmentQuestionResponse::from).toList(),
                grid.marks().stream().map(MarkCellItem::from).toList());
    }
}
