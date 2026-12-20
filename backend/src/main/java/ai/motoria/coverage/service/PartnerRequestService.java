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
import ai.motoria.coverage.domain.RequestSource;
import ai.motoria.coverage.domain.RequestStatus;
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
                        partner.isDemo(), agreements.inForce(partner.getId(), product, now).isPresent()))
                .toList();
    }

    @Transactional
    public CoverageViews.RequestView create(UUID buyerId, CoverageRequests.CreateRequest request) {
        if (request.product() == CoverageProduct.FINANCING) {
            throw new BusinessRuleException(CoverageErrorCodes.COVERAGE_FINANCING_USES_CREDIT,
                    "Financing is requested through the credit study");
        }
        if (!request.consentAccepted() || !settings.consentVersion().equals(request.consentVersion())) {
            throw new BusinessRuleException(CoverageErrorCodes.COVERAGE_CONSENT_REQUIRED,
                    "The specific consent for this product and partner is required",
                    List.of(settings.consentVersion()));
        }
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
        requests.findBlocking(buyerId, vehicle.key(), request.product()).ifPresent(existing -> {
            throw duplicate(existing.getCode());
        });
        Optional<Agreement> agreement = agreements.inForce(partner.getId(), request.product(), now);
        Duration window = agreement.map(value -> Duration.ofDays(value.getAttributionDays()))
                .orElse(settings.attributionWindow());
        PartnerRequest entity = PartnerRequest.create(newCode(), request.product(), buyerId, partner.getId(),
                agreement.map(Agreement::getId).orElse(null), vehicle.key(), vehicle.listingId(), vehicle.externalUrl(),
                vehicle.verificationOrderId(), vehicle.vehicle(), request.consentVersion(), now, window, source);
        entity.contactType(vehicle.contact());
        if (request.product() == CoverageProduct.WARRANTY) {
            entity.recordFailures(vehicle.failures());
        }
        requests.persist(entity);
        try {
            requests.flush();
        } catch (PersistenceException exception) {
            if (UniqueViolations.isUniqueViolation(exception)) {
                String code = requests.findBlocking(buyerId, vehicle.key(), request.product())
                        .map(PartnerRequest::getCode).orElse(null);
                throw duplicate(code);
            }
            throw exception;
        }
        timeline.status(CoverageEvent.Subject.REQUEST, entity.getId(), null, entity.getStatus(),
                "Consentimiento " + entity.getConsentVersion(), now);
        attribution.contact(entity, now);
        Log.infov("coverage.request.created request={0} code={1} product={2}", entity.getId(), entity.getCode(),
                entity.getProduct());
        return view(entity, partner, handoff(entity, partner));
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
        contracts.persist(contract);
        RequestStatus from = request.getStatus();
        transition(() -> request.markCovered(contract, now));
        timeline.status(CoverageEvent.Subject.REQUEST, request.getId(), from, request.getStatus(),
                "N.º " + contract.getNumber(), now);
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
