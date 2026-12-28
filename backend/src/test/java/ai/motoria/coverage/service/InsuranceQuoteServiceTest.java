package ai.motoria.coverage.service;

import ai.motoria.common.exception.BusinessRuleException;
import ai.motoria.common.exception.InvalidRequestException;
import ai.motoria.common.exception.NotFoundException;
import ai.motoria.common.port.ListingSalePort;
import ai.motoria.common.port.OmniaBrainEventsPort;
import ai.motoria.common.port.UserContactPort;
import ai.motoria.common.port.UserContactSnapshot;
import ai.motoria.coverage.domain.AttributionKind;
import ai.motoria.coverage.domain.CostaRicaProvince;
import ai.motoria.coverage.domain.CoverageEvent;
import ai.motoria.coverage.domain.CoverageProduct;
import ai.motoria.coverage.domain.DeductiblePreference;
import ai.motoria.coverage.domain.HolderIdType;
import ai.motoria.coverage.domain.InsuranceCoverage;
import ai.motoria.coverage.domain.InsuranceQuote;
import ai.motoria.coverage.domain.InsuranceQuoteOption;
import ai.motoria.coverage.domain.InsuranceQuoteStatus;
import ai.motoria.coverage.domain.InsuredVehicleType;
import ai.motoria.coverage.domain.Partner;
import ai.motoria.coverage.domain.PartnerRequest;
import ai.motoria.coverage.domain.PartnerType;
import ai.motoria.coverage.domain.RequestOrigin;
import ai.motoria.coverage.domain.RuleEvent;
import ai.motoria.coverage.domain.VehicleInfo;
import ai.motoria.coverage.domain.VehicleUse;
import ai.motoria.coverage.dto.InsuranceQuoteRequests;
import ai.motoria.coverage.dto.InsuranceQuoteViews;
import ai.motoria.coverage.exception.CoverageErrorCodes;
import ai.motoria.coverage.integration.ManualPartnerAdapter;
import ai.motoria.coverage.integration.QuoteAdaptersFixture;
import ai.motoria.coverage.repository.AgreementRepository;
import ai.motoria.coverage.repository.AttributionEventRepository;
import ai.motoria.coverage.repository.ContractRepository;
import ai.motoria.coverage.repository.CoverageEventRepository;
import ai.motoria.coverage.repository.InsuranceQuoteOptionRepository;
import ai.motoria.coverage.repository.InsuranceQuoteRepository;
import ai.motoria.coverage.repository.OfferRepository;
import ai.motoria.coverage.repository.PartnerRepository;
import ai.motoria.coverage.repository.PartnerRequestRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * add-respaldo-aliados D14: the online quote. Consent with its version, the simulator answers at once, the manual and
 * Broker Nexus adapters leave it QUOTING, choosing opens the request GSI formalizes and reports the choice through the
 * outbox, options lapse, and the identification is always masked.
 */
class InsuranceQuoteServiceTest {

    private final InsuranceQuoteRepository quotes = mock(InsuranceQuoteRepository.class);
    private final InsuranceQuoteOptionRepository options = mock(InsuranceQuoteOptionRepository.class);
    private final PartnerRequestRepository requests = mock(PartnerRequestRepository.class);
    private final PartnerRepository partners = mock(PartnerRepository.class);
    private final AgreementRepository agreements = mock(AgreementRepository.class);
    private final CoverageEventRepository events = mock(CoverageEventRepository.class);
    private final AttributionEventRepository attributionEvents = mock(AttributionEventRepository.class);
    private final VehicleResolver vehicles = mock(VehicleResolver.class);
    private final UserContactPort contacts = mock(UserContactPort.class);
    private final OmniaBrainEventsPort omniaBrain = mock(OmniaBrainEventsPort.class);
    private final ListingSalePort listingSale = mock(ListingSalePort.class);
    private final UUID client = UUID.randomUUID();
    private final UUID listing = UUID.randomUUID();
    private final Map<UUID, InsuranceQuote> savedQuotes = new HashMap<>();
    private final List<InsuranceQuoteOption> savedOptions = new ArrayList<>();
    private final Map<UUID, PartnerRequest> savedRequests = new HashMap<>();
    private InsuranceQuoteService service;
    private CoverageSettings settings;
    private Partner broker;

    @BeforeEach
    void setUp() {
        settings = CoverageSettingsFixture.quotes("simulator");

        PartnerRequestService requestService = new PartnerRequestService();
        requestService.requests = requests;
        requestService.partners = partners;
        requestService.agreements = agreements;
        requestService.offers = mock(OfferRepository.class);
        requestService.contracts = mock(ContractRepository.class);
        requestService.eventRepository = events;
        requestService.attributionEvents = attributionEvents;
        requestService.vehicles = vehicles;
        requestService.notifier = mock(CoverageNotifier.class);
        requestService.userContactPort = contacts;
        requestService.financingMirror = mock(FinancingMirror.class);
        requestService.settings = settings;
        ManualPartnerAdapter adapter = new ManualPartnerAdapter();
        requestService.insurancePort = adapter;
        requestService.warrantyPort = adapter;
        CoverageTimeline timeline = new CoverageTimeline();
        timeline.repository = events;
        requestService.timeline = timeline;
        AttributionService attribution = new AttributionService();
        attribution.events = attributionEvents;
        attribution.agreements = agreements;
        attribution.requests = requests;
        attribution.omniaBrain = omniaBrain;
        attribution.settings = settings;
        requestService.attribution = attribution;

        CoverageCatalogService catalog = new CoverageCatalogService();
        catalog.settings = settings;
        catalog.partners = partners;
        catalog.agreements = agreements;

        service = new InsuranceQuoteService();
        service.quotes = quotes;
        service.options = options;
        service.adapters = QuoteAdaptersFixture.adapters(settings, omniaBrain);
        service.settings = settings;
        service.catalog = catalog;
        service.vehicles = vehicles;
        service.listingSalePort = listingSale;
        service.userContactPort = contacts;
        service.timeline = timeline;
        service.eventRepository = events;
        service.requestService = requestService;
        service.requests = requests;
        service.omniaBrain = omniaBrain;

        broker = Partner.create("Corredora Demo (ficticia)", PartnerType.INSURANCE_BROKER);
        broker.license("SC-DEMO-00");
        broker.markDemo(true);
        when(partners.activeOfType(PartnerType.INSURANCE_BROKER)).thenReturn(List.of(broker));
        when(partners.list(any(String.class), any(Object[].class))).thenReturn(List.of(broker));
        when(contacts.findContact(client)).thenReturn(Optional.of(new UserContactSnapshot(client, "Ana Mora",
                "+50688887777", "ana@demo.cr")));
        when(vehicles.fromListing(eq(listing), any())).thenReturn(Optional.of(new VehicleResolver.Resolved("P:BKL482",
                new VehicleInfo("BKL482", null, "Toyota", "Corolla", 2019, 80000, Instant.now()), listing, null, null,
                null, RuleEvent.QUALIFIED_CONTACT, "CAR")));
        when(requests.findBlocking(any(), any(), any())).thenReturn(Optional.empty());
        when(requests.findByCode(any())).thenReturn(Optional.empty());
        when(attributionEvents.find(any(UUID.class), any(AttributionKind.class))).thenReturn(Optional.empty());

        doAnswer(call -> {
            InsuranceQuote quote = call.getArgument(0);
            savedQuotes.put(quote.getId(), quote);
            return null;
        }).when(quotes).persist(any(InsuranceQuote.class));
        when(quotes.findForUpdate(any())).thenAnswer(call -> Optional.ofNullable(savedQuotes.get(call.getArgument(0))));
        when(quotes.findByIdOptional(any())).thenAnswer(call -> Optional.ofNullable(savedQuotes.get(call.getArgument(0))));
        when(quotes.findByCodeForUpdate(any())).thenAnswer(call -> savedQuotes.values().stream()
                .filter(quote -> quote.getCode().equals(call.getArgument(0))).findFirst());
        when(quotes.findQuoting(any(), any())).thenAnswer(call -> savedQuotes.values().stream()
                .filter(quote -> quote.getStatus() == InsuranceQuoteStatus.QUOTING
                        && quote.getClientId().equals(call.getArgument(0))
                        && quote.getVehicleKey().equals(call.getArgument(1))).findFirst());
        when(quotes.findByCode(any())).thenReturn(Optional.empty());
        doAnswer(call -> {
            savedOptions.add(call.getArgument(0));
            return null;
        }).when(options).persist(any(InsuranceQuoteOption.class));
        when(options.findByIdOptional(any())).thenAnswer(call -> savedOptions.stream()
                .filter(option -> option.getId().equals(call.getArgument(0))).findFirst());
        when(options.forQuotes(any())).thenAnswer(call -> {
            Collection<UUID> ids = call.getArgument(0);
            return savedOptions.stream().filter(option -> ids.contains(option.getQuoteId())).toList();
        });
        doAnswer(call -> {
            PartnerRequest request = call.getArgument(0);
            savedRequests.put(request.getId(), request);
            return null;
        }).when(requests).persist(any(PartnerRequest.class));
        when(requests.findByIdOptional(any())).thenAnswer(call ->
                Optional.ofNullable(savedRequests.get(call.getArgument(0))));
    }

    private InsuranceQuoteRequests.CreateQuote fromListing(boolean consent, String idNumber, LocalDate birth) {
        return new InsuranceQuoteRequests.CreateQuote(RequestOrigin.LISTING, listing, null, null, null,
                new InsuranceQuoteRequests.QuoteVehicle("bkl-482", "Toyota", "Corolla", 2019, InsuredVehicleType.CAR,
                        VehicleUse.PRIVATE, new BigDecimal("10000000"), "CRC"),
                new InsuranceQuoteRequests.QuoteHolder("Ana Mora", HolderIdType.CEDULA, idNumber, birth,
                        CostaRicaProvince.CARTAGO, "+50688887777", "Ana@Demo.cr"),
                EnumSet.allOf(InsuranceCoverage.class), DeductiblePreference.MEDIUM, consent, "2026-12-COT");
    }

    private InsuranceQuoteRequests.CreateQuote fromListing() {
        return fromListing(true, "1-0234-0567", LocalDate.of(1990, 5, 4));
    }

    @Test
    void theSimulatorAnswersAtOnceWithOptionsAndAMaskedIdentification() {
        InsuranceQuoteViews.QuoteView view = service.create(client, fromListing());

        assertEquals(InsuranceQuoteStatus.QUOTED, view.status());
        assertTrue(view.code().matches("^MOT-C-[23456789A-HJ-NP-Z]{5}$"));
        assertEquals(3, view.options().size());
        assertTrue(view.options().stream().allMatch(InsuranceQuoteViews.OptionView::valid));
        assertEquals(new BigDecimal("409900.00"), view.options().get(0).annualPremium());
        assertEquals("*****0567", view.holder().idMasked());
        assertEquals("BKL-482", view.vehicle().plate());
        assertEquals("ana@demo.cr", view.holder().email());
        assertEquals("Corredora Demo (ficticia)", view.advisorName());
        assertEquals("Broker Nexus", view.platformName());
        assertNotNull(view.validUntil());
        InsuranceQuote saved = savedQuotes.get(view.id());
        assertEquals("102340567", saved.getHolderIdNumber(), "kept whole only for the broker");
        assertEquals("2026-12-COT", saved.getConsentVersion());
        assertEquals("P:BKL482", saved.getVehicleKey());
        verify(omniaBrain, never()).requestInsuranceQuote(any());
        ArgumentCaptor<CoverageEvent> logged = ArgumentCaptor.forClass(CoverageEvent.class);
        verify(events, atLeastOnce()).persist(logged.capture());
        assertTrue(logged.getAllValues().stream().noneMatch(event -> event.getKind() == CoverageEvent.Kind.DATA_SENT),
                "the demo simulator sends nothing out");
    }

    @Test
    void withoutConsentNothingIsQuoted() {
        BusinessRuleException error = assertThrows(BusinessRuleException.class,
                () -> service.create(client, fromListing(false, "102340567", LocalDate.of(1990, 5, 4))));
        assertEquals(CoverageErrorCodes.COVERAGE_CONSENT_REQUIRED, error.getCode());
        assertEquals(List.of("2026-12-COT"), error.getDetails());
        verify(quotes, never()).persist(any(InsuranceQuote.class));
    }

    @Test
    void anOldConsentVersionIsNotEnough() {
        InsuranceQuoteRequests.CreateQuote request = fromListing();
        InsuranceQuoteRequests.CreateQuote old = new InsuranceQuoteRequests.CreateQuote(request.origin(),
                request.listingId(), null, null, null, request.vehicle(), request.holder(), request.coverages(),
                request.deductible(), true, "2026-12");
        assertEquals(CoverageErrorCodes.COVERAGE_CONSENT_REQUIRED,
                assertThrows(BusinessRuleException.class, () -> service.create(client, old)).getCode());
    }

    @Test
    void theHolderNeedsAValidIdentificationAndToBeOfAge() {
        assertEquals(CoverageErrorCodes.COVERAGE_HOLDER_ID_INVALID, assertThrows(InvalidRequestException.class,
                () -> service.create(client, fromListing(true, "12345", LocalDate.of(1990, 5, 4)))).getCode());
        assertEquals(CoverageErrorCodes.COVERAGE_HOLDER_UNDERAGE, assertThrows(BusinessRuleException.class,
                () -> service.create(client, fromListing(true, "102340567", LocalDate.now().minusYears(17))))
                .getCode());
    }

    @Test
    void offMeansOnlyTheContact() {
        settings.quoteAdapter = "off";
        assertFalse(service.publicSettings().available());
        assertEquals(CoverageErrorCodes.COVERAGE_QUOTE_NOT_AVAILABLE,
                assertThrows(BusinessRuleException.class, () -> service.create(client, fromListing())).getCode());
    }

    @Test
    void theManualAdapterLeavesTheQuoteWaitingForTheBackoffice() {
        settings.quoteAdapter = "manual";
        InsuranceQuoteViews.QuoteView view = service.create(client, fromListing());
        assertEquals(InsuranceQuoteStatus.QUOTING, view.status());
        assertTrue(view.options().isEmpty());

        BusinessRuleException again = assertThrows(BusinessRuleException.class,
                () -> service.create(client, fromListing()));
        assertEquals(CoverageErrorCodes.COVERAGE_QUOTE_IN_PROGRESS, again.getCode());
        assertEquals(List.of(view.code()), again.getDetails());

        InsuranceQuoteViews.BackofficeQuote loaded = service.loadOptions(view.id(),
                new InsuranceQuoteRequests.LoadOptions(List.of(new InsuranceQuoteRequests.OptionInput(
                        "Aseguradora Demo A (ficticia)", null, new BigDecimal("420000"), new BigDecimal("36750"), "CRC",
                        EnumSet.of(InsuranceCoverage.CIVIL_LIABILITY), "15 %", null,
                        LocalDate.now().plusDays(10))), "GSI-001"));
        assertEquals(InsuranceQuoteStatus.QUOTED, loaded.quote().status());
        assertEquals("GSI-001", loaded.externalReference());
        assertEquals(1, loaded.quote().options().size());
    }

    @Test
    void brokerNexusSendsTheQuoteThroughTheOutboxAndWaitsForTheWebhook() {
        settings.quoteAdapter = "brokernexus";
        when(omniaBrain.enabled()).thenReturn(true);
        InsuranceQuoteViews.QuoteView view = service.create(client, fromListing());

        assertEquals(InsuranceQuoteStatus.QUOTING, view.status());
        ArgumentCaptor<OmniaBrainEventsPort.InsuranceQuoteRequest> sent =
                ArgumentCaptor.forClass(OmniaBrainEventsPort.InsuranceQuoteRequest.class);
        verify(omniaBrain).requestInsuranceQuote(sent.capture());
        assertEquals(view.code(), sent.getValue().quoteCode());
        assertEquals("102340567", sent.getValue().holderIdNumber());
        assertEquals(4, sent.getValue().coverages().size());
        ArgumentCaptor<CoverageEvent> logged = ArgumentCaptor.forClass(CoverageEvent.class);
        verify(events, atLeastOnce()).persist(logged.capture());
        assertTrue(logged.getAllValues().stream().anyMatch(event -> event.getKind() == CoverageEvent.Kind.DATA_SENT
                && event.getRecipient().contains("Broker Nexus")), "Ley 8968: what left and to whom");

        service.quoteReady(view.code(), "BN-77", List.of(new InsuranceQuoteOption.Data("Aseguradora X", null,
                new BigDecimal("420000"), new BigDecimal("36750"), "CRC", EnumSet.of(InsuranceCoverage.THEFT), "10 %",
                null, Instant.now().plus(Duration.ofDays(10)), "BN-77-1")));
        assertEquals(InsuranceQuoteStatus.QUOTED, savedQuotes.get(view.id()).getStatus());
        assertEquals("BN-77", savedQuotes.get(view.id()).getExternalReference());
        assertThrows(IllegalStateException.class, () -> service.quoteReady(view.code(), null, List.of()));
        assertThrows(NoSuchElementException.class, () -> service.quoteReady("MOT-C-ZZZZZ", null, List.of()));
    }

    @Test
    void brokerNexusWithoutOmniaBrainIsNotOffered() {
        settings.quoteAdapter = "brokernexus";
        when(omniaBrain.enabled()).thenReturn(false);
        assertFalse(service.publicSettings().available());
    }

    @Test
    void aFailingAdapterLeavesTheQuoteFailedWithTheContactAsFallback() {
        settings.quoteAdapter = "brokernexus";
        when(omniaBrain.enabled()).thenReturn(true);
        doAnswer(call -> {
            throw new IllegalStateException("down");
        }).when(omniaBrain).requestInsuranceQuote(any());
        InsuranceQuoteViews.QuoteView view = service.create(client, fromListing());
        assertEquals(InsuranceQuoteStatus.FAILED, view.status());
        assertNotNull(view.failureReason());
        assertNull(savedQuotes.get(view.id()).getHolderBirthDate(), "minimum data once it cannot go on");
    }

    @Test
    void choosingAnOptionOpensTheRequestTheBrokerFormalizesAndReportsTheChoice() {
        InsuranceQuoteViews.QuoteView quoted = service.create(client, fromListing());
        UUID optionId = quoted.options().get(1).id();

        InsuranceQuoteViews.QuoteView chosen = service.choose(client, quoted.id(), optionId);

        assertEquals(InsuranceQuoteStatus.CHOSEN, chosen.status());
        assertEquals(optionId, chosen.chosenOptionId());
        assertTrue(chosen.options().get(1).chosen());
        assertNotNull(chosen.formalization());
        assertTrue(chosen.formalization().requestCode().matches("^MOT-[23456789A-HJ-NP-Z]{5}$"));
        assertFalse(chosen.formalization().policyInForce(), "a chosen quote is never a policy");
        ArgumentCaptor<PartnerRequest> request = ArgumentCaptor.forClass(PartnerRequest.class);
        verify(requests).persist(request.capture());
        assertEquals(CoverageProduct.INSURANCE, request.getValue().getProduct());
        assertEquals(broker.getId(), request.getValue().getPartnerId());
        assertEquals(RequestOrigin.LISTING, request.getValue().getOrigin());
        ArgumentCaptor<OmniaBrainEventsPort.InsuranceQuoteChoice> choice =
                ArgumentCaptor.forClass(OmniaBrainEventsPort.InsuranceQuoteChoice.class);
        verify(omniaBrain).reportInsuranceQuoteChosen(choice.capture());
        assertEquals("Aseguradora Demo B (ficticia)", choice.getValue().insurer());
        assertEquals(request.getValue().getCode(), choice.getValue().requestCode());

        assertThrows(ai.motoria.common.exception.InvalidStateException.class,
                () -> service.choose(client, quoted.id(), optionId));
    }

    @Test
    void anExistingContactRequestIsReusedForTheFormalization() {
        InsuranceQuoteViews.QuoteView quoted = service.create(client, fromListing());
        PartnerRequest existing = PartnerRequest.create("MOT-ABCDE", CoverageProduct.INSURANCE, client, broker.getId(),
                null, "P:BKL482", listing, null, null, new VehicleInfo("BKL482", null, "Toyota", "Corolla", 2019, null,
                        Instant.now()), "2026-12", Instant.now(), Duration.ofDays(30),
                ai.motoria.coverage.domain.RequestSource.BUYER);
        savedRequests.put(existing.getId(), existing);
        when(requests.findBlocking(client, "P:BKL482", CoverageProduct.INSURANCE)).thenReturn(Optional.of(existing));

        InsuranceQuoteViews.QuoteView chosen = service.choose(client, quoted.id(), quoted.options().get(0).id());
        assertEquals("MOT-ABCDE", chosen.formalization().requestCode());
        verify(requests, never()).persist(any(PartnerRequest.class));
    }

    @Test
    void anotherClientsQuoteIsNotFound() {
        InsuranceQuoteViews.QuoteView quoted = service.create(client, fromListing());
        assertEquals(CoverageErrorCodes.COVERAGE_QUOTE_NOT_FOUND, assertThrows(NotFoundException.class,
                () -> service.choose(UUID.randomUUID(), quoted.id(), quoted.options().get(0).id())).getCode());
        assertEquals(CoverageErrorCodes.COVERAGE_QUOTE_NOT_FOUND, assertThrows(NotFoundException.class,
                () -> service.mine(UUID.randomUUID(), quoted.id())).getCode());
    }

    @Test
    void lapsedOptionsCannotBeChosenAndExpire() {
        settings.quoteValidityDays = 1;
        InsuranceQuoteViews.QuoteView quoted = service.create(client, fromListing());
        InsuranceQuote quote = savedQuotes.get(quoted.id());
        Instant later = Instant.now().plus(Duration.ofDays(2));
        when(quotes.due(any(), any(), anyInt())).thenReturn(List.of(quote));

        assertEquals(1, service.expireDue(later, 10));
        assertEquals(InsuranceQuoteStatus.EXPIRED, quote.getStatus());
        assertEquals("*****0567", quote.getHolderIdNumber());
        assertEquals(CoverageErrorCodes.COVERAGE_QUOTE_EXPIRED, assertThrows(BusinessRuleException.class,
                () -> service.choose(client, quoted.id(), quoted.options().get(0).id())).getCode());
    }

    @Test
    void prefillTakesTheCarFromTheListingAndTheContactFromTheProfile() {
        when(listingSale.findSale(listing)).thenReturn(Optional.of(new ai.motoria.common.port.ListingSaleSnapshot(
                listing, UUID.randomUUID(), null, "CR", ai.motoria.common.domain.ListingStatus.PUBLISHED, "Corolla",
                "Toyota", "Corolla", 2019, new BigDecimal("11500000"), "CRC", false, null)));
        InsuranceQuoteViews.Prefill prefill = service.prefill(client, RequestOrigin.LISTING, listing, null, null, null);
        assertEquals("BKL482", prefill.vehicle().plate());
        assertEquals(InsuredVehicleType.CAR, prefill.vehicle().type());
        assertEquals(new BigDecimal("11500000"), prefill.vehicle().insuredValue());
        assertEquals("CRC", prefill.vehicle().currency());
        assertEquals("Ana Mora", prefill.holder().name());
        assertEquals("+50688887777", prefill.holder().phone());
        assertNull(prefill.holder().idMasked());
    }

    @Test
    void theFunnelCountsQuotesChosenAndPolicies() {
        Map<InsuranceQuoteStatus, Long> byStatus = new java.util.EnumMap<>(InsuranceQuoteStatus.class);
        byStatus.put(InsuranceQuoteStatus.QUOTING, 1L);
        byStatus.put(InsuranceQuoteStatus.QUOTED, 3L);
        byStatus.put(InsuranceQuoteStatus.CHOSEN, 2L);
        byStatus.put(InsuranceQuoteStatus.EXPIRED, 4L);
        byStatus.put(InsuranceQuoteStatus.FAILED, 0L);
        when(quotes.countByStatus()).thenReturn(byStatus);
        when(quotes.countWithPolicy()).thenReturn(1L);
        InsuranceQuoteViews.QuoteFunnel funnel = service.counts().funnel();
        assertEquals(10, funnel.quotes());
        assertEquals(5, funnel.quoted());
        assertEquals(2, funnel.chosen());
        assertEquals(1, funnel.policies());
    }
}
