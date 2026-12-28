package ai.motoria.inspection.service;

import ai.motoria.common.port.ListingInspectionPort;
import ai.motoria.common.port.ListingInspectionSnapshot;
import ai.motoria.inspection.domain.Inspection;
import ai.motoria.inspection.domain.InspectionMode;
import ai.motoria.inspection.domain.InspectionStatus;
import ai.motoria.inspection.repository.InspectionRepository;
import jakarta.persistence.LockModeType;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** add-cobros-motoria: an inspection with a fee is analysed or booked only after its charge is paid. */
@ExtendWith(MockitoExtension.class)
class InspectionPaymentsTest {

    private static final UUID CHARGE = UUID.randomUUID();

    @Mock
    InspectionRepository inspectionRepository;

    @Mock
    ListingInspectionPort listingInspectionPort;

    @Mock
    InspectionRequestService requestService;

    @InjectMocks
    InspectionPayments payments;

    private Inspection awaiting(InspectionMode mode) {
        Inspection inspection = Inspection.openAwaitingPayment(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                "CR", "BCD123", mode, 50_000, new BigDecimal("15000"), "CRC", Instant.now());
        inspection.attachCharge(CHARGE);
        when(inspectionRepository.findByIdOptional(inspection.getId(), LockModeType.PESSIMISTIC_WRITE))
                .thenReturn(Optional.of(inspection));
        return inspection;
    }

    @Test
    void anUnpaidInspectionIsNeitherAnalysedNorSubmitted() {
        Inspection inspection = Inspection.openAwaitingPayment(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                "CR", "BCD123", InspectionMode.REMOTE, null, new BigDecimal("15000"), "CRC", Instant.now());

        assertEquals(InspectionStatus.AWAITING_PAYMENT, inspection.getStatus());
        assertNull(inspection.getSubmittedAt());
        assertTrue(InspectionStatus.AWAITING_PAYMENT.isActive());
    }

    @Test
    void aPaidRemoteInspectionGoesToTheAnalysisWithTheCurrentPhotos() {
        Inspection inspection = awaiting(InspectionMode.REMOTE);
        ListingInspectionSnapshot listing = new ListingInspectionSnapshot(inspection.getListingId(),
                inspection.getSellerId(), inspection.getVehicleId(), "CR", "PUBLISHED", 50_000, List.of(), "CAR");
        when(listingInspectionPort.findForInspection(inspection.getListingId())).thenReturn(Optional.of(listing));

        assertTrue(payments.onPaid(inspection.getId(), CHARGE));

        assertEquals(InspectionStatus.ANALYZING, inspection.getStatus());
        verify(requestService).submitRemote(inspection, listing);
    }

    @Test
    void aPaidPartnerInspectionWaitsForItsAppointment() {
        Inspection inspection = awaiting(InspectionMode.PARTNER);

        assertTrue(payments.onPaid(inspection.getId(), CHARGE));

        assertEquals(InspectionStatus.AWAITING_APPOINTMENT, inspection.getStatus());
        verify(requestService, never()).submitRemote(any(), any());
    }

    @Test
    void aCancelledInspectionAsksForTheRefund() {
        Inspection inspection = awaiting(InspectionMode.PARTNER);
        inspection.cancel();

        assertFalse(payments.onPaid(inspection.getId(), CHARGE));
        assertEquals(InspectionStatus.CANCELLED, inspection.getStatus());
    }

    @Test
    void anotherChargeDoesNotUnlockTheInspection() {
        Inspection inspection = awaiting(InspectionMode.PARTNER);

        assertFalse(payments.onPaid(inspection.getId(), UUID.randomUUID()));
        assertEquals(InspectionStatus.AWAITING_PAYMENT, inspection.getStatus());
    }

    @Test
    void anUnpaidChargeCancelsTheInspection() {
        Inspection inspection = awaiting(InspectionMode.REMOTE);

        payments.onUnpaid(inspection.getId(), CHARGE);

        assertEquals(InspectionStatus.CANCELLED, inspection.getStatus());
    }
}
