package com.cie.attainment.course.web.dto;

import com.cie.attainment.course.CoPoMapping;
import com.cie.attainment.course.CoPoMappingService.CoPoMatrixView;
import com.cie.attainment.course.ProgramOutcome;
import com.cie.attainment.course.ProgramSpecificOutcome;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Full CO-to-PO/PSO mapping matrix view for a course. */
public record CoPoMappingMatrixResponse(
        UUID courseId,
        List<CourseOutcomeResponse> courseOutcomes,
        List<ProgramOutcomeItem> programOutcomes,
        List<ProgramSpecificOutcomeItem> programSpecificOutcomes,
        List<CoPoMappingItem> mappings,
        List<CoPoMappingItem> history,
        boolean calculationStale) {

    public record ProgramOutcomeItem(UUID id, String code, String title, String statement) {
        public static ProgramOutcomeItem from(ProgramOutcome po) {
            return new ProgramOutcomeItem(po.id(), po.code(), po.title(), po.statement());
        }
    }

    public record ProgramSpecificOutcomeItem(UUID id, String code, String title, String statement) {
        public static ProgramSpecificOutcomeItem from(ProgramSpecificOutcome pso) {
            return new ProgramSpecificOutcomeItem(pso.id(), pso.code(), pso.title(), pso.statement());
        }
    }

    public record CoPoMappingItem(
            UUID id,
            UUID courseOutcomeId,
            String coCode,
            UUID programOutcomeId,
            String poCode,
            UUID programSpecificOutcomeId,
            String psoCode,
            int strength,
            int versionNo,
            UUID supersedesId,
            Instant effectiveFrom,
            Instant supersededAt,
            String changeReason) {

        public static CoPoMappingItem from(CoPoMapping m) {
            return new CoPoMappingItem(
                    m.id(),
                    m.courseOutcomeId(),
                    m.coCode(),
                    m.programOutcomeId(),
                    m.poCode(),
                    m.programSpecificOutcomeId(),
                    m.psoCode(),
                    m.strength(),
                    m.versionNo(),
                    m.supersedesId(),
                    m.effectiveFrom(),
                    m.supersededAt(),
                    m.changeReason());
        }
    }

    public static CoPoMappingMatrixResponse from(CoPoMatrixView view) {
        return new CoPoMappingMatrixResponse(
                view.courseId(),
                view.courseOutcomes().stream().map(CourseOutcomeResponse::from).toList(),
                view.programOutcomes().stream().map(ProgramOutcomeItem::from).toList(),
                view.programSpecificOutcomes().stream()
                        .map(ProgramSpecificOutcomeItem::from)
                        .toList(),
                view.mappings().stream().map(CoPoMappingItem::from).toList(),
                view.history().stream().map(CoPoMappingItem::from).toList(),
                view.calculationStale());
    }
}
