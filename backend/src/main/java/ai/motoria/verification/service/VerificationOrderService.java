package ai.motoria.verification.service;

import ai.motoria.common.audit.Audited;
import ai.motoria.common.domain.ChargePurpose;
import ai.motoria.common.dto.PageResponse;
import ai.motoria.common.exception.BusinessRuleException;
import ai.motoria.common.exception.DependencyUnavailableException;
import ai.motoria.common.exception.InvalidRequestException;
import ai.motoria.common.exception.InvalidStateException;
import ai.motoria.common.exception.NotFoundException;
import ai.motoria.common.port.ChargePort;
import ai.motoria.common.port.ListingCodePort;
import ai.motoria.common.port.ChargeRequest;
import ai.motoria.common.port.ChargeSnapshot;
import ai.motoria.common.port.NotificationPort;
import ai.motoria.common.port.NotificationPort.NotificationType;
import ai.motoria.common.port.PartnerPublicSnapshot;
import ai.motoria.common.port.PartnerSchedulingPort;
import ai.motoria.common.port.VehicleRegistryPort;
import ai.motoria.common.port.VehicleRegistryPort.RegistryCheckAnswer;
import ai.motoria.common.port.VehicleSnapshot;
import ai.motoria.verification.domain.ReportTokens;
import ai.motoria.verification.domain.VerificationCodes;
import ai.motoria.verification.domain.VerificationLevel;
import ai.motoria.verification.domain.VerificationOrder;
import ai.motoria.verification.domain.VerificationPlate;
import ai.motoria.verification.domain.VerificationStatus;
import ai.motoria.verification.dto.VerificationRequests;
import ai.motoria.verification.dto.VerificationViews;
import ai.motoria.verification.exception.VerificationErrorCodes;
import ai.motoria.verification.repository.VerificationOrderRepository;
import io.quarkus.hibernate.orm.panache.PanacheQuery;
import io.quarkus.logging.Log;
import io.quarkus.narayana.jta.QuarkusTransaction;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.regex.Pattern;

/**
 * Verification orders (add-orden-verificacion). The requester pays first (the price comes from the configuration and
 * the service starts only when the payment module confirms it); the backoffice reuses the registry lookup of the vehicle
 * module and the partner network; the delivered report is shared through an unguessable link that expires.
 */
@ApplicationScoped
public class VerificationOrderService {

    static final Pattern LINK = Pattern.compile("^https?://\\S+$", Pattern.CASE_INSENSITIVE);
    static final Pattern EMAIL = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");
    static final Set<String> PUBLIC_ATTRIBUTES = Set.of(
            "BRAND", "MODEL", "STYLE", "YEAR", "COLOR", "DISPLACEMENT_CC", "FUEL", "DRIVETRAIN", "DOORS", "CAPACITY");
    static final String REPORT_PATH = "/informe/";
    private static final int CODE_ATTEMPTS = 8;

    @Inject
    VerificationOrderRepository repository;

    @Inject
    VerificationSettings settings;

    @Inject
    ChargePort chargePort;

    @Inject
    VehicleRegistryPort vehicleRegistryPort;

    @Inject
    PartnerSchedulingPort partnerPort;

    @Inject
    NotificationPort notificationPort;

    @Inject
    ListingCodePort listingCodePort;

    // ---------- Requester ----------

    public VerificationViews.Offers offers() {
        boolean payments = chargePort.available();
        List<VerificationViews.Offer> levels = new ArrayList<>();
        for (VerificationLevel level : VerificationLevel.values()) {
            Optional<BigDecimal> price = settings.price(level);
            levels.add(new VerificationViews.Offer(level, price.orElse(null), settings.currency(),
                    payments && price.isPresent()));
        }
        return new VerificationViews.Offers(levels.stream().anyMatch(VerificationViews.Offer::available), levels,
                settings.consentVersion());
    }

    /** The plate written by the person, or the one of the Motoria listing when the order comes from its page. */
    String plateOf(VerificationRequests.CreateOrder request) {
        if (request.listingCode() != null && !request.listingCode().isBlank()) {
            return listingCodePort.findByCode(request.listingCode())
                    .map(ListingCodePort.ListingRef::plate)
                    .filter(value -> value != null && !value.isBlank())
                    .orElseThrow(() -> new InvalidRequestException(VerificationErrorCodes.VERIFICATION_INVALID_PLATE,
                            "The listing " + request.listingCode() + " was not found"));
        }
        return request.plate();
    }

    @Transactional
    public VerificationViews.Order create(UUID requesterId, VerificationRequests.CreateOrder request) {
        String plate = VerificationPlate.normalize(plateOf(request));
        if (!VerificationPlate.isValid(plate)) {
            throw new InvalidRequestException(VerificationErrorCodes.VERIFICATION_INVALID_PLATE, "Invalid plate");
        }
        String link = request.listingUrl() == null || request.listingUrl().isBlank() ? null : request.listingUrl().strip();
        if (link != null && (link.length() > 500 || !LINK.matcher(link).matches())) {
            throw new InvalidRequestException(VerificationErrorCodes.VERIFICATION_INVALID_LINK,
                    "The listing link must be an http or https address");
        }
        String name = request.contactName() == null ? "" : request.contactName().strip();
        String phone = request.contactPhone() == null ? "" : request.contactPhone().strip();
        String email = request.contactEmail() == null || request.contactEmail().isBlank() ? null
                : request.contactEmail().strip();
        if (name.length() < 2 || phone.replaceAll("\\D", "").length() < 8 || (email != null && !EMAIL.matcher(email).matches())) {
            throw new InvalidRequestException(VerificationErrorCodes.VERIFICATION_CONTACT_REQUIRED,
                    "A contact name and phone are required");
        }
        if (request.level() == VerificationLevel.FULL && !request.ownerConsent()) {
            throw new BusinessRuleException(VerificationErrorCodes.VERIFICATION_OWNER_CONSENT_REQUIRED,
                    "The in-person review needs the owner's consent");
        }
        BigDecimal price = settings.price(request.level())
                .filter(value -> chargePort.available())
                .orElseThrow(() -> new BusinessRuleException(VerificationErrorCodes.VERIFICATION_NOT_AVAILABLE,
                        "This verification is not offered yet"));
        if (request.acceptedPrice() == null || price.compareTo(request.acceptedPrice()) != 0) {
            throw new BusinessRuleException(VerificationErrorCodes.VERIFICATION_PRICE_MISMATCH,
                    "The price changed; review it before paying");
        }
        if (repository.countPendingPayment(requesterId) >= settings.maxPendingPerUser()) {
            throw new BusinessRuleException(VerificationErrorCodes.VERIFICATION_TOO_MANY_OPEN,
                    "Too many orders waiting for payment");
        }
        VerificationOrder order = VerificationOrder.create(newCode(), requesterId, settings.country(), plate, link,
                request.level(), price, settings.currency(), name, phone, email, request.ownerConsent(),
                settings.consentVersion());
        repository.persistAndFlush(order);
        ChargeSnapshot charge = chargePort.open(new ChargeRequest(ChargePurpose.VERIFICATION_ORDER, order.getId(),
                requesterId, price, settings.currency(), description(order)));
        order.attachCharge(charge.id());
        Log.infov("verification.order.created order={0} code={1} level={2}", order.getId(), order.getCode(),
                order.getLevel());
        return toOrder(order, charge.checkoutUrl(), Instant.now());
    }

    @Transactional
    public PageResponse<VerificationViews.Order> listMine(UUID requesterId, int page, int size) {
        int safePage = Math.max(0, page);
        int safeSize = Math.min(Math.max(1, size), 50);
        PanacheQuery<VerificationOrder> query = repository.findByRequester(requesterId, safePage, safeSize);
        Instant now = Instant.now();
        return new PageResponse<>(query.list().stream().map(order -> toOrder(order, checkout(order), now)).toList(),
                safePage, safeSize, query.count());
    }

    @Transactional
    public VerificationViews.Order getMine(UUID requesterId, UUID orderId) {
        VerificationOrder order = mine(requesterId, orderId, false);
        return toOrder(order, checkout(order), Instant.now());
    }

    @Transactional
    public VerificationViews.Order cancelMine(UUID requesterId, UUID orderId) {
        VerificationOrder order = mine(requesterId, orderId, true);
        Instant now = Instant.now();
        transition(() -> order.cancelByRequester(now));
        return toOrder(order, null, now);
    }

    /** A new share link of the delivered report; the previous one stops working. */
    @Transactional
    public VerificationViews.ShareLink share(UUID requesterId, UUID orderId) {
        VerificationOrder order = mine(requesterId, orderId, true);
        Instant now = Instant.now();
        String[] token = new String[1];
        transition(() -> token[0] = order.issueShareToken(now, settings.reportLinkValidity()));
        return new VerificationViews.ShareLink(token[0], REPORT_PATH + token[0], order.getReportExpiresAt());
    }

    @Transactional
    public VerificationViews.Order revokeShare(UUID requesterId, UUID orderId) {
        VerificationOrder order = mine(requesterId, orderId, true);
        order.revokeShareToken();
        return toOrder(order, null, Instant.now());
    }

    @Transactional
    public VerificationViews.Report reportForRequester(UUID requesterId, UUID orderId) {
        VerificationOrder order = mine(requesterId, orderId, false);
        if (order.getStatus() != VerificationStatus.DELIVERED) {
            throw new NotFoundException(VerificationErrorCodes.VERIFICATION_REPORT_NOT_FOUND, "Report not delivered");
        }
        return toReport(order);
    }

    /** Public, read only. A malformed, unknown, revoked or expired token answers the same «not found». */
    @Transactional
    public VerificationViews.Report sharedReport(String token) {
        if (!ReportTokens.wellFormed(token)) {
            throw reportNotFound();
        }
        VerificationOrder order = repository.findByTokenHash(ReportTokens.hash(token)).orElseThrow(this::reportNotFound);
        if (!order.sharedReportReadable(Instant.now())) {
            throw reportNotFound();
        }
        return toReport(order);
    }

    // ---------- Backoffice ----------

    @Transactional
    public PageResponse<VerificationViews.BackofficeOrder> list(VerificationStatus status, int page, int size) {
        int safePage = Math.max(0, page);
        int safeSize = Math.min(Math.max(1, size), 100);
        PanacheQuery<VerificationOrder> query = repository.findByStatus(status, safePage, safeSize);
        return new PageResponse<>(query.list().stream().map(this::toBackoffice).toList(), safePage, safeSize,
                query.count());
    }

    @Transactional
    public VerificationViews.BackofficeOrder get(UUID orderId) {
        return toBackoffice(find(orderId, false));
    }

    @Transactional
    public VerificationViews.BackofficeOrder start(UUID orderId, String operator) {
        return change(orderId, order -> order.start(operator, Instant.now()));
    }

    @Transactional
    public VerificationViews.BackofficeOrder assignPartner(UUID orderId, UUID partnerId) {
        if (partnerPort.findPartner(partnerId).isEmpty()) {
            throw new NotFoundException(VerificationErrorCodes.VERIFICATION_PARTNER_NOT_FOUND, "Partner not found");
        }
        return change(orderId, order -> order.assignPartner(partnerId));
    }

    @Transactional
    public VerificationViews.BackofficeOrder waitForOwner(UUID orderId) {
        VerificationViews.BackofficeOrder view = change(orderId, VerificationOrder::waitForOwner);
        notifyRequester(find(orderId, false), "Su verificación espera la cita con el propietario",
                "Coordinamos con el propietario la revisión presencial en el taller aliado. Le avisaremos cuando"
                        + " el informe esté listo.");
        return view;
    }

    @Transactional
    public VerificationViews.BackofficeOrder ownerReady(UUID orderId) {
        return change(orderId, VerificationOrder::ownerReady);
    }

    @Transactional
    public VerificationViews.BackofficeOrder linkInspection(UUID orderId, UUID inspectionId) {
        return change(orderId, order -> order.linkInspection(inspectionId));
    }

    @Transactional
    public VerificationViews.BackofficeOrder saveResults(UUID orderId, VerificationRequests.SaveResults results) {
        return change(orderId, order -> order.saveResults(results.aiSummary(), results.mechanicalSummary(),
                results.conclusion(), results.verdict()));
    }

    @Audited
    @Transactional
    public VerificationViews.BackofficeOrder deliver(UUID orderId) {
        VerificationOrder order = find(orderId, true);
        String missing = order.missingForDelivery();
        if (missing != null) {
            throw new BusinessRuleException(VerificationErrorCodes.VERIFICATION_NOT_DELIVERABLE,
                    "The order cannot be delivered yet", List.of(missing));
        }
        transition(() -> order.deliver(Instant.now()));
        notifyRequester(order, "Su verificación " + order.getCode() + " está lista",
                "Ya puede ver el informe de la placa " + order.getPlate()
                        + " en «Mis verificaciones» y crear un enlace para compartirlo.");
        Log.infov("verification.order.delivered order={0}", order.getId());
        return toBackoffice(order);
    }

    /** ADMIN: the service cannot be delivered; the order closes and its payment is given back. */
    @Audited
    @Transactional
    public VerificationViews.BackofficeOrder refund(UUID orderId, String reason) {
        VerificationOrder order = find(orderId, true);
        Instant now = Instant.now();
        transition(() -> order.refund(reason, now));
        if (order.getChargeId() != null) {
            chargePort.refundPaid(order.getChargeId(), "Verificación no entregada: " + reason);
        }
        notifyRequester(order, "Devolvimos el pago de su verificación " + order.getCode(),
                "No pudimos completar la verificación de la placa " + order.getPlate()
                        + ". Le devolvimos el pago por el mismo medio que usó.");
        Log.infov("verification.order.refunded order={0}", order.getId());
        return toBackoffice(order);
    }

    /**
     * Queries the registry through the vehicle module (reusing fresh data). Outside a transaction, like the registry
     * check of the listings: the vehicle is registered (or found) by plate, then queried.
     */
    public VerificationViews.BackofficeOrder checkRegistry(UUID orderId, UUID operatorId) {
        VerificationOrder snapshot = QuarkusTransaction.requiringNew().call(() -> find(orderId, false));
        if (snapshot.getStatus() != VerificationStatus.IN_PROGRESS
                && snapshot.getStatus() != VerificationStatus.WAITING_OWNER) {
            throw new InvalidStateException(VerificationErrorCodes.VERIFICATION_INVALID_STATE,
                    "Start the order before querying the registry");
        }
        UUID vehicleId = snapshot.getVehicleId() != null ? snapshot.getVehicleId()
                : vehicleRegistryPort.registerPlate(snapshot.getCountryCode(), snapshot.getPlate());
        RegistryCheckAnswer answer = vehicleRegistryPort.checkForVerification(vehicleId, operatorId);
        if (answer == RegistryCheckAnswer.RETRY) {
            throw new DependencyUnavailableException(VerificationErrorCodes.VERIFICATION_REGISTRY_UNAVAILABLE,
                    "The registry could not answer now; try again later");
        }
        return QuarkusTransaction.requiringNew().call(() -> {
            VerificationOrder order = find(orderId, true);
            transition(() -> order.recordRegistry(vehicleId, answer.name(), Instant.now()));
            return toBackoffice(order);
        });
    }

    // ---------- Helpers ----------

    private VerificationViews.BackofficeOrder change(UUID orderId, Consumer<VerificationOrder> action) {
        VerificationOrder order = find(orderId, true);
        transition(() -> action.accept(order));
        return toBackoffice(order);
    }

    private static void transition(Runnable action) {
        try {
            action.run();
        } catch (IllegalStateException exception) {
            throw new InvalidStateException(VerificationErrorCodes.VERIFICATION_INVALID_STATE, exception.getMessage());
        }
    }

    private VerificationOrder find(UUID orderId, boolean lock) {
        Optional<VerificationOrder> order = lock ? repository.findForUpdate(orderId) : repository.findByIdOptional(orderId);
        return order.orElseThrow(() -> new NotFoundException(VerificationErrorCodes.VERIFICATION_ORDER_NOT_FOUND,
                "Order not found"));
    }

    /** Another person's order answers «not found», never «forbidden» (no enumeration). */
    private VerificationOrder mine(UUID requesterId, UUID orderId, boolean lock) {
        VerificationOrder order = find(orderId, lock);
        if (!order.belongsTo(requesterId)) {
            throw new NotFoundException(VerificationErrorCodes.VERIFICATION_ORDER_NOT_FOUND, "Order not found");
        }
        return order;
    }

    private String newCode() {
        for (int attempt = 0; attempt < CODE_ATTEMPTS; attempt++) {
            String code = VerificationCodes.next();
            if (repository.findByCode(code).isEmpty()) {
                return code;
            }
        }
        throw new IllegalStateException("Could not find a free order code");
    }

    private String checkout(VerificationOrder order) {
        if (order.getStatus() != VerificationStatus.PENDING_PAYMENT || order.getChargeId() == null) {
            return null;
        }
        return chargePort.find(order.getChargeId()).map(ChargeSnapshot::checkoutUrl).orElse(null);
    }

    private static String description(VerificationOrder order) {
        return "Verificación Motoria " + order.getCode()
                + (order.getLevel() == VerificationLevel.FULL ? " (evaluación completa)" : " (expediente digital)");
    }

    private void notifyRequester(VerificationOrder order, String title, String body) {
        notificationPort.notify(order.getRequesterId(), NotificationType.VERIFICATION_ORDER, cut(title, 160),
                cut(body, 600), "/mis-verificaciones");
    }

    private NotFoundException reportNotFound() {
        return new NotFoundException(VerificationErrorCodes.VERIFICATION_REPORT_NOT_FOUND, "Report not found");
    }

    static VerificationViews.Order toOrder(VerificationOrder order, String checkoutUrl, Instant now) {
        boolean shared = order.sharedReportReadable(now);
        return new VerificationViews.Order(order.getId(), order.getCode(), order.getPlate(), order.getListingUrl(),
                order.getLevel(), order.getAmount(), order.getCurrency(), order.getStatus(), order.getChargeId(),
                checkoutUrl, order.getCreatedAt(), order.getPaidAt(), order.getDeliveredAt(), order.getClosedAt(),
                order.getCloseReason(), shared, shared ? order.getReportExpiresAt() : null);
    }

    private VerificationViews.BackofficeOrder toBackoffice(VerificationOrder order) {
        String partnerName = order.getPartnerId() == null ? null
                : partnerPort.findPartner(order.getPartnerId()).map(PartnerPublicSnapshot::name).orElse(null);
        return new VerificationViews.BackofficeOrder(order.getId(), order.getCode(), order.getPlate(),
                order.getCountryCode(), order.getListingUrl(), order.getLevel(), order.getAmount(), order.getCurrency(),
                order.getStatus(), order.getRequesterId(), order.getContactName(), order.getContactPhone(),
                order.getContactEmail(), order.isOwnerConsent(), order.getConsentVersion(), order.getChargeId(),
                order.getAssignedTo(), order.getPartnerId(), partnerName, order.getVehicleId(),
                order.getRegistryAnswer(), order.getRegistryCheckedAt(), order.getInspectionId(), order.getAiSummary(),
                order.getMechanicalSummary(), order.getConclusion(), order.getVerdict(),
                order.getStatus().isClosed() ? null : order.missingForDelivery(), order.getCreatedAt(),
                order.getPaidAt(), order.getDeliveredAt(), order.getClosedAt(), order.getCloseReason(),
                order.getUpdatedAt());
    }

    VerificationViews.Report toReport(VerificationOrder order) {
        VerificationViews.RegistrySection registry = null;
        if (order.getRegistryAnswer() != null) {
            Optional<VehicleSnapshot> vehicle = order.getVehicleId() == null ? Optional.empty()
                    : vehicleRegistryPort.findVehicle(order.getVehicleId());
            registry = new VerificationViews.RegistrySection(order.getRegistryAnswer(),
                    vehicle.map(VehicleSnapshot::status).orElse(null),
                    vehicle.map(VehicleSnapshot::transferBlocked).orElse(false),
                    vehicle.map(VehicleSnapshot::transferBlockReason).orElse(null),
                    vehicle.map(VehicleSnapshot::registryCheckedAt).orElse(order.getRegistryCheckedAt()),
                    vehicle.map(value -> value.attributes().stream()
                            .filter(attribute -> PUBLIC_ATTRIBUTES.contains(attribute.key()))
                            .map(attribute -> new VerificationViews.RegistryAttribute(attribute.key(), attribute.value()))
                            .toList()).orElse(List.of()));
        }
        VerificationViews.PartnerSection partner = order.getPartnerId() == null ? null
                : partnerPort.findPartner(order.getPartnerId())
                        .map(value -> new VerificationViews.PartnerSection(value.name(), value.province()))
                        .orElse(null);
        return new VerificationViews.Report(order.getCode(), order.getPlate(), order.getLevel(), order.getDeliveredAt(),
                order.getReportExpiresAt(), registry, order.getAiSummary(), order.getMechanicalSummary(), partner,
                order.getInspectionId(), order.getConclusion(), order.getVerdict());
    }

    private static String cut(String text, int max) {
        return text.length() > max ? text.substring(0, max - 3) + "..." : text;
    }
}
