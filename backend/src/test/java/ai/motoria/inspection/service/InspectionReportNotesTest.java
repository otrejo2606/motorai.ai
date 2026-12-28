package ai.motoria.inspection.service;

import ai.motoria.common.port.CertificationSnapshot;
import ai.motoria.common.port.CertificationStatusPort;
import ai.motoria.common.port.MediaPort;
import ai.motoria.common.port.PartnerSchedulingPort;
import ai.motoria.common.port.VehicleRegistryPort;
import ai.motoria.inspection.domain.ChecklistOutcome;
import ai.motoria.inspection.domain.ChecklistResult;
import ai.motoria.inspection.domain.Inspection;
import ai.motoria.inspection.domain.InspectionMode;
import ai.motoria.inspection.dto.InspectionReport;
import ai.motoria.inspection.repository.ChecklistItemRepository;
import ai.motoria.inspection.repository.ChecklistResultRepository;
import ai.motoria.inspection.repository.DamageFindingRepository;
import ai.motoria.inspection.repository.InspectionAlertRepository;
import ai.motoria.inspection.repository.InspectionPhotoRepository;
import ai.motoria.inspection.repository.ObdCodeRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** B6: the public report of an inspection never carries the internal notes of the workshop on each item. */
class InspectionReportNotesTest {

    private InspectionReportService service;
    private Inspection inspection;
    private CertificationSnapshot certification;

    @BeforeEach
    void setUp() {
        service = new InspectionReportService();
        service.inspectionAccess = mock(InspectionAccess.class);
        service.photoRepository = mock(InspectionPhotoRepository.class);
        service.findingRepository = mock(DamageFindingRepository.class);
        service.alertRepository = mock(InspectionAlertRepository.class);
        service.checklistItemRepository = mock(ChecklistItemRepository.class);
        service.checklistResultRepository = mock(ChecklistResultRepository.class);
        service.obdCodeRepository = mock(ObdCodeRepository.class);
        service.certificationStatusPort = mock(CertificationStatusPort.class);
        service.partnerSchedulingPort = mock(PartnerSchedulingPort.class);
        service.vehicleRegistryPort = mock(VehicleRegistryPort.class);
        service.mediaPort = mock(MediaPort.class);
        service.obdSettings = new ObdSettings();

        inspection = Inspection.open(java.util.UUID.randomUUID(), java.util.UUID.randomUUID(),
                java.util.UUID.randomUUID(), "CR", "ABC123", InspectionMode.values()[0], 50000,
                BigDecimal.TEN, "CRC", Instant.now());
        certification = new CertificationSnapshot(java.util.UUID.randomUUID(), inspection.getId(),
                inspection.getListingId(), "GOLD", CertificationSnapshot.STATUS_ACTIVE, Instant.now(),
                Instant.now().plusSeconds(86_400));
        when(service.inspectionAccess.find(inspection.getId())).thenReturn(inspection);
        when(service.certificationStatusPort.findByInspection(inspection.getId()))
                .thenReturn(Optional.of(certification));
        when(service.checklistResultRepository.listByInspection(inspection.getId())).thenReturn(List.of(
                ChecklistResult.record(inspection.getId(), "BRAKES", ChecklistOutcome.ATTENTION,
                        "Cliente pidió no reportar el disco trasero")));
    }

    @Test
    void thePublicReportHasNoWorkshopNotes() {
        InspectionReport report = service.report(inspection.getId());

        assertEquals(1, report.checklist().size());
        assertEquals(ChecklistOutcome.ATTENTION, report.checklist().get(0).result());
        assertNull(report.checklist().get(0).notes());
    }

    @Test
    void theSellerStillReadsThem() {
        when(service.inspectionAccess.isSeller(inspection)).thenReturn(true);

        InspectionReport report = service.report(inspection.getId());

        assertEquals("Cliente pidió no reportar el disco trasero", report.checklist().get(0).notes());
    }
}
