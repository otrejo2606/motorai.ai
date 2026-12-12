package ai.motoria.inspection.service;

import ai.motoria.common.domain.ChargePurpose;
import ai.motoria.common.port.ListingInspectionPort;
import ai.motoria.common.port.ListingInspectionSnapshot;
import ai.motoria.common.port.PaidServicePort;
import ai.motoria.inspection.domain.Inspection;
import ai.motoria.inspection.domain.InspectionMode;
import ai.motoria.inspection.repository.InspectionRepository;
import io.quarkus.logging.Log;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.LockModeType;

import java.time.Instant;
import java.util.UUID;

/**
 * Payment of a certification (add-cobros-motoria): paid, a REMOTE inspection takes the listing's photos as they are
 * now and goes to the analysis, a PARTNER one waits for its appointment; unpaid, it is cancelled and the listing can
 * request another.
 */
@ApplicationScoped
public class InspectionPayments implements PaidServicePort {

    @Inject
    InspectionRepository inspectionRepository;

    @Inject
    ListingInspectionPort listingInspectionPort;

    @Inject
    InspectionRequestService requestService;

    @Override
    public ChargePurpose purpose() {
        return ChargePurpose.INSPECTION;
    }

    @Override
    public boolean onPaid(UUID referenceId, UUID chargeId) {
        Inspection inspection = inspectionRepository.findByIdOptional(referenceId, LockModeType.PESSIMISTIC_WRITE)
                .orElse(null);
        if (inspection == null) {
            return false;
        }
        ListingInspectionSnapshot listing = inspection.getMode() == InspectionMode.REMOTE
                ? listingInspectionPort.findForInspection(inspection.getListingId()).orElse(null)
                : null;
        if (inspection.getMode() == InspectionMode.REMOTE && listing == null) {
            return false;
        }
        if (!inspection.markPaid(chargeId, Instant.now())) {
            return false;
        }
        if (listing != null) {
            requestService.submitRemote(inspection, listing);
        }
        Log.infov("inspection.paid inspection={0} mode={1}", referenceId, inspection.getMode());
        return true;
    }

    @Override
    public void onUnpaid(UUID referenceId, UUID chargeId) {
        inspectionRepository.findByIdOptional(referenceId, LockModeType.PESSIMISTIC_WRITE)
                .ifPresent(inspection -> inspection.cancelUnpaid(chargeId));
    }
}
