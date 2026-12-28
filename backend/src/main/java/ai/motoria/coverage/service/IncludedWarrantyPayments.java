package ai.motoria.coverage.service;

import ai.motoria.common.domain.ChargePurpose;
import ai.motoria.common.port.PaidServicePort;
import ai.motoria.coverage.repository.IncludedWarrantyRepository;
import io.quarkus.logging.Log;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.time.Instant;
import java.util.UUID;

/**
 * Payment of the included warranty surcharge (design D11): paid, it waits for the certification (or goes on sale right
 * away if the listing is already certified); unpaid, it is cancelled.
 */
@ApplicationScoped
public class IncludedWarrantyPayments implements PaidServicePort {

    @Inject
    IncludedWarrantyRepository repository;

    @Inject
    IncludedWarrantyService service;

    @Override
    public ChargePurpose purpose() {
        return ChargePurpose.INCLUDED_WARRANTY;
    }

    @Override
    public boolean onPaid(UUID referenceId, UUID chargeId) {
        Instant now = Instant.now();
        return repository.findForUpdate(referenceId).map(warranty -> {
            boolean paid = warranty.markPaid(chargeId, now);
            if (paid) {
                Log.infov("coverage.included.paid warranty={0}", referenceId);
                service.refresh(warranty, now);
            }
            return paid;
        }).orElse(false);
    }

    @Override
    public void onUnpaid(UUID referenceId, UUID chargeId) {
        repository.findForUpdate(referenceId).ifPresent(warranty -> warranty.cancelUnpaid(chargeId, Instant.now()));
    }
}
