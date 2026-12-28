package ai.motoria.carservice.service;

import ai.motoria.carservice.domain.CarService;
import ai.motoria.carservice.domain.PriceBreakdown;
import ai.motoria.carservice.domain.ServiceCategory;
import ai.motoria.carservice.domain.VehicleSize;
import ai.motoria.carservice.dto.ServiceViews;
import ai.motoria.carservice.repository.ServiceBookingRepository;
import ai.motoria.common.domain.GeoPoint;
import ai.motoria.common.port.PartnerAgendaPort;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Builds the cards of services with their partner (name, approximate distance, rating of its customers), the price
 * table and the price of the vehicle size. Only services of ACTIVE partners are shown to customers.
 */
@ApplicationScoped
public class ServiceDirectory {

    @Inject
    PartnerAgendaPort agenda;

    @Inject
    ServiceBookingRepository bookings;

    /** What a card needs besides the services. */
    public record Context(VehicleSize size, GeoPoint near, boolean nextSlots, BigDecimal sellerDiscountPct,
                          boolean includeInactive) {

        public static Context of(VehicleSize size) {
            return new Context(size, null, false, null, false);
        }
    }

    public List<ServiceViews.ServiceCard> cards(List<CarService> services, Context context) {
        if (services.isEmpty()) {
            return List.of();
        }
        Map<UUID, PartnerAgendaPort.PartnerCard> partners = partners(services.stream().map(CarService::getPartnerId)
                .distinct().toList());
        Map<UUID, ServiceBookingRepository.Rating> ratings = bookings.ratings(partners.keySet());
        // The next slot depends on the partner and on how long the service takes (a bay free until it ends, ending by
        // the closing time): the same calculation as the availability, once per partner and duration.
        Map<String, Optional<Instant>> next = new HashMap<>();
        List<ServiceViews.ServiceCard> cards = new ArrayList<>();
        for (CarService service : services) {
            PartnerAgendaPort.PartnerCard partner = partners.get(service.getPartnerId());
            if (partner == null || !context.includeInactive() && (!partner.active() || !service.isActive())) {
                continue;
            }
            Instant slot = null;
            if (context.nextSlots() && partner.active()) {
                slot = next.computeIfAbsent(partner.id() + ":" + service.getDurationMinutes(),
                        key -> agenda.nextFree(partner.id(), Duration.ofMinutes(service.getDurationMinutes()))
                                .map(PartnerAgendaPort.AgendaSlot::startsAt)).orElse(null);
            }
            cards.add(card(service, partner, ratings.get(partner.id()), context, slot));
        }
        return cards;
    }

    public ServiceViews.ServiceCard card(CarService service, Context context) {
        List<ServiceViews.ServiceCard> cards = cards(List.of(service), new Context(context.size(), context.near(),
                context.nextSlots(), context.sellerDiscountPct(), true));
        return cards.isEmpty() ? null : cards.get(0);
    }

    public Map<UUID, PartnerAgendaPort.PartnerCard> partners(Collection<UUID> ids) {
        return agenda.findAll(ids).stream()
                .collect(Collectors.toMap(PartnerAgendaPort.PartnerCard::id, Function.identity(), (a, b) -> a));
    }

    public ServiceViews.Partner partner(PartnerAgendaPort.PartnerCard partner, ServiceBookingRepository.Rating rating,
                                        GeoPoint near) {
        return new ServiceViews.Partner(partner.id(), partner.name(), partner.kind(), partner.province(),
                partner.address(), distance(partner, near), rating == null ? null : rating.average(),
                rating == null ? 0 : rating.count());
    }

    private ServiceViews.ServiceCard card(CarService service, PartnerAgendaPort.PartnerCard partner,
                                          ServiceBookingRepository.Rating rating, Context context, Instant slot) {
        BigDecimal forSize = service.priceFor(context.size()).orElse(null);
        BigDecimal sellerPrice = null;
        if (forSize != null && context.sellerDiscountPct() != null && context.sellerDiscountPct().signum() > 0
                && sellerDiscountApplies(service.getCategory())) {
            sellerPrice = PriceBreakdown.of(forSize, BigDecimal.ZERO, context.sellerDiscountPct(), "SELLER",
                    BigDecimal.ZERO).total();
        }
        List<ServiceViews.Price> prices = new ArrayList<>();
        service.priceTable().forEach((size, amount) -> prices.add(new ServiceViews.Price(size.name(), amount)));
        return new ServiceViews.ServiceCard(service.getId(), service.getCategory().name(),
                service.getBookingMode().name(), service.getStatus().name(), service.getTitle(), service.getSummary(),
                service.getIncludes(), service.getWarranty(), service.getDurationMinutes(),
                partner(partner, rating, context.near()), prices, forSize, service.fromPrice().orElse(null),
                service.isMobileAvailable(), service.getMobileSurcharge(),
                service.getColors().stream().map(color -> new ServiceViews.Color(color.hex(), color.name())).toList(),
                service.getFinishes().stream().map(Enum::name).toList(), service.getInstallCategories(), slot,
                sellerPrice, service.getMaintenanceKind() == null ? null : service.getMaintenanceKind().name());
    }

    /** «Detailing antes de las fotos»: the seller discount applies to detailing and to the photo session. */
    public static boolean sellerDiscountApplies(ServiceCategory category) {
        return category == ServiceCategory.DETAILING || category == ServiceCategory.PHOTO_SESSION;
    }

    static BigDecimal distance(PartnerAgendaPort.PartnerCard partner, GeoPoint near) {
        if (near == null || partner.latitude() == null || partner.longitude() == null) {
            return null;
        }
        double km = near.distanceKm(new GeoPoint(partner.latitude().doubleValue(), partner.longitude().doubleValue()));
        return BigDecimal.valueOf(km).setScale(km < 10 ? 1 : 0, RoundingMode.HALF_UP);
    }
}
