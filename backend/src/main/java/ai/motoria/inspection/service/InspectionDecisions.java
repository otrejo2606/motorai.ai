package ai.motoria.inspection.service;

import ai.motoria.inspection.domain.Inspection;
import ai.motoria.inspection.domain.InspectionStatus;
import ai.motoria.inspection.domain.OdometerReading;
import ai.motoria.inspection.domain.ReadingSource;
import ai.motoria.inspection.repository.OdometerReadingRepository;

/**
 * Side effects of closing an inspection with a decision, shared by the automatic close and the analyst.
 */
final class InspectionDecisions {

    private InspectionDecisions() {
    }

    /**
     * A COMPLETED inspection confirms the odometer reading it used (the analyst's when typed, the model's otherwise),
     * so it feeds the rollback rule of later inspections of the same plate. A rejected inspection confirms nothing.
     */
    static void confirmReadings(OdometerReadingRepository repository, Inspection inspection) {
        if (inspection.getStatus() != InspectionStatus.COMPLETED || inspection.getOdometerKm() == null) {
            return;
        }
        ReadingSource used = inspection.getOdometerSource() == null ? ReadingSource.AI_PHOTO : inspection.getOdometerSource();
        repository.findByInspectionAndSource(inspection.getId(), used).ifPresent(OdometerReading::confirm);
    }
}
