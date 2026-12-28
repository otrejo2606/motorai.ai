package ai.motoria.carservice.service;

import ai.motoria.carservice.domain.CarService;
import ai.motoria.carservice.domain.PartnerQuote;
import ai.motoria.carservice.domain.PartnerQuoteStatus;
import ai.motoria.carservice.domain.QuoteRequest;
import ai.motoria.carservice.domain.QuoteRequestStatus;
import ai.motoria.carservice.domain.ServiceBooking;
import ai.motoria.carservice.domain.ServiceCategory;
import ai.motoria.carservice.domain.ServiceSettings;
import ai.motoria.carservice.domain.VehicleSize;
import ai.motoria.carservice.domain.WrapFinish;
import ai.motoria.carservice.dto.ServiceRequests;
import ai.motoria.carservice.dto.ServiceViews;
import ai.motoria.carservice.exception.CarServiceErrorCodes;
import ai.motoria.carservice.repository.CarServiceRepository;
import ai.motoria.carservice.repository.PartnerQuoteRepository;
import ai.motoria.carservice.repository.QuoteRequestRepository;
import ai.motoria.carservice.repository.ServiceBookingRepository;
import ai.motoria.carservice.repository.ServiceSettingsRepository;
import ai.motoria.common.audit.Audited;
import ai.motoria.common.domain.GeoPoint;
import ai.motoria.common.dto.PageResponse;
import ai.motoria.common.exception.BusinessRuleException;
import ai.motoria.common.exception.InvalidRequestException;
import ai.motoria.common.exception.InvalidStateException;
import ai.motoria.common.exception.NotFoundException;
import ai.motoria.common.port.ChargeSnapshot;
import ai.motoria.common.port.GeoPlace;
import ai.motoria.common.port.GeoPlacePort;
import ai.motoria.common.port.InspectionDamageQuotePort;
import ai.motoria.common.port.MediaPort;
import ai.motoria.common.port.MediaSnapshot;
import ai.motoria.common.port.NotificationPort;
import ai.motoria.common.port.PartnerAgendaPort;
import ai.motoria.common.security.CurrentUser;
import io.quarkus.logging.Log;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import java.util.stream.Collectors;

/**
 * Quotes (add-servicios-carro, design D5). Latonería y pintura: the customer sends up to 6 photos and a description;
 * the request goes to the nearest body shops (within the configured radius, at most the configured number), each one
 * answers price, days and warranty before the deadline (24 h by default), the customer compares and books with the
 * agenda. Wrap: the customer picks a color and a finish of one partner, who quotes. A partner only sees the requests
 * sent to it; the customer's identity is never shown to partners before a booking.
 */
@ApplicationScoped
public class QuoteService {

    /** Open requests a customer may keep at once (abuse: besides the daily quota of the endpoint). */
    static final int MAX_OPEN_PER_CUSTOMER = 3;
    /** An answered request stays open this long after its deadline for the customer to choose. */
    static final Duration CHOOSE_WINDOW = Duration.ofDays(14);
    static final String PHOTO_PURPOSE = "SERVICE_QUOTE";

    @Inject
    QuoteRequestRepository requests;

    @Inject
    PartnerQuoteRepository quotes;

    @Inject
    CarServiceRepository services;

    @Inject
    ServiceBookingRepository bookings;

    @Inject
    ServiceSettingsRepository settingsRepository;

    @Inject
    PartnerAgendaPort agenda;

    @Inject
    GeoPlacePort geo;

    @Inject
    MediaPort media;

    @Inject
    InspectionDamageQuotePort damages;

    @Inject
    NotificationPort notifications;

    @Inject
    VehicleResolver vehicles;

    @Inject
    ServiceDirectory directory;

    @Inject
    BookingService bookingService;

    @Inject
    CurrentUser currentUser;

    Supplier<Instant> clock = Instant::now;

    // ---------- customer ----------

    @Transactional
    @Audited
    public ServiceViews.QuoteRequest create(ServiceRequests.CreateQuote request) {
        UUID customer = currentUser.id();
        Instant now = clock.get();
        if (request.category() != ServiceCategory.BODY_PAINT && request.category() != ServiceCategory.WRAP) {
            throw invalid("category");
        }
        if (requests.openOf(customer) >= MAX_OPEN_PER_CUSTOMER) {
            throw new BusinessRuleException(CarServiceErrorCodes.SERVICES_QUOTE_LIMIT,
                    "Too many open quote requests", List.of(String.valueOf(MAX_OPEN_PER_CUSTOMER)));
        }
        VehicleResolver.Resolved vehicle = vehicles.resolve(request.vehicle());
        VehicleSize size = BookingService.requireSize(vehicle.size());
        Set<UUID> photos = new LinkedHashSet<>();
        for (UUID id : request.photos() == null ? List.<UUID>of() : request.photos()) {
            MediaSnapshot snapshot = media.findMedia(id).orElse(null);
            // Only the customer's own confirmed service photos (no IDOR with another person's media).
            if (snapshot == null || !customer.equals(snapshot.ownerId()) || !"SERVICE_PHOTO".equals(snapshot.kind())
                    || !snapshot.isConfirmed()) {
                throw new BusinessRuleException(CarServiceErrorCodes.SERVICES_QUOTE_PHOTOS, "A photo is not valid");
            }
            photos.add(id);
        }
        UUID findingId = null;
        String damageLabel = null;
        if (request.inspectionId() != null) {
            InspectionDamageQuotePort.Damage damage = damages.damagesOfOwner(request.inspectionId(), customer).stream()
                    .filter(one -> request.findingId() == null || one.findingId().equals(request.findingId()))
                    .findFirst()
                    .orElseThrow(() -> new NotFoundException(CarServiceErrorCodes.SERVICES_NOT_FOUND,
                            "Inspection damage not found"));
            findingId = damage.findingId();
            damageLabel = damage.panel() + ":" + damage.damageType() + ":" + damage.severity();
            photos.addAll(damage.photoMediaIds());
        }
        if (photos.size() > QuoteRequest.MAX_PHOTOS) {
            throw new BusinessRuleException(CarServiceErrorCodes.SERVICES_QUOTE_PHOTOS, "At most 6 photos",
                    List.of(String.valueOf(QuoteRequest.MAX_PHOTOS)));
        }
        ServiceSettings settings = settingsRepository.current();
        List<Recipient> recipients;
        GeoPlace place = null;
        CarService wrapService = null;
        String colorName = null;
        if (request.category() == ServiceCategory.WRAP) {
            wrapService = request.serviceId() == null ? null : services.findById(request.serviceId());
            if (wrapService == null || !wrapService.isActive() || wrapService.getCategory() != ServiceCategory.WRAP) {
                throw new NotFoundException(CarServiceErrorCodes.SERVICES_NOT_FOUND, "Service not found");
            }
            if (!wrapService.offersColor(request.wrapColorHex()) || !wrapService.offersFinish(request.wrapFinish())) {
                throw invalid("wrapColorHex");
            }
            colorName = wrapService.color(request.wrapColorHex()).map(CarService.Color::name).orElse(null);
            PartnerAgendaPort.PartnerCard partner = agenda.find(wrapService.getPartnerId())
                    .filter(PartnerAgendaPort.PartnerCard::active)
                    .orElseThrow(() -> new NotFoundException(CarServiceErrorCodes.SERVICES_NOT_FOUND,
                            "Service not found"));
            if (request.placeCode() != null) {
                place = geo.find(request.placeCode()).orElse(null);
            }
            recipients = List.of(new Recipient(partner.id(), place == null ? null
                    : ServiceDirectory.distance(partner, place.point())));
        } else {
            if (request.placeCode() == null) {
                throw new InvalidRequestException(CarServiceErrorCodes.SERVICES_PLACE_REQUIRED,
                        "Choose where the car is", List.of("placeCode"));
            }
            place = geo.find(request.placeCode()).orElseThrow(() -> new InvalidRequestException(
                    CarServiceErrorCodes.SERVICES_PLACE_REQUIRED, "Unknown place", List.of("placeCode")));
            recipients = nearbyBodyShops(place.point(), settings);
            if (recipients.isEmpty()) {
                throw new BusinessRuleException(CarServiceErrorCodes.SERVICES_NO_PARTNERS_NEARBY,
                        "No body shop near this place", List.of(String.valueOf(settings.getQuoteRadiusKm())));
            }
        }
        QuoteRequest quoteRequest;
        try {
            quoteRequest = QuoteRequest.open(new QuoteRequest.Draft(customer, request.category(),
                    wrapService == null ? null : wrapService.getId(), request.description(), List.copyOf(photos),
                    vehicle.title(), size, vehicle.garageCarId(), place == null ? null : place.code(),
                    place == null ? null : placeName(place),
                    place == null ? null : BigDecimal.valueOf(place.latitude()).setScale(6, RoundingMode.HALF_UP),
                    place == null ? null : BigDecimal.valueOf(place.longitude()).setScale(6, RoundingMode.HALF_UP),
                    colorName, request.wrapColorHex() == null ? null : request.wrapColorHex().toUpperCase(),
                    request.wrapFinish(), request.inspectionId(), findingId, damageLabel),
                    now.plus(Duration.ofHours(settings.getQuoteResponseHours())));
        } catch (IllegalArgumentException exception) {
            if ("photos".equals(exception.getMessage())) {
                throw new BusinessRuleException(CarServiceErrorCodes.SERVICES_QUOTE_PHOTOS,
                        "Add between 3 and 6 photos", List.of(String.valueOf(QuoteRequest.MIN_PHOTOS)));
            }
            throw invalid(exception.getMessage());
        }
        requests.persist(quoteRequest);
        for (Recipient recipient : recipients) {
            quotes.persist(PartnerQuote.sendTo(quoteRequest.getId(), recipient.partnerId(), recipient.distanceKm()));
            for (UUID operator : agenda.operatorsOf(recipient.partnerId())) {
                notifications.notify(operator, NotificationPort.NotificationType.CAR_SERVICE,
                        "Nueva solicitud de cotización " + quoteRequest.getCode(),
                        "Un cliente pide precio, plazo y garantía. Responda antes de "
                                + BookingService.when(quoteRequest.getRespondBy()) + ".",
                        "/partner/servicios?tab=cotizaciones");
            }
        }
        Log.infov("services.quote.created request={0} category={1} recipients={2}", quoteRequest.getId(),
                quoteRequest.getCategory(), recipients.size());
        return view(quoteRequest, true);
    }

    @Transactional
    public List<ServiceViews.QuoteRequest> mine() {
        return mine(0, MINE_DEFAULT_SIZE).items();
    }

    /** The quote requests of the customer, newest first, page by page (audit finding 20). */
    @Transactional
    public PageResponse<ServiceViews.QuoteRequest> mine(int page, int size) {
        int safePage = Math.max(0, page);
        int safeSize = Math.min(Math.max(1, size), MINE_MAX_SIZE);
        UUID customer = currentUser.id();
        List<ServiceViews.QuoteRequest> items = requests.ofCustomer(customer, safePage, safeSize).stream()
                .map(request -> view(request, false)).toList();
        return new PageResponse<>(items, safePage, safeSize, requests.countOfCustomer(customer));
    }

    public static final int MINE_DEFAULT_SIZE = 50;
    public static final int MINE_MAX_SIZE = 100;

    @Transactional
    public ServiceViews.QuoteRequest mineOne(UUID id) {
        return view(customerRequest(id), true);
    }

    @Transactional
    @Audited
    public ServiceViews.QuoteRequest cancel(UUID id) {
        QuoteRequest request = customerRequest(id);
        try {
            request.cancel();
        } catch (IllegalStateException exception) {
            throw new InvalidStateException(CarServiceErrorCodes.SERVICES_QUOTE_STATE, exception.getMessage());
        }
        quotes.ofRequest(request.getId()).forEach(PartnerQuote::notChosen);
        return view(request, true);
    }

    /** The customer accepts one answered quote and books a slot of that partner: the price is the quoted one. */
    @Transactional
    @Audited
    public ServiceViews.Booking accept(UUID id, ServiceRequests.AcceptQuote accept) {
        UUID customer = currentUser.id();
        QuoteRequest request = requests.findForUpdate(id);
        if (request == null || !request.isOwnedBy(customer)) {
            throw new NotFoundException(CarServiceErrorCodes.SERVICES_QUOTE_NOT_FOUND, "Quote request not found");
        }
        PartnerQuote quote = quotes.findById(accept.quoteId());
        if (quote == null || !quote.getRequestId().equals(request.getId())) {
            throw new NotFoundException(CarServiceErrorCodes.SERVICES_QUOTE_NOT_FOUND, "Quote not found");
        }
        if (!request.isOpen() || quote.getStatus() != PartnerQuoteStatus.ANSWERED) {
            throw new InvalidStateException(CarServiceErrorCodes.SERVICES_QUOTE_STATE, "The quote cannot be accepted");
        }
        bookingService.requirePayment();
        CarService service = request.getServiceId() != null ? services.findById(request.getServiceId())
                : services.active(request.getCategory()).stream()
                        .filter(one -> one.getPartnerId().equals(quote.getPartnerId())).findFirst().orElse(null);
        if (service == null || !service.isActive() || !service.getPartnerId().equals(quote.getPartnerId())) {
            throw new NotFoundException(CarServiceErrorCodes.SERVICES_NOT_FOUND, "Service not found");
        }
        VehicleResolver.Resolved vehicle = new VehicleResolver.Resolved(null, request.getVehicleSize(),
                request.getGarageCarId(), null, request.getVehicleTitle(), false);
        ServiceBooking booking = bookingService.hold(customer, service, vehicle, request.getVehicleSize(),
                accept.startsAt(), false, null, null, null,
                new ServiceBooking.Origin(null, null, quote.getId(), false), quote.getPrice(),
                new String[] {request.getWrapColor(), request.getWrapFinish()});
        quote.accept();
        quotes.ofRequest(request.getId()).stream().filter(other -> !other.getId().equals(quote.getId()))
                .forEach(PartnerQuote::notChosen);
        request.book(booking.getId());
        ChargeSnapshot charge = bookingService.openCharge(booking.getId(), customer, booking.getTotal(),
                "Servicio " + booking.getCode() + " · " + booking.getServiceTitle());
        bookingService.attach(List.of(booking), charge);
        return bookingService.view(booking, charge, false);
    }

    /** The damages of the customer's own AI inspection, to fill in «Cotizar este arreglo». */
    @Transactional
    public List<ServiceViews.Damage> inspectionDamages(UUID inspectionId) {
        return damages.damagesOfOwner(inspectionId, currentUser.id()).stream()
                .map(damage -> new ServiceViews.Damage(damage.findingId(), damage.panel(), damage.damageType(),
                        damage.severity(), damage.costMin(), damage.costMax(),
                        damage.photoMediaIds().stream().map(this::photo).toList()))
                .toList();
    }

    private QuoteRequest customerRequest(UUID id) {
        QuoteRequest request = requests.findById(id);
        if (request == null || !request.isOwnedBy(currentUser.id())) {
            throw new NotFoundException(CarServiceErrorCodes.SERVICES_QUOTE_NOT_FOUND, "Quote request not found");
        }
        return request;
    }

    // ---------- partner ----------

    @Transactional
    public List<ServiceViews.InboxItem> inbox(PartnerQuoteStatus status) {
        List<UUID> partners = agenda.partnersOfOperator(currentUser.id());
        List<PartnerQuote> rows = quotes.ofPartners(partners, status);
        Map<UUID, QuoteRequest> byId = requests.byIds(rows.stream().map(PartnerQuote::getRequestId).distinct()
                .toList()).stream().collect(Collectors.toMap(QuoteRequest::getId, request -> request));
        Map<UUID, PartnerAgendaPort.PartnerCard> cards = directory.partners(partners);
        Instant now = clock.get();
        return rows.stream().filter(quote -> byId.containsKey(quote.getRequestId()))
                .map(quote -> inboxItem(quote, byId.get(quote.getRequestId()), cards.get(quote.getPartnerId()), now,
                        false))
                .toList();
    }

    @Transactional
    public ServiceViews.InboxItem inboxOne(UUID quoteId) {
        PartnerQuote quote = operatorQuote(quoteId);
        QuoteRequest request = requests.findById(quote.getRequestId());
        return inboxItem(quote, request, agenda.find(quote.getPartnerId()).orElse(null), clock.get(), true);
    }

    @Transactional
    @Audited
    public ServiceViews.InboxItem answer(UUID quoteId, ServiceRequests.Answer answer) {
        PartnerQuote quote = operatorQuote(quoteId);
        QuoteRequest request = requests.findById(quote.getRequestId());
        Instant now = clock.get();
        if (request == null || !request.acceptsAnswers(now)) {
            throw new InvalidStateException(CarServiceErrorCodes.SERVICES_QUOTE_STATE, "The request is closed");
        }
        try {
            quote.answer(answer.price(), answer.workDays(), answer.warranty(), answer.note(), currentUser.id(), now);
        } catch (IllegalStateException exception) {
            throw new InvalidStateException(CarServiceErrorCodes.SERVICES_QUOTE_STATE, exception.getMessage());
        } catch (IllegalArgumentException exception) {
            throw invalid(exception.getMessage());
        }
        notifications.notify(request.getCustomerId(), NotificationPort.NotificationType.CAR_SERVICE,
                "Nueva cotización para " + request.getCode(),
                "Un aliado respondió con precio, plazo y garantía. Compare y agende en Mis servicios.",
                "/mis-servicios/cotizaciones/" + request.getId());
        return inboxItem(quote, request, agenda.find(quote.getPartnerId()).orElse(null), now, true);
    }

    @Transactional
    @Audited
    public ServiceViews.InboxItem decline(UUID quoteId, String note) {
        PartnerQuote quote = operatorQuote(quoteId);
        QuoteRequest request = requests.findById(quote.getRequestId());
        Instant now = clock.get();
        try {
            quote.decline(note, currentUser.id(), now);
        } catch (IllegalStateException exception) {
            throw new InvalidStateException(CarServiceErrorCodes.SERVICES_QUOTE_STATE, exception.getMessage());
        }
        return inboxItem(quote, request, agenda.find(quote.getPartnerId()).orElse(null), now, true);
    }

    /** A quote sent to a partner of the operator; any other is «not found». */
    private PartnerQuote operatorQuote(UUID quoteId) {
        PartnerQuote quote = quotes.findById(quoteId);
        if (quote == null || !agenda.partnersOfOperator(currentUser.id()).contains(quote.getPartnerId())) {
            throw new NotFoundException(CarServiceErrorCodes.SERVICES_QUOTE_NOT_FOUND, "Quote not found");
        }
        return quote;
    }

    // ---------- backoffice ----------

    @Transactional
    public PageResponse<ServiceViews.QuoteRequest> search(QuoteRequestStatus status, int page, int size) {
        int safeSize = Math.max(1, Math.min(size, 100));
        int safePage = Math.max(0, page);
        return new PageResponse<>(requests.search(status, safePage, safeSize).stream()
                .map(request -> view(request, false)).toList(), safePage, safeSize, requests.countSearch(status));
    }

    // ---------- jobs and payments ----------

    /**
     * Pending quotes past the deadline expire; a request nobody answered closes; an answered one stays open for the
     * customer to choose until {@link #CHOOSE_WINDOW} after its deadline.
     */
    public int expire() {
        Instant now = clock.get();
        int count = 0;
        // One transaction per request: a request that fails (a conflict with the customer choosing at the same
        // moment, bad data) is left for the next run without undoing the rest of the batch.
        for (UUID id : pastDeadlineIds(now)) {
            try {
                if (expireOne(id, now)) {
                    count++;
                }
            } catch (RuntimeException exception) {
                Log.warnv("services.job.quote_expiry_failed request={0} error={1}", id,
                        exception.getClass().getSimpleName());
            }
        }
        return count;
    }

    @Transactional
    List<UUID> pastDeadlineIds(Instant now) {
        return requests.openPastDeadline(now).stream().map(QuoteRequest::getId).toList();
    }

    /** @return true when the request was closed */
    @Transactional
    boolean expireOne(UUID requestId, Instant now) {
        QuoteRequest request = requests.findById(requestId);
        if (request == null || request.getStatus() != QuoteRequestStatus.OPEN || !request.getRespondBy().isBefore(now)) {
            return false;
        }
        List<PartnerQuote> rows = quotes.ofRequest(request.getId());
        rows.forEach(PartnerQuote::expire);
        boolean answered = rows.stream().anyMatch(quote -> quote.getStatus() == PartnerQuoteStatus.ANSWERED);
        if (!answered || request.getRespondBy().plus(CHOOSE_WINDOW).isBefore(now)) {
            request.close();
            rows.forEach(PartnerQuote::notChosen);
            return true;
        }
        return false;
    }

    /** The booking of an accepted quote expired without payment: the customer may choose again. */
    void bookingUnpaid(ServiceBooking booking) {
        if (booking.getQuoteId() == null) {
            return;
        }
        PartnerQuote accepted = quotes.findById(booking.getQuoteId());
        if (accepted == null) {
            return;
        }
        QuoteRequest request = requests.findById(accepted.getRequestId());
        if (request != null && booking.getId().equals(request.getBookingId())) {
            request.reopen();
            quotes.ofRequest(request.getId()).forEach(PartnerQuote::reopen);
        }
    }

    // ---------- internals ----------

    record Recipient(UUID partnerId, BigDecimal distanceKm) {
    }

    /** Active partners with an active body and paint service within the radius, nearest first, at most N. */
    List<Recipient> nearbyBodyShops(GeoPoint point, ServiceSettings settings) {
        List<UUID> partnerIds = services.active(ServiceCategory.BODY_PAINT).stream().map(CarService::getPartnerId)
                .distinct().toList();
        List<Recipient> recipients = new ArrayList<>();
        for (PartnerAgendaPort.PartnerCard partner : agenda.findAll(partnerIds)) {
            BigDecimal km = ServiceDirectory.distance(partner, point);
            if (partner.active() && km != null && km.doubleValue() <= settings.getQuoteRadiusKm()) {
                recipients.add(new Recipient(partner.id(), km));
            }
        }
        recipients.sort(Comparator.comparing(Recipient::distanceKm));
        return recipients.stream().limit(settings.getQuoteMaxPartners()).toList();
    }

    private ServiceViews.QuoteRequest view(QuoteRequest request, boolean detail) {
        List<PartnerQuote> rows = quotes.ofRequest(request.getId());
        Map<UUID, PartnerAgendaPort.PartnerCard> cards = directory.partners(rows.stream()
                .map(PartnerQuote::getPartnerId).toList());
        Map<UUID, ServiceBookingRepository.Rating> ratings = bookings.ratings(cards.keySet());
        GeoPoint near = request.getLatitude() == null ? null
                : new GeoPoint(request.getLatitude().doubleValue(), request.getLongitude().doubleValue());
        Map<UUID, UUID> serviceOf = new java.util.HashMap<>();
        if (request.getServiceId() == null && detail) {
            for (CarService one : services.active(request.getCategory())) {
                serviceOf.putIfAbsent(one.getPartnerId(), one.getId());
            }
        }
        List<ServiceViews.Quote> shown = rows.stream()
                .filter(quote -> quote.getPrice() != null || quote.getStatus() == PartnerQuoteStatus.DECLINED)
                .sorted(Comparator.comparing(PartnerQuote::getPrice, Comparator.nullsLast(Comparator.naturalOrder())))
                .map(quote -> new ServiceViews.Quote(quote.getId(), quote.getStatus().name(),
                        cards.containsKey(quote.getPartnerId()) ? directory.partner(cards.get(quote.getPartnerId()),
                                ratings.get(quote.getPartnerId()), near) : null,
                        quote.getPrice(), quote.getWorkDays(), quote.getWarranty(), quote.getNote(),
                        quote.getAnsweredAt(), request.getServiceId() != null ? request.getServiceId()
                                : serviceOf.get(quote.getPartnerId())))
                .toList();
        String serviceTitle = request.getServiceId() == null ? null
                : java.util.Optional.ofNullable(services.findById(request.getServiceId())).map(CarService::getTitle)
                        .orElse(null);
        return new ServiceViews.QuoteRequest(request.getId(), request.getCode(), request.getStatus().name(),
                request.getCategory().name(), request.getServiceId(), serviceTitle, request.getDescription(),
                detail ? request.getPhotos().stream().map(this::photo).toList() : List.of(),
                request.getVehicleTitle(), request.getVehicleSize().name(), request.getPlaceName(),
                request.getWrapColor(), request.getWrapColorHex(), request.getWrapFinish(), request.getDamageLabel(),
                request.getInspectionId(), request.getRespondBy(), request.getCreatedAt(), request.getBookingId(),
                rows.size(), (int) rows.stream().filter(quote -> quote.getPrice() != null).count(), shown);
    }

    private ServiceViews.InboxItem inboxItem(PartnerQuote quote, QuoteRequest request,
                                             PartnerAgendaPort.PartnerCard partner, Instant now, boolean detail) {
        ServiceViews.InboxRequest summary = new ServiceViews.InboxRequest(request.getId(), request.getCode(),
                request.getCategory().name(), request.getDescription(),
                detail ? request.getPhotos().stream().map(this::photo).toList() : List.of(),
                request.getVehicleTitle(), request.getVehicleSize().name(), request.getPlaceName(),
                request.getWrapColor(), request.getWrapColorHex(), request.getWrapFinish(), request.getDamageLabel(),
                request.getRespondBy(), request.getCreatedAt(), request.acceptsAnswers(now));
        return new ServiceViews.InboxItem(quote.getId(), quote.getStatus().name(), quote.getPartnerId(),
                partner == null ? null : partner.name(), quote.getDistanceKm(), quote.getPrice(),
                quote.getWorkDays(), quote.getWarranty(), quote.getNote(), summary);
    }

    /** A short-lived URL of a photo (logged by the media module); the public copy for inspection photos. */
    private ServiceViews.Photo photo(UUID mediaId) {
        try {
            MediaSnapshot snapshot = media.findMedia(mediaId).orElse(null);
            if (snapshot == null) {
                return new ServiceViews.Photo(mediaId, null);
            }
            if (snapshot.publicUrl() != null) {
                return new ServiceViews.Photo(mediaId, snapshot.publicUrl());
            }
            return new ServiceViews.Photo(mediaId, media.createReadUrl(mediaId, PHOTO_PURPOSE).url());
        } catch (RuntimeException exception) {
            Log.warnv("services.quote.photo_unavailable media={0}: {1}", mediaId, exception.getClass().getSimpleName());
            return new ServiceViews.Photo(mediaId, null);
        }
    }

    private static String placeName(GeoPlace place) {
        return place.districtName() != null ? place.districtName() + ", " + place.cantonName() : place.cantonName();
    }

    private static InvalidRequestException invalid(String field) {
        return new InvalidRequestException(CarServiceErrorCodes.SERVICES_INVALID, field, List.of(field));
    }
}
