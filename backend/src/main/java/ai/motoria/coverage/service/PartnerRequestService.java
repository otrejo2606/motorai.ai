package ai.motoria.coverage.service;

import ai.motoria.common.audit.Audited;
import ai.motoria.common.dto.PageResponse;
import ai.motoria.common.exception.BusinessRuleException;
import ai.motoria.common.exception.InvalidRequestException;
import ai.motoria.common.exception.InvalidStateException;
import ai.motoria.common.exception.MotoriaException;
import ai.motoria.common.exception.NotFoundException;
import ai.motoria.common.persistence.UniqueViolations;
import ai.motoria.common.port.UserContactPort;
import ai.motoria.coverage.domain.Agreement;
import ai.motoria.coverage.domain.ClaimComponent;
import ai.motoria.coverage.domain.Contract;
import ai.motoria.coverage.domain.CoverageCodes;
import ai.motoria.coverage.domain.CoverageEvent;
import ai.motoria.coverage.domain.CoverageProduct;
import ai.motoria.coverage.domain.Offer;
import ai.motoria.coverage.domain.Partner;
import ai.motoria.coverage.domain.PartnerRequest;
import ai.motoria.coverage.domain.ProductFlow;
import ai.motoria.coverage.domain.RequestOrigin;
import ai.motoria.coverage.domain.RequestSource;
import ai.motoria.coverage.domain.RequestStatus;
import ai.motoria.coverage.domain.RvScope;
import ai.motoria.coverage.domain.VehicleInfo;
import ai.motoria.coverage.dto.CoverageRequests;
import ai.motoria.coverage.dto.CoverageViews;
import ai.motoria.coverage.exception.CoverageErrorCodes;
import ai.motoria.coverage.integration.InsurancePartnerPort;
import ai.motoria.coverage.integration.PartnerDispatch;
import ai.motoria.coverage.integration.PartnerHandoff;
import ai.motoria.coverage.integration.WarrantyProviderPort;
import ai.motoria.coverage.repository.AgreementRepository;
import ai.motoria.coverage.repository.AttributionEventRepository;
import ai.motoria.coverage.repository.ContractRepository;
import ai.motoria.coverage.repository.CoverageEventRepository;
import ai.motoria.coverage.repository.OfferRepository;
import ai.motoria.coverage.repository.PartnerRepository;
import ai.motoria.coverage.repository.PartnerRequestRepository;
import io.quarkus.hibernate.orm.panache.PanacheQuery;
import io.quarkus.logging.Log;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.PersistenceException;
import jakarta.transaction.Transactional;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Requests to partners (add-respaldo-aliados, design D2, D3, D7 and D8). The buyer asks with the specific consent for
 * the product and the partner; in the pilot the operator moves each request by hand with the partner's answers.
 * Nothing is shown as covered without the contract.
 */
@ApplicationScoped
public class PartnerRequestService {

    private static final int CODE_ATTEMPTS = 8;
    static final String DATA_SENT = "Vehículo, informe vigente, nombre y teléfono del comprador";

    @Inject
    PartnerRequestRepository requests;

    @Inject
    PartnerRepository partners;

    @Inject
    AgreementRepository agreements;

    @Inject
    OfferRepository offers;

    @Inject
    ContractRepository contracts;

    @Inject
    CoverageEventRepository eventRepository;

    @Inject
    AttributionEventRepository attributionEvents;

    @Inject
    VehicleResolver vehicles;

    @Inject
    AttributionService attribution;

    @Inject
    CoverageTimeline timeline;

    @Inject
    CoverageNotifier notifier;

    @Inject
    CoverageSettings settings;

    @Inject
    InsurancePartnerPort insurancePort;

    @Inject
    WarrantyProviderPort warrantyPort;

    @Inject
    UserContactPort userContactPort;

    @Inject
    FinancingMirror financingMirror;

    // ---------- Buyer ----------

    @Transactional
    public List<CoverageViews.PartnerOption> partnerOptions(CoverageProduct product) {
        Instant now = Instant.now();
        return partners.activeOfType(product.partnerType()).stream()
                .map(partner -> new CoverageViews.PartnerOption(partner.getId(), partner.getName(), partner.getType(),
                        partner.isDemo(), agreements.inForce(partner.getId(), product, now).isPresent(),
                        partner.getLicense()))
                .toList();
    }

    @Transactional
    public CoverageViews.RequestView create(UUID buyerId, CoverageRequests.CreateRequest request) {
        if (request.product() == CoverageProduct.FINANCING) {
            throw new BusinessRuleException(CoverageErrorCodes.COVERAGE_FINANCING_USES_CREDIT,
                    "Financing is requested through the credit study");
        }
        requireConsent(request.consentAccepted(), request.consentVersion());
        Partner partner = partners.findByIdOptional(request.partnerId())
                .filter(value -> value.serves(request.product()))
                .orElseThrow(() -> new BusinessRuleException(CoverageErrorCodes.COVERAGE_PARTNER_NOT_AVAILABLE,
                        "This partner does not offer the product"));
        Instant now = Instant.now();
        RequestSource source = RequestSource.BUYER;
        Optional<VehicleResolver.Resolved> resolved;
        if (request.upgradeContractId() != null) {
            Contract contract = contracts.findByIdOptional(request.upgradeContractId())
                    .filter(value -> value.belongsTo(buyerId) && value.getIncludedWarrantyId() != null)
                    .orElseThrow(() -> new NotFoundException(CoverageErrorCodes.COVERAGE_CONTRACT_NOT_FOUND,
                            "Warranty not found"));
            resolved = vehicles.fromListing(contract.getListingId(), now);
            source = RequestSource.INCLUDED_UPGRADE;
        } else if (request.listingId() != null) {
            resolved = vehicles.fromListing(request.listingId(), now);
        } else if (request.verificationOrderId() != null) {
            resolved = vehicles.fromReport(request.verificationOrderId(), buyerId, now);
        } else {
            resolved = Optional.empty();
        }
        VehicleResolver.Resolved vehicle = resolved.orElseThrow(() -> new BusinessRuleException(
                CoverageErrorCodes.COVERAGE_VEHICLE_REQUIRED, "A Motoria listing or a delivered report is required"));
        Plan plan = request.product() == CoverageProduct.WARRANTY ? plan(request.planMonths(), source) : null;
        RvScope rvScope = request.product() == CoverageProduct.WARRANTY ? rvScope(vehicle, request.rvScope()) : null;
        RequestOrigin origin = request.origin() != null ? request.origin()
                : request.listingId() != null ? RequestOrigin.LISTING
                : request.verificationOrderId() != null ? RequestOrigin.VERIFICATION_REPORT : null;
        PartnerRequest entity = open(buyerId, request.product(), partner, vehicle, request.consentVersion(), source,
                origin, created -> {
                    if (plan != null) {
                        created.requestPlan(plan.months(), plan.price(), plan.currency());
                    }
                    created.rvScope(rvScope);
                }, now);
        return view(entity, partner, handoff(entity, partner));
    }

    /**
     * Creates and stores a request with the buyer's consent (shared by «Cotizar» and the broker contact of design D13):
     * one open request per buyer, vehicle and product; contact attribution; data sent only with the consent.
     */
    PartnerRequest open(UUID buyerId, CoverageProduct product, Partner partner, VehicleResolver.Resolved vehicle,
                        String consentVersion, RequestSource source, RequestOrigin origin,
                        java.util.function.Consumer<PartnerRequest> details, Instant now) {
        requests.findBlocking(buyerId, vehicle.key(), product).ifPresent(existing -> {
            throw duplicate(existing.getCode());
        });
        Optional<Agreement> agreement = agreements.inForce(partner.getId(), product, now);
        Duration window = agreement.map(value -> Duration.ofDays(value.getAttributionDays()))
                .orElse(settings.attributionWindow());
        PartnerRequest entity = PartnerRequest.create(newCode(), product, buyerId, partner.getId(),
                agreement.map(Agreement::getId).orElse(null), vehicle.key(), vehicle.listingId(), vehicle.externalUrl(),
                vehicle.verificationOrderId(), vehicle.vehicle(), consentVersion, now, window, source);
        entity.contactType(vehicle.contact());
        entity.origin(origin);
        if (product == CoverageProduct.WARRANTY) {
            entity.recordFailures(vehicle.failures());
        }
        if (details != null) {
            try {
                details.accept(entity);
            } catch (IllegalArgumentException | IllegalStateException exception) {
                throw new InvalidRequestException(CoverageErrorCodes.COVERAGE_INVALID_DATA, exception.getMessage());
            }
        }
        requests.persist(entity);
        try {
            requests.flush();
        } catch (PersistenceException exception) {
            if (UniqueViolations.isUniqueViolation(exception)) {
                String code = requests.findBlocking(buyerId, vehicle.key(), product)
                        .map(PartnerRequest::getCode).orElse(null);
                throw duplicate(code);
            }
            throw exception;
        }
        timeline.status(CoverageEvent.Subject.REQUEST, entity.getId(), null, entity.getStatus(),
                "Consentimiento " + entity.getConsentVersion()
                        + (origin == null ? "" : " · origen " + origin.name()), now);
        attribution.contact(entity, now);
        Log.infov("coverage.request.created request={0} code={1} product={2} origin={3}", entity.getId(),
                entity.getCode(), entity.getProduct(), origin);
        return entity;
    }

    void requireConsent(boolean accepted, String version) {
        if (!accepted || !settings.consentVersion().equals(version)) {
            throw new BusinessRuleException(CoverageErrorCodes.COVERAGE_CONSENT_REQUIRED,
                    "The specific consent for this product and partner is required",
                    List.of(settings.consentVersion()));
        }
    }

    /** The optional warranty plan (design D12): one of the enabled plans, with its configured starting price. */
    private Plan plan(Integer months, RequestSource source) {
        if (months == null) {
            if (source == RequestSource.INCLUDED_UPGRADE) {
                return null;
            }
            throw new BusinessRuleException(CoverageErrorCodes.COVERAGE_PLAN_NOT_AVAILABLE,
                    "Choose a warranty plan", settings.warrantyEnabledMonths().stream().map(String::valueOf).toList());
        }
        BigDecimal price = settings.warrantyPlanPrices().get(months);
        if (price == null || !settings.warrantyEnabledMonths().contains(months)) {
            throw new BusinessRuleException(CoverageErrorCodes.COVERAGE_PLAN_NOT_AVAILABLE,
                    "That warranty plan is not offered", settings.warrantyEnabledMonths().stream()
                    .map(String::valueOf).toList());
        }
        return new Plan(months, price, settings.warrantyCurrency());
    }

    /** A motorhome must say whether it asks for the living area too; for other vehicles the choice does not apply. */
    private static RvScope rvScope(VehicleResolver.Resolved vehicle, RvScope requested) {
        if (vehicle.isMotorhome()) {
            if (requested == null) {
                throw new BusinessRuleException(CoverageErrorCodes.COVERAGE_RV_SCOPE_REQUIRED,
                        "Say whether the warranty covers the chassis and engine only or the living area too");
            }
            return requested;
        }
        // A report does not say the category: the buyer may still say it is a motorhome.
        return vehicle.category() == null ? requested : null;
    }

    private record Plan(int months, BigDecimal price, String currency) {
    }

    /** «Mis respaldos»: requests (the financing ones mirrored from the credit study), policies, warranties and claims. */
    @Transactional
    public List<CoverageViews.RequestView> mine(UUID buyerId) {
        financingMirror.syncBuyer(buyerId);
        List<PartnerRequest> list = requests.forBuyer(buyerId);
        return views(list);
    }

    @Transactional
    public CoverageViews.RequestView acceptOffer(UUID buyerId, UUID requestId, UUID offerId) {
        PartnerRequest request = mine(buyerId, requestId);
        Offer offer = offers.findByIdOptional(offerId).filter(value -> value.getRequestId().equals(requestId))
                .orElseThrow(() -> new NotFoundException(CoverageErrorCodes.COVERAGE_OFFER_NOT_FOUND, "Offer not found"));
        if (request.getStatus() != ProductFlow.offeredStatus(request.getProduct())
                || request.getProduct() == CoverageProduct.FINANCING) {
            throw new InvalidStateException(CoverageErrorCodes.COVERAGE_INVALID_STATE, "There is no offer to accept");
        }
        Instant now = Instant.now();
        RequestStatus from = request.getStatus();
        transition(() -> {
            offer.accept(now);
            request.move(RequestStatus.ACCEPTED, "Oferta aceptada: " + offer.getLabel(), now);
        });
        offers.forRequest(requestId).stream().filter(other -> !other.getId().equals(offerId)).forEach(Offer::decline);
        timeline.status(CoverageEvent.Subject.REQUEST, request.getId(), from, request.getStatus(), offer.getLabel(), now);
        return view(request);
    }

    /** The buyer gives up: with a pending offer it is a decline, before that a cancellation. */
    @Transactional
    public CoverageViews.RequestView withdraw(UUID buyerId, UUID requestId) {
        PartnerRequest request = mine(buyerId, requestId);
        if (request.getProduct() == CoverageProduct.FINANCING) {
            throw new BusinessRuleException(CoverageErrorCodes.COVERAGE_FINANCING_USES_CREDIT,
                    "Withdraw the credit request in the credit study");
        }
        RequestStatus to = request.getStatus() == ProductFlow.offeredStatus(request.getProduct())
                || request.getStatus() == RequestStatus.ACCEPTED ? RequestStatus.DECLINED_BY_BUYER : RequestStatus.CANCELLED;
        Instant now = Instant.now();
        RequestStatus from = request.getStatus();
        transition(() -> request.move(to, null, now));
        offers.forRequest(requestId).forEach(Offer::decline);
        timeline.status(CoverageEvent.Subject.REQUEST, request.getId(), from, to, null, now);
        return view(request);
    }

    // ---------- Backoffice ----------

    @Transactional
    public PageResponse<CoverageViews.RequestView> tray(CoverageProduct product, RequestStatus status, int page, int size) {
        int safePage = Math.max(0, page);
        int safeSize = Math.min(Math.max(1, size), 100);
        PanacheQuery<PartnerRequest> query = requests.tray(product, status, safePage, safeSize);
        return new PageResponse<>(views(query.list()), safePage, safeSize, query.count());
    }

    /**
     * Counts of the tray by status, and for insurance the funnel measured separately (design D13): requests, quotes
     * received, policies in force (with number, verified dates and document) and renewals.
     */
    @Transactional
    public CoverageViews.RequestCounts counts(CoverageProduct product) {
        Map<RequestStatus, Long> byStatus = new java.util.EnumMap<>(RequestStatus.class);
        requests.countByStatus(product).forEach(byStatus::put);
        CoverageViews.InsuranceFunnel insurance = null;
        if (product == null || product == CoverageProduct.INSURANCE) {
            insurance = new CoverageViews.InsuranceFunnel(requests.count("product", CoverageProduct.INSURANCE),
                    requests.countQuoted(CoverageProduct.INSURANCE), contracts.countEvidencedPolicies(Instant.now()),
                    attributionEvents.countRenewals(CoverageProduct.INSURANCE),
                    settings.insuranceRemunerationEnabled());
        }
        return new CoverageViews.RequestCounts(product, byStatus, insurance);
    }

    @Transactional
    public CoverageViews.BackofficeRequest detail(UUID requestId) {
        PartnerRequest request = find(requestId, false);
        Partner partner = partners.findByIdOptional(request.getPartnerId()).orElse(null);
        CoverageViews.BuyerContact buyer = userContactPort.findContact(request.getBuyerId())
                .map(contact -> new CoverageViews.BuyerContact(contact.fullName(), contact.phone(), contact.email()))
                .orElse(null);
        List<RequestStatus> next = Arrays.stream(RequestStatus.values())
                .filter(to -> ProductFlow.canMove(request.getProduct(), request.getStatus(), to))
                .filter(to -> !to.isCovered())
                .toList();
        Map<UUID, PartnerRequest> byId = Map.of(request.getId(), request);
        return new CoverageViews.BackofficeRequest(view(request, partner, handoff(request, partner)), buyer,
                request.getConsentVersion(), request.getConsentedAt(), request.getContactType(),
                request.getRecordedFailures(), request.getPartnerDecisionNote(), request.isPriorCustomer(),
                request.getAgreementId(), next,
                attributionEvents.forRequest(request.getId()).stream()
                        .map(event -> CoverageViewMapper.line(event, byId)).toList());
    }

    @Audited
    @Transactional
    public CoverageViews.BackofficeRequest transition(UUID requestId, CoverageRequests.Transition change) {
        PartnerRequest request = find(requestId, true);
        Instant now = Instant.now();
        RequestStatus from = request.getStatus();
        transition(() -> request.move(change.to(), change.note(), now));
        timeline.status(CoverageEvent.Subject.REQUEST, request.getId(), from, change.to(), change.note(), now);
        if (change.to() == RequestStatus.SENT || change.to() == RequestStatus.ELIGIBILITY_CHECK) {
            Partner partner = partners.findByIdOptional(request.getPartnerId()).orElse(null);
            timeline.dataSent(CoverageEvent.Subject.REQUEST, request.getId(),
                    partner == null ? null : partner.getName(), DATA_SENT, now);
        }
        if (!change.to().isOpen()) {
            offers.forRequest(requestId).forEach(Offer::decline);
        }
        if (change.to() == RequestStatus.CANCELLED && from.isCovered()) {
            contracts.findByRequest(requestId).ifPresent(Contract::cancel);
            attribution.cancellation(request, now);
        }
        notifyBuyer(request, change.note());
        return detail(requestId);
    }

    @Audited
    @Transactional
    public CoverageViews.BackofficeRequest partnerDecision(UUID requestId, String note) {
        PartnerRequest request = find(requestId, true);
        if (request.getProduct() != CoverageProduct.WARRANTY) {
            throw new InvalidStateException(CoverageErrorCodes.COVERAGE_INVALID_STATE,
                    "Only a warranty needs the provider's written decision");
        }
        request.partnerDecision(note);
        timeline.note(CoverageEvent.Subject.REQUEST, request.getId(), CoverageEvent.Kind.NOTE,
                "Decisión escrita del proveedor: " + note, Instant.now());
        return detail(requestId);
    }

    @Audited
    @Transactional
    public CoverageViews.BackofficeRequest priorCustomer(UUID requestId, boolean prior) {
        PartnerRequest request = find(requestId, true);
        request.markPriorCustomer(prior);
        timeline.note(CoverageEvent.Subject.REQUEST, request.getId(), CoverageEvent.Kind.NOTE,
                prior ? "Cliente previo documentado del aliado" : "No es cliente previo", Instant.now());
        return detail(requestId);
    }

    /** The partner's quote or plan, loaded from its documents; it moves SENT to QUOTED or ELIGIBILITY_CHECK to OFFERED. */
    @Audited
    @Transactional
    public CoverageViews.BackofficeRequest addOffer(UUID requestId, CoverageRequests.AddOffer data) {
        PartnerRequest request = find(requestId, true);
        if (request.getProduct() == CoverageProduct.FINANCING) {
            throw new InvalidStateException(CoverageErrorCodes.COVERAGE_INVALID_STATE,
                    "Financing offers live in the credit study");
        }
        RequestStatus offered = ProductFlow.offeredStatus(request.getProduct());
        Instant now = Instant.now();
        RequestStatus from = request.getStatus();
        if (from != offered) {
            transition(() -> request.move(offered, "Oferta del aliado: " + data.label(), now));
            timeline.status(CoverageEvent.Subject.REQUEST, request.getId(), from, offered, data.label(), now);
        } else {
            timeline.note(CoverageEvent.Subject.REQUEST, request.getId(), CoverageEvent.Kind.NOTE,
                    "Nueva oferta: " + data.label(), now);
        }
        Offer offer;
        try {
            offer = Offer.create(requestId, data.label(), data.coverages(), data.planMonths(), data.price(),
                    data.deductible(), data.currency(), data.validUntil(), data.documentUrl(), data.terms());
        } catch (IllegalArgumentException exception) {
            throw new InvalidRequestException(CoverageErrorCodes.COVERAGE_INVALID_DATA, exception.getMessage());
        }
        offers.persist(offer);
        notifyBuyer(request, null);
        return detail(requestId);
    }

    /**
     * The partner issued the policy or activated the warranty: the contract with number, start and claims channel is
     * what allows «Asegurado» or «Con garantía activa».
     */
    @Audited
    @Transactional
    public CoverageViews.BackofficeRequest issue(UUID requestId, CoverageRequests.Issue data) {
        PartnerRequest request = find(requestId, true);
        if (request.getProduct() == CoverageProduct.FINANCING || request.getStatus() != RequestStatus.ACCEPTED) {
            throw new InvalidStateException(CoverageErrorCodes.COVERAGE_INVALID_STATE,
                    "Only an accepted insurance or warranty request can be issued");
        }
        boolean datesVerified = Boolean.TRUE.equals(data.datesVerified());
        if (request.getProduct() == CoverageProduct.INSURANCE
                && (data.documentUrl() == null || data.documentUrl().isBlank() || !datesVerified)) {
            throw new BusinessRuleException(CoverageErrorCodes.COVERAGE_POLICY_EVIDENCE_REQUIRED,
                    "A policy is shown in force only with its number, verified dates and the issued document");
        }
        Instant now = Instant.now();
        Set<ClaimComponent> components = data.components() == null || data.components().isEmpty() ? null
                : EnumSet.copyOf(data.components());
        Contract contract;
        try {
            contract = Contract.issue(request.getProduct(), request.getId(), null, request.getBuyerId(),
                    request.getPartnerId(), data.number(), data.startsAt(), data.endsAt(), data.claimsChannel(),
                    new Contract.Terms(data.planMonths(), components, data.premium(), data.maxClaimAmount(),
                            data.currency(), data.waitingDays() == null ? 0 : data.waitingDays(),
                            data.waitingKm() == null ? 0 : data.waitingKm(),
                            data.startKm() != null ? data.startKm() : request.vehicle().mileage(), data.maxKm()));
        } catch (IllegalStateException | IllegalArgumentException exception) {
            throw new InvalidRequestException(CoverageErrorCodes.COVERAGE_INVALID_DATA, exception.getMessage());
        }
        contract.describeVehicle(request.getListingId(), request.vehicle().label(), request.getRecordedFailures());
        try {
            contract.document(data.documentUrl(), datesVerified ? now : null);
        } catch (IllegalArgumentException exception) {
            throw new InvalidRequestException(CoverageErrorCodes.COVERAGE_INVALID_DATA, exception.getMessage());
        }
        contracts.persist(contract);
        RequestStatus from = request.getStatus();
        transition(() -> request.markCovered(contract, now));
        timeline.status(CoverageEvent.Subject.REQUEST, request.getId(), from, request.getStatus(),
                "N.º " + contract.getNumber(), now);
        request.loanInsuranceEvidence(data.loanInsuranceEvidence());
        attribution.closing(request, data.premium(), data.currency(), now);
        notifyBuyer(request, "Número " + contract.getNumber() + ". Reclamos: " + contract.getClaimsChannel() + ".");
        return detail(requestId);
    }

    // ---------- Helpers ----------

    List<CoverageViews.RequestView> views(List<PartnerRequest> list) {
        if (list.isEmpty()) {
            return List.of();
        }
        List<UUID> ids = list.stream().map(PartnerRequest::getId).toList();
        Map<UUID, Partner> partnerById = partners.list("id in ?1",
                list.stream().map(PartnerRequest::getPartnerId).distinct().toList()).stream()
                .collect(Collectors.toMap(Partner::getId, Function.identity()));
        Map<UUID, List<Offer>> offersByRequest = offers.forRequests(ids).stream()
                .collect(Collectors.groupingBy(Offer::getRequestId));
        Map<UUID, List<CoverageEvent>> eventsBySubject = eventRepository.forSubjects(ids).stream()
                .collect(Collectors.groupingBy(CoverageEvent::getSubjectId));
        Map<UUID, Contract> contractByRequest = contracts.list("requestId in ?1", ids).stream()
                .collect(Collectors.toMap(Contract::getRequestId, Function.identity()));
        return list.stream().map(request -> {
            Partner partner = partnerById.get(request.getPartnerId());
            PartnerHandoff handoff = request.getStatus().isOpen() ? handoff(request, partner) : null;
            return CoverageViewMapper.request(request, partner, offersByRequest.getOrDefault(request.getId(), List.of()),
                    contractByRequest.get(request.getId()), handoff,
                    eventsBySubject.getOrDefault(request.getId(), List.of()));
        }).toList();
    }

    CoverageViews.RequestView view(PartnerRequest request) {
        return views(List.of(request)).get(0);
    }

    private CoverageViews.RequestView view(PartnerRequest request, Partner partner, PartnerHandoff handoff) {
        return CoverageViewMapper.request(request, partner, offers.forRequest(request.getId()),
                contracts.findByRequest(request.getId()).orElse(null), handoff,
                eventRepository.forSubject(request.getId()));
    }

    PartnerHandoff handoff(PartnerRequest request, Partner partner) {
        if (partner == null || request.getProduct() == CoverageProduct.FINANCING) {
            return null;
        }
        PartnerDispatch dispatch = new PartnerDispatch(request.getCode(), request.getProduct(), partner.getName(),
                partner.getWhatsapp(), partner.getPortalUrl(), request.vehicle());
        return request.getProduct() == CoverageProduct.INSURANCE ? insurancePort.requestQuote(dispatch)
                : warrantyPort.requestEligibility(dispatch);
    }

    private void notifyBuyer(PartnerRequest request, String extra) {
        String product = StatusTexts.product(request.getProduct());
        String status = StatusTexts.request(request.getProduct(), request.getStatus());
        VehicleInfo vehicle = request.vehicle();
        String body = status + " · " + product + " " + request.getCode()
                + (vehicle.label().isBlank() ? "" : " (" + vehicle.label() + ")") + "."
                + (extra == null || extra.isBlank() ? "" : " " + extra);
        notifier.notify(request.getBuyerId(), "Su solicitud de " + product + " " + request.getCode() + ": " + status,
                body);
    }

    private PartnerRequest mine(UUID buyerId, UUID requestId) {
        PartnerRequest request = find(requestId, true);
        if (!request.belongsTo(buyerId)) {
            throw new NotFoundException(CoverageErrorCodes.COVERAGE_REQUEST_NOT_FOUND, "Request not found");
        }
        return request;
    }

    PartnerRequest find(UUID requestId, boolean lock) {
        Optional<PartnerRequest> request = lock ? requests.findForUpdate(requestId) : requests.findByIdOptional(requestId);
        return request.orElseThrow(() -> new NotFoundException(CoverageErrorCodes.COVERAGE_REQUEST_NOT_FOUND,
                "Request not found"));
    }

    static void transition(Runnable action) {
        try {
            action.run();
        } catch (IllegalStateException exception) {
            throw new InvalidStateException(CoverageErrorCodes.COVERAGE_INVALID_STATE, exception.getMessage());
        }
    }

    /** 409 with the code of the existing request in the details (spec: «le muestra el código de la existente»). */
    private static MotoriaException duplicate(String code) {
        return new MotoriaException(409, CoverageErrorCodes.COVERAGE_REQUEST_DUPLICATE,
                "There is already a request for this vehicle and product", code == null ? List.of() : List.of(code));
    }

    private String newCode() {
        for (int attempt = 0; attempt < CODE_ATTEMPTS; attempt++) {
            String code = CoverageCodes.nextRequest();
            if (requests.findByCode(code).isEmpty()) {
                return code;
            }
        }
        throw new IllegalStateException("Could not find a free request code");
    }
}
