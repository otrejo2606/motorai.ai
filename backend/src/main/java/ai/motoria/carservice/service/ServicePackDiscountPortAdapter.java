package ai.motoria.carservice.service;

import ai.motoria.carservice.domain.ServiceBooking;
import ai.motoria.carservice.repository.ServiceBookingRepository;
import ai.motoria.common.port.ServicePackDiscountPort;
import io.quarkus.logging.Log;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

/**
 * Implementation of {@link ServicePackDiscountPort} (audit S6): the services of a mixed pack lose their discount when
 * the buyer gives up a product order of the pack from the marketplace.
 */
@ApplicationScoped
public class ServicePackDiscountPortAdapter implements ServicePackDiscountPort {

    @Inject
    ServiceBookingRepository bookings;

    @Override
    @Transactional
    public BigDecimal packDiscountAtStake(UUID purchaseId, Collection<UUID> kitIds) {
        return holding(purchaseId, kitIds).stream().map(ServiceBooking::getDiscount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    @Override
    @Transactional
    public BigDecimal forfeitPackDiscount(UUID purchaseId, Collection<UUID> kitIds, BigDecimal upTo) {
        BigDecimal forfeited = BigDecimal.ZERO;
        if (upTo == null || upTo.signum() <= 0) {
            return forfeited;
        }
        for (ServiceBooking booking : holding(purchaseId, kitIds)) {
            forfeited = forfeited.add(booking.forfeitPackDiscount(upTo.subtract(forfeited)));
        }
        if (forfeited.signum() > 0) {
            Log.infov("services.booking.pack_discount_forfeited purchase={0} amount={1} (pedido de productos)",
                    purchaseId, forfeited);
        }
        return forfeited;
    }

    private List<ServiceBooking> holding(UUID purchaseId, Collection<UUID> kitIds) {
        if (purchaseId == null || kitIds == null || kitIds.isEmpty()) {
            return List.of();
        }
        return bookings.ofReferenceForUpdate(purchaseId).stream()
                .filter(booking -> purchaseId.equals(booking.getPurchaseId()))
                .filter(booking -> booking.getKitId() != null && kitIds.contains(booking.getKitId()))
                .filter(ServiceBooking::holdsPackDiscount).toList();
    }
}
