package ai.motoria.verification.service;

import ai.motoria.common.port.VerificationReportPort;
import ai.motoria.verification.domain.VerificationStatus;
import ai.motoria.verification.repository.VerificationOrderRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.util.Optional;
import java.util.UUID;

/** Implementation of {@link VerificationReportPort} (add-respaldo-aliados): delivered reports of their requester only. */
@ApplicationScoped
public class VerificationReportPortAdapter implements VerificationReportPort {

    @Inject
    VerificationOrderRepository repository;

    @Override
    @Transactional
    public Optional<DeliveredReport> findDelivered(UUID orderId, UUID requesterId) {
        return repository.findByIdOptional(orderId)
                .filter(order -> order.belongsTo(requesterId) && order.getStatus() == VerificationStatus.DELIVERED)
                .map(order -> new DeliveredReport(order.getId(), order.getCode(), order.getPlate(),
                        order.getListingUrl(), order.getVehicleId(), order.getInspectionId(), order.getDeliveredAt()));
    }
}
