package ai.motoria.garage.service;

import ai.motoria.common.port.InspectionHistoryPort;
import ai.motoria.common.port.VerificationReportPort;
import ai.motoria.garage.domain.GarageCar;
import ai.motoria.garage.domain.GarageReport;
import ai.motoria.garage.domain.GarageReportKind;
import ai.motoria.garage.domain.GarageReportSource;
import ai.motoria.garage.repository.GarageReportRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Links the reports that already exist for the plate of a car and its owner (add-mi-garaje): the delivered
 * verification orders the owner asked for and the completed inspections (and certifications) of the listings the owner
 * published for that plate. A report the owner removed is never linked again. Runs in the caller's transaction.
 */
@ApplicationScoped
public class GarageReportLinker {

    @Inject
    VerificationReportPort verificationReportPort;

    @Inject
    InspectionHistoryPort inspectionHistoryPort;

    @Inject
    GarageReportRepository reports;

    /**
     * @param existing every row of the car, removed ones included
     * @return the rows of the car after linking (existing plus new)
     */
    public List<GarageReport> link(GarageCar car, List<GarageReport> existing) {
        Set<String> known = new HashSet<>();
        for (GarageReport report : existing) {
            known.add(report.getKind() + ":" + report.getSourceId());
        }
        List<GarageReport> all = new ArrayList<>(existing);
        for (VerificationReportPort.DeliveredReport report
                : verificationReportPort.listDeliveredByPlate(car.getOwnerId(), car.getPlateKey())) {
            if (known.add(GarageReportKind.VERIFICATION + ":" + report.orderId())) {
                all.add(persist(GarageReport.link(car.getId(), GarageReportKind.VERIFICATION, report.orderId(),
                        report.code(), null, dateOf(report.deliveredAt()), GarageReportSource.AUTO)));
            }
        }
        for (InspectionHistoryPort.CompletedInspection inspection
                : inspectionHistoryPort.completedOfSeller(car.getOwnerId(), car.getPlateKey())) {
            if (known.add(GarageReportKind.INSPECTION + ":" + inspection.inspectionId())) {
                all.add(persist(GarageReport.link(car.getId(), GarageReportKind.INSPECTION, inspection.inspectionId(),
                        null, inspection.finalLevel(), dateOf(inspection.decidedAt()), GarageReportSource.AUTO)));
            }
        }
        all.sort((first, second) -> second.getReportDate().compareTo(first.getReportDate()));
        return all;
    }

    private GarageReport persist(GarageReport report) {
        reports.persist(report);
        return report;
    }

    private static Instant dateOf(Instant value) {
        return value == null ? Instant.now() : value;
    }
}
