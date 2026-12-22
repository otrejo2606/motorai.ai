package ai.motoria.carservice.service;

import ai.motoria.carservice.domain.CarService;
import ai.motoria.carservice.domain.ServiceBooking;
import ai.motoria.carservice.domain.ServiceCategory;
import ai.motoria.carservice.domain.VehicleSize;
import ai.motoria.carservice.dto.ServiceRequests;
import ai.motoria.carservice.dto.ServiceViews;
import ai.motoria.carservice.exception.CarServiceErrorCodes;
import ai.motoria.common.audit.Audited;
import ai.motoria.common.exception.BusinessRuleException;
import ai.motoria.common.exception.InvalidRequestException;
import ai.motoria.common.exception.NotFoundException;
import ai.motoria.common.port.ChargeSnapshot;
import ai.motoria.common.port.PartsForServicesPort;
import ai.motoria.common.security.CurrentUser;
import io.quarkus.logging.Log;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * One charge for products and services (add-servicios-carro, design D7 and D8):
 * <ul>
 *   <li>a mixed pack of Motoria (a kit of the marketplace with services) bought complete, with the appointment of each
 *   service chosen in the same step; the kit discount, given by Motoria from its commission, applies to products and
 *   services;</li>
 *   <li>a product of the marketplace with its installation at an allied workshop that offers it.</li>
 * </ul>
 * Everything happens in one transaction: if a slot is gone, a product is out of stock or the payment provider fails,
 * nothing is held and nothing is charged.
 */
@ApplicationScoped
public class PurchaseService {

    private static final ZoneId ZONE = ZoneId.of("America/Costa_Rica");

    @Inject
    BookingService bookingService;

    @Inject
    PartsForServicesPort parts;

    @Inject
    VehicleResolver vehicles;

    @Inject
    CurrentUser currentUser;

    @Transactional
    @Audited
    public ServiceViews.Purchase purchase(ServiceRequests.Purchase request) {
        UUID customer = currentUser.id();
        if ((request.kitId() == null) == (request.offerId() == null)) {
            throw invalid("kitId");
        }
        VehicleResolver.Resolved vehicle = vehicles.resolve(request.vehicle());
        VehicleSize size = BookingService.requireSize(vehicle.size());
        bookingService.requirePayment();
        UUID purchaseId = UUID.randomUUID();
        List<PartsForServicesPort.Line> lines = new ArrayList<>();
        BigDecimal discountPct = null;
        String reason = null;
        UUID kitId = null;
        List<ServiceRequests.ServiceSlot> slots = request.services();
        Set<UUID> requested = new HashSet<>();
        for (ServiceRequests.ServiceSlot slot : slots) {
            if (!requested.add(slot.serviceId())) {
                throw invalid("services");
            }
        }
        if (request.kitId() != null) {
            PartsForServicesPort.Pack pack = parts.pack(request.kitId()).filter(PartsForServicesPort.Pack::active)
                    .orElseThrow(() -> new NotFoundException(CarServiceErrorCodes.SERVICES_PACK_NOT_FOUND,
                            "Pack not found"));
            // All or nothing: every service of the pack once, no other (the discount is only for the whole pack).
            if (!requested.equals(new HashSet<>(pack.serviceIds())) || slots.size() != pack.serviceIds().size()) {
                throw new BusinessRuleException(CarServiceErrorCodes.SERVICES_PACK_INCOMPLETE,
                        "Choose an appointment for every service of the pack");
            }
            for (PartsForServicesPort.PackProduct item : pack.products()) {
                if (!item.product().active() || item.product().stock() < item.quantity()) {
                    throw new BusinessRuleException(CarServiceErrorCodes.SERVICES_PACK_UNAVAILABLE,
                            "A product of the pack is not available");
                }
                lines.add(new PartsForServicesPort.Line(item.product().offerId(), item.quantity(), pack.id()));
            }
            discountPct = pack.discountPct();
            reason = "PACK";
            kitId = pack.id();
        } else {
            PartsForServicesPort.Product product = parts.product(request.offerId())
                    .filter(PartsForServicesPort.Product::active)
                    .orElseThrow(() -> new NotFoundException(CarServiceErrorCodes.SERVICES_NOT_FOUND,
                            "Product not found"));
            if (slots.size() != 1) {
                throw invalid("services");
            }
            CarService installation = bookingService.bookable(slots.get(0).serviceId());
            if (installation.getCategory() != ServiceCategory.INSTALLATION || !product.installable()
                    || !installation.installs(product.category())) {
                throw new BusinessRuleException(CarServiceErrorCodes.SERVICES_INSTALL_NOT_OFFERED,
                        "The workshop does not install this product");
            }
            int quantity = request.quantity() == null ? 1 : request.quantity();
            lines.add(new PartsForServicesPort.Line(product.offerId(), quantity, null));
        }
        boolean withProducts = !lines.isEmpty();
        ServiceBooking.Origin origin = new ServiceBooking.Origin(purchaseId, kitId, null, withProducts);
        List<ServiceBooking> held = new ArrayList<>();
        for (ServiceRequests.ServiceSlot slot : slots) {
            CarService service = bookingService.bookable(slot.serviceId());
            held.add(bookingService.hold(customer, service, vehicle, size, slot.startsAt(), slot.mobile(),
                    slot.address(), discountPct, reason, origin, null, null));
        }
        BigDecimal servicesTotal = held.stream().map(ServiceBooking::getTotal).reduce(BigDecimal.ZERO,
                BigDecimal::add);
        BigDecimal servicesDiscount = held.stream().map(ServiceBooking::getDiscount).reduce(BigDecimal.ZERO,
                BigDecimal::add);
        BigDecimal productsTotal = BigDecimal.ZERO;
        BigDecimal productsDiscount = BigDecimal.ZERO;
        if (withProducts) {
            LocalDate preferred = request.preferredDate() != null ? request.preferredDate()
                    : held.get(0).getStartsAt().atZone(ZONE).toLocalDate();
            PartsForServicesPort.Placement placement = parts.place(purchaseId, customer, lines,
                    vehicle.garageCarId(), preferred);
            productsTotal = placement.total();
            productsDiscount = placement.discount();
        }
        BigDecimal total = servicesTotal.add(productsTotal);
        String what = kitId != null ? "Pack · " + held.get(0).getCode() : "Producto con instalación · "
                + held.get(0).getCode();
        ChargeSnapshot charge = bookingService.openCharge(purchaseId, customer, total, what);
        bookingService.attach(held, charge);
        if (withProducts) {
            parts.attachCharge(purchaseId, charge.id());
        }
        Log.infov("services.purchase.held purchase={0} kit={1} services={2} products={3} total={4}", purchaseId,
                kitId, servicesTotal, productsTotal, total);
        return new ServiceViews.Purchase(purchaseId,
                held.stream().map(booking -> bookingService.view(booking, charge, false)).toList(), servicesTotal,
                productsTotal, servicesDiscount.add(productsDiscount), total, charge.checkoutUrl());
    }

    private static InvalidRequestException invalid(String field) {
        return new InvalidRequestException(CarServiceErrorCodes.SERVICES_INVALID, field, List.of(field));
    }
}
