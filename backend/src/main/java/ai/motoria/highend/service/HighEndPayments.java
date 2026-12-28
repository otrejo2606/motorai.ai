package ai.motoria.highend.service;

import ai.motoria.common.domain.ChargePurpose;
import ai.motoria.common.port.PaidServicePort;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.util.UUID;

/** Payment of a collection deposit (add-gama-alta-coleccion): paid, the listing is reserved; unpaid, it is released. */
@ApplicationScoped
public class HighEndPayments implements PaidServicePort {

    @Inject
    ReservationService reservations;

    @Override
    public ChargePurpose purpose() {
        return ChargePurpose.COLLECTION_DEPOSIT;
    }

    @Override
    public boolean onPaid(UUID referenceId, UUID chargeId) {
        return reservations.onPaid(referenceId, chargeId);
    }

    @Override
    public void onUnpaid(UUID referenceId, UUID chargeId) {
        reservations.onUnpaid(referenceId);
    }
}
