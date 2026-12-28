package ai.motoria.vehicle.service;

import ai.motoria.common.domain.ChargePurpose;
import ai.motoria.common.port.PaidServicePort;
import ai.motoria.vehicle.domain.RegistryRequest;
import ai.motoria.vehicle.repository.RegistryRequestRepository;
import io.quarkus.logging.Log;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.LockModeType;

import java.util.UUID;

/**
 * Payment of "que Motoria lo obtenga" (add-cobros-motoria): paid, the request enters the backoffice queue; unpaid, it
 * is cancelled and the seller can upload the document or ask again.
 */
@ApplicationScoped
public class RegistryRequestPayments implements PaidServicePort {

    @Inject
    RegistryRequestRepository registryRequestRepository;

    @Override
    public ChargePurpose purpose() {
        return ChargePurpose.REGISTRY_REQUEST;
    }

    @Override
    public boolean onPaid(UUID referenceId, UUID chargeId) {
        RegistryRequest request = registryRequestRepository.findByIdOptional(referenceId, LockModeType.PESSIMISTIC_WRITE)
                .orElse(null);
        boolean unlocked = request != null && request.markPaid(chargeId);
        if (unlocked) {
            Log.infov("registry.request.paid request={0}", referenceId);
        }
        return unlocked;
    }

    @Override
    public void onUnpaid(UUID referenceId, UUID chargeId) {
        registryRequestRepository.findByIdOptional(referenceId, LockModeType.PESSIMISTIC_WRITE)
                .ifPresent(request -> request.cancelUnpaid(chargeId));
    }
}
