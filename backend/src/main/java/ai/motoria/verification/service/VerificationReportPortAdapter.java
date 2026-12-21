package ai.motoria.verification.service;

import ai.motoria.common.port.VerificationReportPort;
import ai.motoria.verification.domain.ReportTokens;
import ai.motoria.verification.domain.VerificationOrder;
import ai.motoria.verification.domain.VerificationStatus;
import ai.motoria.verification.repository.VerificationOrderRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.time.Instant;
import java.util.List;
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
                .map(VerificationReportPortAdapter::delivered);
    }

    @Override
    @Transactional
    public Optional<DeliveredReport> findShared(String token, Instant now) {
        if (!ReportTokens.wellFormed(token)) {
            return Optional.empty();
        }
        return repository.findByTokenHash(ReportTokens.hash(token))
                .filter(order -> order.sharedReportReadable(now) && order.getStatus() == VerificationStatus.DELIVERED)
                .map(VerificationReportPortAdapter::delivered);
    }

    @Override
    @Transactional
    public List<DeliveredReport> listDeliveredByPlate(UUID requesterId, String plateKey) {
        if (requesterId == null || plateKey == null || plateKey.isBlank()) {
            return List.of();
        }
        return repository.listDeliveredByPlate(requesterId, plateKey).stream()
                .map(VerificationReportPortAdapter::delivered).toList();
    }

    private static DeliveredReport delivered(VerificationOrder order) {
        return new DeliveredReport(order.getId(), order.getCode(), order.getPlate(), order.getListingUrl(),
                order.getVehicleId(), order.getInspectionId(), order.getDeliveredAt());
    }
}
