package ai.motoria.coverage.service;

import ai.motoria.common.dto.PageResponse;
import ai.motoria.common.exception.BusinessRuleException;
import ai.motoria.common.exception.InvalidRequestException;
import ai.motoria.common.exception.InvalidStateException;
import ai.motoria.common.exception.NotFoundException;
import ai.motoria.common.persistence.UniqueViolations;
import ai.motoria.common.port.ListingSalePort;
import ai.motoria.common.port.ListingSaleSnapshot;
import ai.motoria.common.port.OmniaBrainEventsPort;
import ai.motoria.common.port.UserContactPort;
import ai.motoria.common.port.UserContactSnapshot;
import ai.motoria.coverage.domain.CoverageCodes;
import ai.motoria.coverage.domain.CoverageEvent;
import ai.motoria.coverage.domain.CoverageProduct;
import ai.motoria.coverage.domain.InsuranceCoverage;
import ai.motoria.coverage.domain.InsuranceQuote;
import ai.motoria.coverage.domain.InsuranceQuoteAdapterKind;
import ai.motoria.coverage.domain.InsuranceQuoteOption;
import ai.motoria.coverage.domain.InsuranceQuoteStatus;
import ai.motoria.coverage.domain.InsuredVehicleType;
import ai.motoria.coverage.domain.Partner;
import ai.motoria.coverage.domain.PartnerRequest;
import ai.motoria.coverage.domain.RequestOrigin;
import ai.motoria.coverage.domain.RequestSource;
import ai.motoria.coverage.domain.RuleEvent;
import ai.motoria.coverage.domain.VehicleInfo;
import ai.motoria.coverage.dto.CoverageViews;
import ai.motoria.coverage.dto.InsuranceQuoteRequests;
import ai.motoria.coverage.dto.InsuranceQuoteViews;
import ai.motoria.coverage.exception.CoverageErrorCodes;
import ai.motoria.coverage.integration.InsuranceQuoteAdapters;
import ai.motoria.coverage.integration.InsuranceQuotePort;
import ai.motoria.coverage.repository.CoverageEventRepository;
import ai.motoria.coverage.repository.InsuranceQuoteOptionRepository;
import ai.motoria.coverage.repository.InsuranceQuoteRepository;
import ai.motoria.coverage.repository.PartnerRequestRepository;
import io.quarkus.hibernate.orm.panache.PanacheQuery;
import io.quarkus.logging.Log;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.PersistenceException;
import jakarta.transaction.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.Period;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Online insurance quote (add-respaldo-aliados, design D14), the main path for insurance; the contact request of D13
 * stays only as the fallback. The client quotes from the listing, the reports or «Mi Garaje», sees the options of
 * several insurers and chooses one; the broker (GSI, registered with SUGESE) advises and formalizes, and the insurer
 * issues the policy. A quote is never a policy: the policy only shows in force through the contract rule of D13.
 */
@ApplicationScoped
public class InsuranceQuoteService {

    static final ZoneId ZONE = ZoneId.of("America/Costa_Rica");
    static final int CODE_ATTEMPTS = 8;
    static final int MINE_LIMIT = 50;
    static final String DATA_SENT = "Vehículo, tomador (nombre, identificación, fecha de nacimiento, provincia,"
            + " teléfono y correo), coberturas y deducible";

    @Inject
    InsuranceQuoteRepository quotes;

    @Inject
    InsuranceQuoteOptionRepository options;

    @Inject
    InsuranceQuoteAdapters adapters;

    @Inject
    CoverageSettings settings;

    @Inject
    CoverageCatalogService catalog;

    @Inject
    VehicleResolver vehicles;

    @Inject
    ListingSalePort listingSalePort;

    @Inject
    UserContactPort userContactPort;

    @Inject
    CoverageTimeline timeline;

    @Inject
    CoverageEventRepository eventRepository;

    @Inject
    PartnerRequestService requestService;

    @Inject
    PartnerRequestRepository requests;

    @Inject
    OmniaBrainEventsPort omniaBrain;

    // ---------- Client ----------

    public InsuranceQuoteViews.QuoteSettings publicSettings() {
        Optional<InsuranceQuotePort> active = adapters.active();
        return new InsuranceQuoteViews.QuoteSettings(active.isPresent(),
                active.map(port -> port.kind().name().toLowerCase(Locale.ROOT)).orElse("off"),
                settings.quoteConsentVersion(), settings.quotePlatformName(), settings.brokerName(),
                settings.brokerLicense().orElse(null));
    }

    /** What the portal can prefill: the car from the origin and the contact data of the profile. */
    @Transactional
    public InsuranceQuoteViews.Prefill prefill(UUID clientId, RequestOrigin origin, UUID listingId,
                                               UUID verificationOrderId, String reportToken, UUID inspectionId) {
        Instant now = Instant.now();
        Optional<VehicleResolver.Resolved> resolved = origin == null ? Optional.empty()
                : resolve(clientId, origin, listingId, verificationOrderId, reportToken, inspectionId, null, now);
        InsuranceQuoteViews.VehicleView vehicle = resolved.map(found -> {
            VehicleInfo info = found.vehicle();
            Optional<ListingSaleSnapshot> sale = found.listingId() == null ? Optional.empty()
                    : listingSalePort.findSale(found.listingId());
            // «Precio a consultar»: only the seller gets the hidden price prefilled.
            BigDecimal value = sale.map(snapshot -> snapshot.sellerId().equals(clientId) ? snapshot.price()
                            : snapshot.publicPrice())
                    .filter(price -> price != null && price.signum() > 0)
                    .orElse(null);
            String currency = sale.map(ListingSaleSnapshot::currency).filter(code -> "CRC".equals(code)
                    || "USD".equals(code)).orElse(null);
            return new InsuranceQuoteViews.VehicleView(info.plate(), info.brand(), info.model(), info.year(),
                    vehicleType(found.category()), null, value, currency);
        }).orElse(null);
        UserContactSnapshot contact = userContactPort.findContact(clientId).orElse(null);
        InsuranceQuoteViews.HolderView holder = contact == null ? null
                : new InsuranceQuoteViews.HolderView(contact.fullName(), null, null, null, contact.phone(),
                contact.email());
        return new InsuranceQuoteViews.Prefill(origin, vehicle, holder, resolved.map(VehicleResolver.Resolved::key)
                .orElse(null));
    }

    @Transactional
    public InsuranceQuoteViews.QuoteView create(UUID clientId, InsuranceQuoteRequests.CreateQuote request) {
        InsuranceQuotePort port = adapters.active().orElseThrow(() -> new BusinessRuleException(
                CoverageErrorCodes.COVERAGE_QUOTE_NOT_AVAILABLE, "The online insurance quote is not available"));
        requireConsent(request.consentAccepted(), request.consentVersion());
        Instant now = Instant.now();
        LocalDate today = LocalDate.ofInstant(now, ZONE);
        InsuranceQuoteRequests.QuoteVehicle typed = request.vehicle();
        InsuranceQuoteRequests.QuoteHolder holderData = request.holder();
        String idNumber = holderData.idType().normalize(holderData.idNumber());
        if (idNumber == null) {
            throw new InvalidRequestException(CoverageErrorCodes.COVERAGE_HOLDER_ID_INVALID,
                    "The identification does not match its type");
        }
        if (Period.between(holderData.birthDate(), today).getYears() < 18) {
            throw new BusinessRuleException(CoverageErrorCodes.COVERAGE_HOLDER_UNDERAGE,
                    "The policyholder must be of age");
        }
        if (typed.year() > today.getYear() + 1) {
            throw new InvalidRequestException(CoverageErrorCodes.COVERAGE_INVALID_DATA, "Invalid vehicle year");
        }
        String plate = typed.plate().strip().toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9-]", "");
        if (plate.replace("-", "").isEmpty()) {
            throw new InvalidRequestException(CoverageErrorCodes.COVERAGE_INVALID_DATA, "Invalid plate");
        }
        VehicleResolver.Resolved resolved = resolve(clientId, request.origin(), request.listingId(),
                request.verificationOrderId(), request.reportToken(), request.inspectionId(), typed, now)
                .orElseThrow(() -> new BusinessRuleException(CoverageErrorCodes.COVERAGE_VEHICLE_REQUIRED,
                        "The car of the quote was not found"));
        quotes.findQuoting(clientId, resolved.key()).ifPresent(existing -> {
            throw inProgress(existing.getCode());
        });

        InsuranceQuote quote;
        try {
            quote = InsuranceQuote.create(newCode(), clientId, port.kind(),
                    new InsuranceQuote.Source(request.origin(), resolved.listingId(), resolved.verificationOrderId(),
                            resolved.key()),
                    new InsuranceQuote.Vehicle(plate, typed.brand().strip(), typed.model().strip(), typed.year(),
                            typed.type(), typed.use(), typed.insuredValue(), typed.currency()),
                    new InsuranceQuote.Holder(holderData.name().strip(), holderData.idType(), idNumber,
                            holderData.birthDate(), holderData.province(), holderData.phone().strip(),
                            holderData.email().strip().toLowerCase(Locale.ROOT)),
                    EnumSet.copyOf(request.coverages()), request.deductible(), request.consentVersion(), now);
        } catch (IllegalArgumentException exception) {
            throw new InvalidRequestException(CoverageErrorCodes.COVERAGE_INVALID_DATA, exception.getMessage());
        }
        quotes.persist(quote);
        try {
            quotes.flush();
        } catch (PersistenceException exception) {
            if (UniqueViolations.isUniqueViolation(exception)) {
                throw inProgress(quotes.findQuoting(clientId, resolved.key()).map(InsuranceQuote::getCode)
                        .orElse(null));
            }
            throw exception;
        }
        timeline.status(CoverageEvent.Subject.QUOTE, quote.getId(), null, quote.getStatus(),
                "Consentimiento " + quote.getConsentVersion() + " · origen " + request.origin().name()
                        + " · cotizador " + port.kind().name(), now);
        recordDataSent(quote, port.kind(), now);

        InsurancePortCall call = submit(port, quote, now);
        if (call.failure() != null) {
            fail(quote, call.failure(), now);
        } else if (call.submission().immediate()) {
            applyOptions(quote, call.submission().options(), call.submission().reference(), now);
        } else if (call.submission().reference() != null) {
            quote.externalReference(call.submission().reference());
        }
        Log.infov("coverage.quote.created quote={0} code={1} adapter={2} status={3} origin={4}", quote.getId(),
                quote.getCode(), port.kind(), quote.getStatus(), request.origin());
        return view(quote);
    }

    private record InsurancePortCall(InsuranceQuotePort.Submission submission, String failure) {
    }

    private static InsurancePortCall submit(InsuranceQuotePort port, InsuranceQuote quote, Instant now) {
        try {
            return new InsurancePortCall(port.submit(quote, now), null);
        } catch (RuntimeException exception) {
            Log.warnv("coverage.quote.adapter.error quote={0} adapter={1} error={2}", quote.getId(), port.kind(),
                    exception.getClass().getSimpleName());
            return new InsurancePortCall(null, "El cotizador no respondió. Puede pedir que le contacten.");
        }
    }

    /** Ley 8968: what leaves Motoria and to whom. The demo simulator sends nothing out. */
    private void recordDataSent(InsuranceQuote quote, InsuranceQuoteAdapterKind kind, Instant now) {
        switch (kind) {
            case BROKERNEXUS -> timeline.dataSent(CoverageEvent.Subject.QUOTE, quote.getId(),
                    settings.quotePlatformName() + " y " + settings.brokerName(), DATA_SENT, now);
            case MANUAL -> timeline.dataSent(CoverageEvent.Subject.QUOTE, quote.getId(), settings.brokerName(),
                    DATA_SENT, now);
            case SIMULATOR -> timeline.note(CoverageEvent.Subject.QUOTE, quote.getId(), CoverageEvent.Kind.NOTE,
                    "Simulador del demo: ningún dato sale de Motoria", now);
        }
    }

    @Transactional
    public List<InsuranceQuoteViews.QuoteView> mine(UUID clientId) {
        return views(quotes.mine(clientId, MINE_LIMIT));
    }

    @Transactional
    public InsuranceQuoteViews.QuoteView mine(UUID clientId, UUID quoteId) {
        return view(owned(clientId, quoteId, false));
    }

    /**
     * «Elegir esta opción»: QUOTED → CHOSEN. Opens (or reuses) the insurance request (MOT-XXXXX) the broker formalizes
     * and reports {@code insurance.quote.chosen} through OmniaBrain's outbox.
     */
    @Transactional
    public InsuranceQuoteViews.QuoteView choose(UUID clientId, UUID quoteId, UUID optionId) {
        InsuranceQuote quote = owned(clientId, quoteId, true);
        Instant now = Instant.now();
        if (quote.getStatus() == InsuranceQuoteStatus.EXPIRED
                || (quote.getStatus() == InsuranceQuoteStatus.QUOTED && quote.isDue(now, settings.quoteQuotingTimeout()))) {
            throw new BusinessRuleException(CoverageErrorCodes.COVERAGE_QUOTE_EXPIRED, "The quote is no longer valid");
        }
        if (quote.getStatus() != InsuranceQuoteStatus.QUOTED) {
            throw new InvalidStateException(CoverageErrorCodes.COVERAGE_INVALID_STATE,
                    "Only a quote with options can be chosen");
        }
        InsuranceQuoteOption option = options.findByIdOptional(optionId)
                .filter(found -> found.getQuoteId().equals(quote.getId()))
                .orElseThrow(() -> new NotFoundException(CoverageErrorCodes.COVERAGE_QUOTE_OPTION_NOT_FOUND,
                        "Option not found"));
        if (!option.isValidAt(now)) {
            throw new BusinessRuleException(CoverageErrorCodes.COVERAGE_QUOTE_EXPIRED, "The option is no longer valid");
        }
        quote.choose(option, now);
        timeline.status(CoverageEvent.Subject.QUOTE, quote.getId(), InsuranceQuoteStatus.QUOTED, quote.getStatus(),
                "Opción elegida: " + option.getInsurerName() + " · " + option.getAnnualPremium().toPlainString() + " "
                        + option.getCurrency() + " al año", now);
        String requestCode = formalize(quote, option, now).map(PartnerRequest::getCode).orElse(null);
        omniaBrain.reportInsuranceQuoteChosen(new OmniaBrainEventsPort.InsuranceQuoteChoice(quote.getId(),
                quote.getCode(), quote.getExternalReference(), quote.getAdapter().name(), settings.brokerName(),
                option.getInsurerName(), option.getExternalOptionId(), option.getAnnualPremium(),
                option.getMonthlyPremium(), option.getCurrency(), requestCode, now));
        Log.infov("coverage.quote.chosen quote={0} option={1} request={2}", quote.getId(), option.getId(), requestCode);
        return view(quote);
    }

    /**
     * The broker formalizes through the insurance request of D13 (MOT-XXXXX): it reuses the client's open request for
     * the same car, or opens one with the quote's consent. The policy then follows the contract rule (number, verified
     * dates and document). Without a configured broker the choice stays recorded for the backoffice.
     */
    private Optional<PartnerRequest> formalize(InsuranceQuote quote, InsuranceQuoteOption option, Instant now) {
        Optional<Partner> broker = catalog.brokerPartner();
        if (broker.isEmpty()) {
            Log.warnv("coverage.quote.chosen.no-broker quote={0}", quote.getId());
            return Optional.empty();
        }
        VehicleResolver.Resolved vehicle = requestVehicle(quote, now);
        PartnerRequest request = requests.findBlocking(quote.getClientId(), vehicle.key(), CoverageProduct.INSURANCE)
                .orElseGet(() -> requestService.open(quote.getClientId(), CoverageProduct.INSURANCE, broker.get(),
                        vehicle, quote.getConsentVersion(), RequestSource.BUYER, quote.getOrigin(), null, now));
        quote.linkRequest(request.getId());
        timeline.dataSent(CoverageEvent.Subject.REQUEST, request.getId(), settings.brokerName(),
                "Cotización " + quote.getCode() + " · opción elegida: " + option.getInsurerName(), now);
        return Optional.of(request);
    }

    private VehicleResolver.Resolved requestVehicle(InsuranceQuote quote, Instant now) {
        RuleEvent contact = quote.getListingId() == null ? RuleEvent.BASIC_CONTACT
                : vehicles.fromListing(quote.getListingId(), now).map(VehicleResolver.Resolved::contact)
                .orElse(RuleEvent.BASIC_CONTACT);
        VehicleInfo info = new VehicleInfo(quote.getVehiclePlate(), null, quote.getVehicleBrand(),
                quote.getVehicleModel(), quote.getVehicleYear(), null, now);
        return new VehicleResolver.Resolved(quote.getVehicleKey(), info, quote.getListingId(), null,
                quote.getVerificationOrderId(), null, contact);
    }

    // ---------- Answers: Broker Nexus webhook and backoffice ----------

    /**
     * The options arrived (Broker Nexus' webhook or the backoffice): QUOTING → QUOTED.
     *
     * @throws java.util.NoSuchElementException when the quote does not exist
     * @throws IllegalStateException when it is no longer waiting for options
     * @throws IllegalArgumentException when an option is not valid
     */
    @Transactional(Transactional.TxType.MANDATORY)
    public void quoteReady(String code, String reference, List<InsuranceQuoteOption.Data> data) {
        InsuranceQuote quote = quotes.findByCodeForUpdate(code).orElseThrow(() ->
                new java.util.NoSuchElementException("Unknown quote " + code));
        if (quote.getStatus() != InsuranceQuoteStatus.QUOTING) {
            throw new IllegalStateException("The quote is not waiting for options");
        }
        applyOptions(quote, data, reference, Instant.now());
    }

    @Transactional(Transactional.TxType.MANDATORY)
    public void quoteFailed(String code, String reason) {
        InsuranceQuote quote = quotes.findByCodeForUpdate(code).orElseThrow(() ->
                new java.util.NoSuchElementException("Unknown quote " + code));
        if (quote.getStatus() != InsuranceQuoteStatus.QUOTING) {
            throw new IllegalStateException("The quote is not waiting for options");
        }
        fail(quote, reason, Instant.now());
    }

    private void applyOptions(InsuranceQuote quote, List<InsuranceQuoteOption.Data> data, String reference,
                              Instant now) {
        List<InsuranceQuoteOption> created = new ArrayList<>();
        int position = 0;
        for (InsuranceQuoteOption.Data item : data) {
            created.add(InsuranceQuoteOption.create(quote.getId(), position++, item));
        }
        created.forEach(options::persist);
        InsuranceQuoteStatus from = quote.getStatus();
        quote.quoted(created, reference, now);
        timeline.status(CoverageEvent.Subject.QUOTE, quote.getId(), from, quote.getStatus(),
                created.size() + (created.size() == 1 ? " opción" : " opciones"), now);
    }

    private void fail(InsuranceQuote quote, String reason, Instant now) {
        InsuranceQuoteStatus from = quote.getStatus();
        quote.fail(reason, now);
        timeline.status(CoverageEvent.Subject.QUOTE, quote.getId(), from, quote.getStatus(), quote.getFailureReason(),
                now);
    }

    /** Options lapsed, or nobody answered within the timeout: EXPIRED, with the personal data reduced. */
    @Transactional
    public int expireDue(Instant now, int batch) {
        List<InsuranceQuote> due = quotes.due(now, now.minus(settings.quoteQuotingTimeout()), Math.max(1, batch));
        for (InsuranceQuote quote : due) {
            InsuranceQuoteStatus from = quote.getStatus();
            quote.expire(now);
            timeline.status(CoverageEvent.Subject.QUOTE, quote.getId(), from, quote.getStatus(),
                    from == InsuranceQuoteStatus.QUOTING ? "Sin respuesta del cotizador a tiempo"
                            : "Venció la vigencia de las opciones", now);
        }
        return due.size();
    }

    // ---------- Backoffice ----------

    @Transactional
    public PageResponse<InsuranceQuoteViews.QuoteView> tray(InsuranceQuoteStatus status, int page, int size) {
        int safeSize = Math.min(Math.max(size, 1), 100);
        int safePage = Math.max(page, 0);
        PanacheQuery<InsuranceQuote> query = quotes.tray(status).page(safePage, safeSize);
        return new PageResponse<>(views(query.list()), safePage, safeSize, query.count());
    }

    @Transactional
    public InsuranceQuoteViews.BackofficeQuote detail(UUID quoteId) {
        return backoffice(find(quoteId, false));
    }

    /** Manual adapter: the operator loads the options the broker sent (only while QUOTING). */
    @Transactional
    public InsuranceQuoteViews.BackofficeQuote loadOptions(UUID quoteId, InsuranceQuoteRequests.LoadOptions request) {
        InsuranceQuote quote = find(quoteId, true);
        if (quote.getStatus() != InsuranceQuoteStatus.QUOTING) {
            throw new InvalidStateException(CoverageErrorCodes.COVERAGE_INVALID_STATE,
                    "The quote is not waiting for options");
        }
        Instant now = Instant.now();
        List<InsuranceQuoteOption.Data> data = new ArrayList<>();
        for (InsuranceQuoteRequests.OptionInput input : request.options()) {
            Instant validUntil = input.validUntil().atTime(LocalTime.of(23, 59, 59)).atZone(ZONE).toInstant();
            if (!validUntil.isAfter(now)) {
                throw new InvalidRequestException(CoverageErrorCodes.COVERAGE_INVALID_DATA,
                        "The option is already past its validity");
            }
            data.add(new InsuranceQuoteOption.Data(input.insurer(), input.product(), input.annualPremium(),
                    input.monthlyPremium(), input.currency(), EnumSet.copyOf(input.coverages()), input.deductible(),
                    input.conditions(), validUntil, null));
        }
        try {
            applyOptions(quote, data, request.externalReference(), now);
        } catch (IllegalArgumentException exception) {
            throw new InvalidRequestException(CoverageErrorCodes.COVERAGE_INVALID_DATA, exception.getMessage());
        }
        return backoffice(quote);
    }

    @Transactional
    public InsuranceQuoteViews.BackofficeQuote markFailed(UUID quoteId, InsuranceQuoteRequests.FailQuote request) {
        InsuranceQuote quote = find(quoteId, true);
        if (quote.getStatus() != InsuranceQuoteStatus.QUOTING) {
            throw new InvalidStateException(CoverageErrorCodes.COVERAGE_INVALID_STATE,
                    "Only a quote waiting for options can fail");
        }
        fail(quote, request.reason(), Instant.now());
        return backoffice(quote);
    }

    /** Tray counts and the funnel of the online quote (reconciliation): quotes, with options, chosen and policies. */
    @Transactional
    public InsuranceQuoteViews.QuoteCounts counts() {
        Map<InsuranceQuoteStatus, Long> byStatus = quotes.countByStatus();
        long total = byStatus.values().stream().mapToLong(Long::longValue).sum();
        long chosen = byStatus.getOrDefault(InsuranceQuoteStatus.CHOSEN, 0L);
        long quoted = byStatus.getOrDefault(InsuranceQuoteStatus.QUOTED, 0L) + chosen;
        return new InsuranceQuoteViews.QuoteCounts(byStatus,
                new InsuranceQuoteViews.QuoteFunnel(total, quoted, chosen, quotes.countWithPolicy()));
    }

    // ---------- helpers ----------

    void requireConsent(boolean accepted, String version) {
        if (!accepted || !settings.quoteConsentVersion().equals(version)) {
            throw new BusinessRuleException(CoverageErrorCodes.COVERAGE_CONSENT_REQUIRED,
                    "The consent to send the quote data to the quoting platform and the broker is required",
                    List.of(settings.quoteConsentVersion()));
        }
    }

    private Optional<VehicleResolver.Resolved> resolve(UUID clientId, RequestOrigin origin, UUID listingId,
                                                       UUID verificationOrderId, String reportToken,
                                                       UUID inspectionId, InsuranceQuoteRequests.QuoteVehicle typed,
                                                       Instant now) {
        return switch (origin) {
            case LISTING -> listingId == null ? Optional.empty() : vehicles.fromListing(listingId, now);
            case VERIFICATION_REPORT -> verificationOrderId == null ? Optional.empty()
                    : vehicles.fromReport(verificationOrderId, clientId, now);
            case SHARED_REPORT -> vehicles.fromSharedReport(reportToken, now);
            case CERTIFICATION_REPORT -> inspectionId == null ? Optional.empty()
                    : vehicles.fromCertificationReport(inspectionId, now);
            case MI_GARAJE -> {
                if (listingId != null) {
                    yield vehicles.fromListing(listingId, now);
                }
                if (verificationOrderId != null) {
                    yield vehicles.fromReport(verificationOrderId, clientId, now);
                }
                yield typed == null ? Optional.empty()
                        : vehicles.manual(typed.plate(), typed.brand(), typed.model(), typed.year(), now);
            }
        };
    }

    static InsuredVehicleType vehicleType(String category) {
        if (category == null) {
            return null;
        }
        return switch (category) {
            case "MOTORCYCLE" -> InsuredVehicleType.MOTORCYCLE;
            case "RV" -> InsuredVehicleType.MOTORHOME;
            default -> InsuredVehicleType.CAR;
        };
    }

    private InsuranceQuote owned(UUID clientId, UUID quoteId, boolean lock) {
        InsuranceQuote quote = find(quoteId, lock);
        if (!quote.belongsTo(clientId)) {
            throw new NotFoundException(CoverageErrorCodes.COVERAGE_QUOTE_NOT_FOUND, "Quote not found");
        }
        return quote;
    }

    private InsuranceQuote find(UUID quoteId, boolean lock) {
        Optional<InsuranceQuote> quote = lock ? quotes.findForUpdate(quoteId) : quotes.findByIdOptional(quoteId);
        return quote.orElseThrow(() -> new NotFoundException(CoverageErrorCodes.COVERAGE_QUOTE_NOT_FOUND,
                "Quote not found"));
    }

    private static BusinessRuleException inProgress(String code) {
        return new BusinessRuleException(CoverageErrorCodes.COVERAGE_QUOTE_IN_PROGRESS,
                "A quote for this car is still waiting for its options", code == null ? List.of() : List.of(code));
    }

    private String newCode() {
        for (int attempt = 0; attempt < CODE_ATTEMPTS; attempt++) {
            String code = CoverageCodes.nextQuote();
            if (quotes.findByCode(code).isEmpty()) {
                return code;
            }
        }
        throw new IllegalStateException("Could not find a free quote code");
    }

    private InsuranceQuoteViews.BackofficeQuote backoffice(InsuranceQuote quote) {
        List<CoverageViews.TimelineEntry> entries = eventRepository.forSubject(quote.getId()).stream()
                .map(CoverageViewMapper::entry).toList();
        return new InsuranceQuoteViews.BackofficeQuote(view(quote), quote.getClientId(),
                quote.getAdapter().name().toLowerCase(Locale.ROOT), quote.getExternalReference(),
                quote.getConsentVersion(), quote.getConsentedAt(), quote.getDataReducedAt(), entries);
    }

    InsuranceQuoteViews.QuoteView view(InsuranceQuote quote) {
        return views(List.of(quote)).get(0);
    }

    private List<InsuranceQuoteViews.QuoteView> views(List<InsuranceQuote> list) {
        if (list.isEmpty()) {
            return List.of();
        }
        Map<UUID, List<InsuranceQuoteOption>> byQuote = options.forQuotes(list.stream().map(InsuranceQuote::getId)
                .toList()).stream().collect(Collectors.groupingBy(InsuranceQuoteOption::getQuoteId));
        List<PartnerRequest> linked = list.stream().map(InsuranceQuote::getPartnerRequestId)
                .filter(java.util.Objects::nonNull).distinct()
                .map(id -> requests.findByIdOptional(id).orElse(null)).filter(java.util.Objects::nonNull).toList();
        Map<UUID, CoverageViews.RequestView> requestViews = linked.isEmpty() ? Map.of()
                : requestService.views(linked).stream()
                .collect(Collectors.toMap(CoverageViews.RequestView::id, Function.identity()));
        Instant now = Instant.now();
        return list.stream().map(quote -> toView(quote, byQuote.getOrDefault(quote.getId(), List.of()),
                quote.getPartnerRequestId() == null ? null : requestViews.get(quote.getPartnerRequestId()), now))
                .toList();
    }

    private InsuranceQuoteViews.QuoteView toView(InsuranceQuote quote, List<InsuranceQuoteOption> optionList,
                                                 CoverageViews.RequestView request, Instant now) {
        boolean open = quote.getStatus() == InsuranceQuoteStatus.QUOTED;
        List<InsuranceQuoteViews.OptionView> optionViews = optionList.stream()
                .map(option -> new InsuranceQuoteViews.OptionView(option.getId(), option.getInsurerName(),
                        option.getProductName(), option.getAnnualPremium(), option.getMonthlyPremium(),
                        option.getCurrency(), sorted(option.getCoverages()), option.getDeductible(),
                        option.getConditions(), option.getValidUntil(), open && option.isValidAt(now),
                        option.getId().equals(quote.getChosenOptionId())))
                .toList();
        InsuranceQuoteViews.Formalization formalization = request == null ? null
                : new InsuranceQuoteViews.Formalization(request.id(), request.code(), request.status(),
                request.covered());
        return new InsuranceQuoteViews.QuoteView(quote.getId(), quote.getCode(), quote.getStatus(), quote.getOrigin(),
                quote.getListingId(),
                new InsuranceQuoteViews.VehicleView(quote.getVehiclePlate(), quote.getVehicleBrand(),
                        quote.getVehicleModel(), quote.getVehicleYear(), quote.getVehicleType(), quote.getVehicleUse(),
                        quote.getInsuredValue(), quote.getCurrency()),
                new InsuranceQuoteViews.HolderView(quote.getHolderName(), quote.getHolderIdType(),
                        quote.maskedHolderId(), quote.getHolderProvince(), quote.getHolderPhone(),
                        quote.getHolderEmail()),
                sorted(quote.getCoverages()), quote.getDeductiblePreference(), quote.getRequestedAt(),
                quote.getQuotedAt(), quote.getValidUntil(), optionViews, quote.getChosenOptionId(),
                quote.getChosenAt(), quote.getFailureReason(), formalization, settings.brokerName(),
                settings.brokerLicense().orElse(null), settings.quotePlatformName());
    }

    private static List<InsuranceCoverage> sorted(Set<InsuranceCoverage> coverages) {
        return coverages.stream().sorted().toList();
    }
}
