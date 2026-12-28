package ai.motoria.verification.service;

import ai.motoria.common.domain.ChargePurpose;
import ai.motoria.common.port.PaidServicePort;
import ai.motoria.verification.repository.VerificationOrderRepository;
import io.quarkus.logging.Log;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.time.Instant;
import java.util.UUID;

/**
 * Payment of a verification order (add-orden-verificacion, design D2): paid, the order enters the backoffice tray;
 * unpaid, it is cancelled. A payment for an order that no longer waits for it is refunded by the payment module.
 */
@ApplicationScoped
public class VerificationPayments implements PaidServicePort {

    @Inject
    VerificationOrderRepository repository;

    @Override
    public ChargePurpose purpose() {
        return ChargePurpose.VERIFICATION_ORDER;
    }

    @Override
    public boolean onPaid(UUID referenceId, UUID chargeId) {
        boolean paid = repository.findForUpdate(referenceId)
                .map(order -> order.markPaid(chargeId, Instant.now()))
                .orElse(false);
        if (paid) {
            Log.infov("verification.order.paid order={0}", referenceId);
        }
        return paid;
    }

    @Override
    public void onUnpaid(UUID referenceId, UUID chargeId) {
        repository.findForUpdate(referenceId).ifPresent(order -> order.cancelUnpaid(chargeId, Instant.now()));
    }
}
