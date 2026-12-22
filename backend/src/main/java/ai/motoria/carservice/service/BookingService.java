package ai.motoria.carservice.service;

import ai.motoria.carservice.domain.BookingMode;
import ai.motoria.carservice.domain.BookingStatus;
import ai.motoria.carservice.domain.CarService;
import ai.motoria.carservice.domain.PriceBreakdown;
import ai.motoria.carservice.domain.ServiceBooking;
import ai.motoria.carservice.domain.ServiceSettings;
import ai.motoria.carservice.domain.VehicleSize;
import ai.motoria.carservice.dto.ServiceRequests;
import ai.motoria.carservice.dto.ServiceViews;
import ai.motoria.carservice.exception.CarServiceErrorCodes;
import ai.motoria.carservice.repository.CarServiceRepository;
import ai.motoria.carservice.repository.ServiceBookingRepository;
import ai.motoria.carservice.repository.ServiceSettingsRepository;
import ai.motoria.common.audit.Audited;
import ai.motoria.common.domain.ChargePurpose;
import ai.motoria.common.dto.PageResponse;
import ai.motoria.common.exception.BusinessRuleException;
import ai.motoria.common.exception.InvalidRequestException;
import ai.motoria.common.exception.InvalidStateException;
import ai.motoria.common.exception.MotoriaException;
import ai.motoria.common.exception.NotFoundException;
import ai.motoria.common.port.ChargePort;
import ai.motoria.common.port.ChargeRequest;
import ai.motoria.common.port.ChargeSnapshot;
import ai.motoria.common.port.NotificationPort;
import ai.motoria.common.port.PartnerAgendaPort;
import ai.motoria.common.port.SellerListingsPort;
import ai.motoria.common.port.UserContactPort;
import ai.motoria.common.security.CurrentUser;
import io.quarkus.logging.Log;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * Bookings of «Servicios para su carro» (add-servicios-carro, design D3): the customer books a slot of the partner's
 * agenda and pays online through the payment module (only {@link ChargePort}); the booking holds the slot while the
 * charge is pending and is confirmed once paid. Every amount comes from the server. A customer sees only their own
 * bookings; an operator only those of its partners; the backoffice all of them.
 */
@ApplicationScoped
public class BookingService {

    static final Duration HOLD_FALLBACK = Duration.ofMinutes(40);
    static final Duration HOLD_GRACE = Duration.ofMinutes(5);
    static final Duration CANCEL_NOTICE = Duration.ofHours(24);
    private static final DateTimeFormatter WHEN = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
    private static final ZoneId ZONE = ZoneId.of("America/Costa_Rica");

    @Inject
    CarServiceRepository services;

    @Inject
    ServiceBookingRepository bookings;

    @Inject
    ServiceSettingsRepository settingsRepository;

    @Inject
    PartnerAgendaPort agenda;

    @Inject
    ChargePort chargePort;

    @Inject
    SellerListingsPort sellerListings;

    @Inject
    NotificationPort notifications;

    @Inject
    UserContactPort contacts;

    @Inject
    VehicleResolver vehicles;

    @Inject
    ServiceDirectory directory;

    @Inject
    CurrentUser currentUser;

    Supplier<Instant> clock = Instant::now;

    // ---------- customer ----------

    /** Books one service of a partner for the customer's vehicle and opens its charge. */
    @Transactional
    @Audited
    public ServiceViews.Booking book(ServiceRequests.Book request) {
        UUID customer = currentUser.id();
        VehicleResolver.Resolved vehicle = vehicles.resolve(request.vehicle());
        VehicleSize size = requireSize(vehicle.size());
        CarService service = bookable(request.serviceId());
        requirePayment();
        ServiceSettings settings = settingsRepository.current();
        BigDecimal discountPct = null;
        if (ServiceDirectory.sellerDiscountApplies(service.getCategory())
                && settings.getSellerDiscountPct().signum() > 0 && sellerListings.hasPublishedListing(customer)) {
            discountPct = settings.getSellerDiscountPct();
        }
        ServiceBooking booking = hold(customer, service, vehicle, size, request.startsAt(), request.mobile(),
                request.address(), discountPct, "SELLER", ServiceBooking.Origin.DIRECT, null, null);
        ChargeSnapshot charge = openCharge(booking.getId(), customer, booking.getTotal(),
                "Servicio " + booking.getCode() + " · " + booking.getServiceTitle());
        attach(List.of(booking), charge);
        Log.infov("services.booking.held booking={0} service={1} total={2}", booking.getId(), service.getId(),
                booking.getTotal());
        return view(booking, charge, false);
    }

    @Transactional
    public List<ServiceViews.Booking> mine() {
        return bookings.ofCustomer(currentUser.id()).stream().map(booking -> view(booking, null, false)).toList();
    }

    @Transactional
    public ServiceViews.Booking mineOne(UUID id) {
        return view(customerBooking(id), null, false);
    }

    /**
     * Cancels a booking of the customer: a pending one is released (its charge closed when it pays nothing else); a
     * paid one until 24 hours before, refunded. A booking of a purchase with products is cancelled from its orders.
     */
    @Transactional
    @Audited
    public ServiceViews.Booking cancelMine(UUID id, String reason) {
        ServiceBooking booking = customerBooking(id);
        if (booking.getPurchaseId() != null && booking.getStatus() == BookingStatus.PENDING_PAYMENT) {
            throw new InvalidStateException(CarServiceErrorCodes.SERVICES_BOOKING_STATE,
                    "A pending purchase is released when its payment expires");
        }
        Instant now = clock.get();
        BookingStatus before = booking.getStatus();
        try {
            booking.cancelByCustomer(reason, now, CANCEL_NOTICE);
        } catch (IllegalArgumentException exception) {
            throw new BusinessRuleException(CarServiceErrorCodes.SERVICES_CANCEL_TOO_LATE,
                    "A paid booking can be cancelled until 24 hours before", List.of("24"));
        } catch (IllegalStateException exception) {
            throw new InvalidStateException(CarServiceErrorCodes.SERVICES_BOOKING_STATE, exception.getMessage());
        }
        if (before == BookingStatus.PENDING_PAYMENT && booking.getChargeId() != null) {
            chargePort.closePending(booking.getChargeId());
        }
        refund(booking, "Reserva cancelada por el cliente");
        notifyPartner(booking, "Reserva " + booking.getCode() + " cancelada",
                "El cliente canceló " + booking.getServiceTitle() + " del " + when(booking.getStartsAt()) + ".");
        return view(booking, null, false);
    }

    @Transactional
    @Audited
    public ServiceViews.Booking rate(UUID id, int stars, String comment) {
        ServiceBooking booking = customerBooking(id);
        try {
            booking.rate(stars, comment, clock.get());
        } catch (IllegalStateException exception) {
            throw new InvalidStateException(CarServiceErrorCodes.SERVICES_BOOKING_STATE, exception.getMessage());
        } catch (IllegalArgumentException exception) {
            throw new InvalidRequestException(CarServiceErrorCodes.SERVICES_INVALID, "rating", List.of("rating"));
        }
        return view(booking, null, false);
    }

    private ServiceBooking customerBooking(UUID id) {
        ServiceBooking booking = bookings.findById(id);
        if (booking == null || !booking.isOwnedBy(currentUser.id())) {
            // Another person's booking is «not found» (no IDOR, no hint that it exists).
            throw new NotFoundException(CarServiceErrorCodes.SERVICES_BOOKING_NOT_FOUND, "Booking not found");
        }
        return booking;
    }

    // ---------- partner ----------

    /** The paid, completed and no-show bookings of the operator's partners from a day, two weeks at a time. */
    @Transactional
    public List<ServiceViews.Booking> partnerBookings(LocalDate from) {
        List<UUID> partners = agenda.partnersOfOperator(currentUser.id());
        if (partners.isEmpty()) {
            return List.of();
        }
        LocalDate day = from == null ? LocalDate.now(ZONE).minusDays(1) : from;
        Instant start = day.atStartOfDay(ZONE).toInstant();
        Instant end = day.plusDays(15).atStartOfDay(ZONE).toInstant();
        return bookings.ofPartners(partners, start, end).stream().map(booking -> view(booking, null, true)).toList();
    }

    @Transactional
    @Audited
    public ServiceViews.Booking partnerAction(UUID id, String action) {
        ServiceBooking booking = bookings.findById(id);
        if (booking == null || booking.getStatus() == BookingStatus.PENDING_PAYMENT
                || !agenda.partnersOfOperator(currentUser.id()).contains(booking.getPartnerId())) {
            throw new NotFoundException(CarServiceErrorCodes.SERVICES_BOOKING_NOT_FOUND, "Booking not found");
        }
        Instant now = clock.get();
        try {
            switch (action) {
                case "complete" -> {
                    booking.complete(now);
                    notifyCustomer(booking, "Servicio " + booking.getCode() + " terminado",
                            "El aliado marcó «" + booking.getServiceTitle() + "» como terminado. Puede calificarlo"
                                    + " en Mis servicios.");
                }
                case "no-show" -> booking.markNoShow(now);
                default -> throw new InvalidRequestException(CarServiceErrorCodes.SERVICES_INVALID, "action",
                        List.of("action"));
            }
        } catch (IllegalStateException exception) {
            throw new InvalidStateException(CarServiceErrorCodes.SERVICES_BOOKING_STATE, exception.getMessage());
        }
        return view(booking, null, true);
    }

    // ---------- backoffice ----------

    @Transactional
    public PageResponse<ServiceViews.Booking> search(BookingStatus status, int page, int size) {
        int safeSize = Math.max(1, Math.min(size, 100));
        int safePage = Math.max(0, page);
        return new PageResponse<>(bookings.search(status, safePage, safeSize).stream()
                .map(booking -> view(booking, null, true)).toList(), safePage, safeSize, bookings.countSearch(status));
    }

    // ---------- shared with purchases and quotes ----------

    /**
     * Holds a slot of the partner and saves the booking PENDING_PAYMENT, with the amounts of the vehicle size (or of
     * an accepted quote). The partner is locked while its capacity is checked, so the booking is flushed at once.
     *
     * @param quotedPrice price of an accepted quote; null to take the price of the size
     */
    ServiceBooking hold(UUID customer, CarService service, VehicleResolver.Resolved vehicle, VehicleSize size,
                        Instant startsAt, boolean mobile, String address, BigDecimal discountPct,
                        String discountReason, ServiceBooking.Origin origin, BigDecimal quotedPrice,
                        String[] wrap) {
        BigDecimal price = quotedPrice != null ? quotedPrice : service.priceFor(size)
                .orElseThrow(() -> new BusinessRuleException(CarServiceErrorCodes.SERVICES_SIZE_NOT_OFFERED,
                        "The partner does not offer this service for the vehicle size"));
        if (mobile && !service.isMobileAvailable()) {
            throw new BusinessRuleException(CarServiceErrorCodes.SERVICES_MOBILE_NOT_OFFERED,
                    "The partner does not offer this service at the customer's place");
        }
        if (mobile && (address == null || address.isBlank())) {
            throw new InvalidRequestException(CarServiceErrorCodes.SERVICES_INVALID, "address", List.of("address"));
        }
        PartnerAgendaPort.AgendaSlot slot = agenda.reserve(service.getPartnerId(), startsAt,
                Duration.ofMinutes(service.getDurationMinutes()));
        ServiceSettings settings = settingsRepository.current();
        PriceBreakdown amounts = PriceBreakdown.of(price, mobile ? service.getMobileSurcharge() : BigDecimal.ZERO,
                discountPct, discountReason, settings.commissionFor(service.getCategory()));
        Instant endsAt = slot.startsAt().plus(Duration.ofMinutes(service.getDurationMinutes()));
        ServiceBooking booking = ServiceBooking.hold(new ServiceBooking.Terms(customer, service, size, vehicle.title(),
                vehicle.garageCarId(), vehicle.listingId(), slot.startsAt(), endsAt, mobile, address,
                wrap == null ? null : wrap[0], wrap == null ? null : wrap[1]), amounts, origin,
                clock.get().plus(HOLD_FALLBACK));
        bookings.persist(booking);
        bookings.flush();
        return booking;
    }

    ChargeSnapshot openCharge(UUID reference, UUID payer, BigDecimal total, String description) {
        return chargePort.open(new ChargeRequest(ChargePurpose.CAR_SERVICE, reference, payer, total, "CRC",
                cut(description, 160)));
    }

    void attach(List<ServiceBooking> held, ChargeSnapshot charge) {
        Instant holdUntil = charge.expiresAt() == null ? null : charge.expiresAt().plus(HOLD_GRACE);
        held.forEach(booking -> booking.attachCharge(charge.id(), holdUntil));
    }

    CarService bookable(UUID serviceId) {
        CarService service = serviceId == null ? null : services.findById(serviceId);
        if (service == null || !service.isActive()) {
            throw new NotFoundException(CarServiceErrorCodes.SERVICES_NOT_FOUND, "Service not found");
        }
        if (service.getBookingMode() != BookingMode.BOOK) {
            throw new BusinessRuleException(CarServiceErrorCodes.SERVICES_QUOTE_ONLY, "This service is quoted first");
        }
        return service;
    }

    void requirePayment() {
        if (!chargePort.available()) {
            throw new InvalidStateException(CarServiceErrorCodes.SERVICES_PAYMENT_UNAVAILABLE,
                    "Online payment unavailable");
        }
    }

    static VehicleSize requireSize(VehicleSize size) {
        if (size == null) {
            throw new InvalidRequestException(CarServiceErrorCodes.SERVICES_SIZE_REQUIRED, "Choose the vehicle size",
                    List.of("size"));
        }
        return size;
    }

    /**
     * Asks the payment module to give back what the customer paid for this booking. The payment module keeps the
     * refund (REFUND_PENDING, queued behind another refund of the same charge if there is one) and sends it to the
     * provider after this transaction commits, retrying by itself: a provider that is down never undoes the
     * cancellation.
     * <p>
     * Only a refusal of the payment module is caught (the charge is unknown or has nothing left to give back): it does
     * not doom this transaction ({@code ChargePort#refundPaid} does not roll back on it), the booking stays cancelled
     * with its refund flagged and the error asks for a manual review. Anything else (the database failed) is not a
     * refund problem and fails the whole operation, so nothing is half done.
     */
    void refund(ServiceBooking booking, String reason) {
        if (!booking.isRefundRequested() || booking.getChargeId() == null) {
            return;
        }
        try {
            if (booking.getPurchaseId() != null) {
                chargePort.refundPaid(booking.getChargeId(), booking.getTotal(), reason);
            } else {
                chargePort.refundPaid(booking.getChargeId(), reason);
            }
        } catch (MotoriaException exception) {
            Log.errorv("services.booking.refund_refused booking={0} charge={1} code={2}: manual review required",
                    booking.getId(), booking.getChargeId(), exception.getCode());
        }
    }

    void notifyPartner(ServiceBooking booking, String title, String body) {
        for (UUID operator : agenda.operatorsOf(booking.getPartnerId())) {
            notifications.notify(operator, NotificationPort.NotificationType.CAR_SERVICE, cut(title, 160),
                    cut(body, 600), "/partner/servicios");
        }
    }

    void notifyCustomer(ServiceBooking booking, String title, String body) {
        notifications.notify(booking.getCustomerId(), NotificationPort.NotificationType.CAR_SERVICE, cut(title, 160),
                cut(body, 600), "/mis-servicios");
    }

    static String when(Instant instant) {
        return WHEN.format(instant.atZone(ZONE));
    }

    ServiceViews.Booking view(ServiceBooking booking, ChargeSnapshot known, boolean internal) {
        Optional<ChargeSnapshot> charge = known != null ? Optional.of(known)
                : booking.getChargeId() == null ? Optional.empty() : chargePort.find(booking.getChargeId());
        Map<UUID, PartnerAgendaPort.PartnerCard> partners = directory.partners(List.of(booking.getPartnerId()));
        PartnerAgendaPort.PartnerCard card = partners.get(booking.getPartnerId());
        ServiceViews.Partner partner = card == null ? null : directory.partner(card, null, null);
        ServiceViews.Contact customer = null;
        if (internal && booking.getStatus() != BookingStatus.PENDING_PAYMENT) {
            customer = contacts.findContact(booking.getCustomerId())
                    .map(contact -> new ServiceViews.Contact(contact.fullName(), contact.phone(), contact.email()))
                    .orElse(null);
        }
        Instant now = clock.get();
        boolean cancellable = booking.getStatus() == BookingStatus.CONFIRMED
                && !now.plus(CANCEL_NOTICE).isAfter(booking.getStartsAt())
                || booking.getStatus() == BookingStatus.PENDING_PAYMENT && booking.getPurchaseId() == null;
        return new ServiceViews.Booking(booking.getId(), booking.getCode(), booking.getStatus().name(),
                booking.getCategory().name(), booking.getServiceId(), booking.getServiceTitle(), partner,
                booking.getVehicleTitle(), booking.getVehicleSize().name(), booking.getStartsAt(),
                booking.getEndsAt(), booking.isMobile(), booking.getAddress(), booking.getWrapColor(),
                booking.getWrapFinish(), booking.getPrice(), booking.getSurcharge(), booking.getDiscount(),
                booking.getDiscountReason(), booking.getTotal(), booking.getCurrency(), booking.getPurchaseId(),
                booking.getKitId(), booking.getQuoteId(), charge.map(ChargeSnapshot::status).orElse(null),
                booking.getStatus() == BookingStatus.PENDING_PAYMENT
                        ? charge.map(ChargeSnapshot::checkoutUrl).orElse(null) : null,
                cancellable, booking.getRating(), booking.getRatingComment(), booking.getCreatedAt(),
                internal ? booking.getCommission() : null, internal ? booking.getPartnerPayout() : null, customer);
    }

    static String cut(String text, int max) {
        return text.length() > max ? text.substring(0, max - 1) + "…" : text;
    }
}
