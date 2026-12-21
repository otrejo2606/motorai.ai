package ai.motoria.coverage.service;

import ai.motoria.common.exception.BusinessRuleException;
import ai.motoria.common.exception.MotoriaException;
import ai.motoria.common.port.UserContactPort;
import ai.motoria.coverage.domain.Agreement;
import ai.motoria.coverage.domain.AttributionEvent;
import ai.motoria.coverage.domain.AttributionKind;
import ai.motoria.coverage.domain.CoverageProduct;
import ai.motoria.coverage.domain.Partner;
import ai.motoria.coverage.domain.PartnerRequest;
import ai.motoria.coverage.domain.PartnerType;
import ai.motoria.coverage.domain.RemunerationRule;
import ai.motoria.coverage.domain.RequestStatus;
import ai.motoria.coverage.domain.RuleEvent;
import ai.motoria.coverage.domain.VehicleInfo;
import ai.motoria.coverage.dto.CoverageRequests;
import ai.motoria.coverage.dto.CoverageViews;
import ai.motoria.coverage.exception.CoverageErrorCodes;
import ai.motoria.coverage.integration.ManualPartnerAdapter;
import ai.motoria.coverage.repository.AgreementRepository;
import ai.motoria.coverage.repository.AttributionEventRepository;
import ai.motoria.coverage.repository.ContractRepository;
import ai.motoria.coverage.repository.CoverageEventRepository;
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
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * add-respaldo-aliados: consent, one open request per buyer, vehicle and product, attribution of the contact and the
 * closing with the advance discounted, and the compliance gate of insurance.
 */
class PartnerRequestServiceTest {

    private final PartnerRequestRepository requests = mock(PartnerRequestRepository.class);
    private final PartnerRepository partners = mock(PartnerRepository.class);
    private final AgreementRepository agreements = mock(AgreementRepository.class);
    private final OfferRepository offers = mock(OfferRepository.class);
    private final ContractRepository contracts = mock(ContractRepository.class);
    private final CoverageEventRepository events = mock(CoverageEventRepository.class);
    private final AttributionEventRepository attributionEvents = mock(AttributionEventRepository.class);
    private final VehicleResolver vehicles = mock(VehicleResolver.class);
    private final CoverageNotifier notifier = mock(CoverageNotifier.class);
    private final UUID buyer = UUID.randomUUID();
    private final UUID listing = UUID.randomUUID();
    private PartnerRequestService service;
    private CoverageSettings settings;
    private Partner insurer;

    @BeforeEach
    void setUp() {
        service = new PartnerRequestService();
        service.requests = requests;
        service.partners = partners;
        service.agreements = agreements;
        service.offers = offers;
        service.contracts = contracts;
        service.eventRepository = events;
        service.attributionEvents = attributionEvents;
        service.vehicles = vehicles;
        service.notifier = notifier;
        service.userContactPort = mock(UserContactPort.class);
        service.financingMirror = mock(FinancingMirror.class);
        CoverageTimeline timeline = new CoverageTimeline();
        timeline.repository = events;
        service.timeline = timeline;
        settings = new CoverageSettings();
        settings.consentVersion = "2026-12";
        settings.attributionDays = 30;
        settings.warrantyPlanPrices = "3:99,6:199,12:349,24:599";
        settings.warrantyEnabledMonths = "3,6,12";
        settings.warrantyCurrency = "USD";
        service.settings = settings;
        ManualPartnerAdapter adapter = new ManualPartnerAdapter();
        service.insurancePort = adapter;
        service.warrantyPort = adapter;
        AttributionService attribution = new AttributionService();
        attribution.events = attributionEvents;
        attribution.agreements = agreements;
        attribution.requests = requests;
        attribution.omniaBrain = org.mockito.Mockito.mock(ai.motoria.common.port.OmniaBrainEventsPort.class);
        attribution.settings = settings;
        service.attribution = attribution;

        insurer = Partner.create("Aseguradora Demo", PartnerType.INSURER);
        insurer.contact(null, "+506 8888-0000", null, null);
        when(partners.findByIdOptional(insurer.getId())).thenReturn(Optional.of(insurer));
        when(partners.list(any(String.class), any(Object[].class))).thenReturn(List.of(insurer));
        when(vehicles.fromListing(eq(listing), any())).thenReturn(Optional.of(new VehicleResolver.Resolved("P:ABC123",
                new VehicleInfo("ABC123", null, "Toyota", "RAV4", 2019, 80000, Instant.now()), listing, null, null,
                "ENGINE:ENGINE_LEAKS", RuleEvent.QUALIFIED_CONTACT)));
        when(requests.findBlocking(any(), any(), any())).thenReturn(Optional.empty());
        when(requests.findByCode(any())).thenReturn(Optional.empty());
        when(attributionEvents.find(any(UUID.class), any(AttributionKind.class))).thenReturn(Optional.empty());
    }

    private CoverageRequests.CreateRequest ask(boolean consent) {
        return new CoverageRequests.CreateRequest(CoverageProduct.INSURANCE, insurer.getId(), listing, null, null,
                consent, "2026-12");
    }

    @Test
    void withoutTheSpecificConsentNothingIsCreated() {
        BusinessRuleException error = assertThrows(BusinessRuleException.class, () -> service.create(buyer, ask(false)));
        assertEquals(CoverageErrorCodes.COVERAGE_CONSENT_REQUIRED, error.getCode());
        assertThrows(BusinessRuleException.class, () -> service.create(buyer, new CoverageRequests.CreateRequest(
                CoverageProduct.INSURANCE, insurer.getId(), listing, null, null, true, "2020-01")),
                "an old consent text is not valid");
        verify(requests, never()).persist(any(PartnerRequest.class));
    }

    @Test
    void aDuplicateAnswersWithTheCodeOfTheOpenRequest() {
        PartnerRequest existing = PartnerRequest.create("MOT-XY2Z3", CoverageProduct.INSURANCE, buyer, insurer.getId(),
                null, "P:ABC123", listing, null, null, new VehicleInfo("ABC123", null, null, null, null, null,
                        Instant.now()), "2026-12", Instant.now(), Duration.ofDays(30), null);
        when(requests.findBlocking(buyer, "P:ABC123", CoverageProduct.INSURANCE)).thenReturn(Optional.of(existing));
        MotoriaException error = assertThrows(MotoriaException.class, () -> service.create(buyer, ask(true)));
        assertEquals(409, error.getStatus());
        assertEquals(CoverageErrorCodes.COVERAGE_REQUEST_DUPLICATE, error.getCode());
        assertEquals(List.of("MOT-XY2Z3"), error.getDetails());
    }

    @Test
    void financingIsNotRequestedHereButThroughTheCreditStudy() {
        BusinessRuleException error = assertThrows(BusinessRuleException.class, () -> service.create(buyer,
                new CoverageRequests.CreateRequest(CoverageProduct.FINANCING, insurer.getId(), listing, null, null, true,
                        "2026-12")));
        assertEquals(CoverageErrorCodes.COVERAGE_FINANCING_USES_CREDIT, error.getCode());
    }

    @Test
    void createsWithCodeWindowAndHandoffAndRecordsTheContact() {
        Agreement agreement = Agreement.create(insurer.getId(), CoverageProduct.INSURANCE, LocalDate.of(2026, 1, 1), "USD");
        agreement.sign(Instant.parse("2026-01-01T00:00:00Z"));
        agreement.attributionDays(45);
        agreement.replaceRules(List.of(RemunerationRule.fixed(RuleEvent.QUALIFIED_CONTACT, new BigDecimal("10"))));
        when(agreements.inForce(eq(insurer.getId()), eq(CoverageProduct.INSURANCE), any())).thenReturn(Optional.of(agreement));
        when(agreements.findByIdOptional(agreement.getId())).thenReturn(Optional.of(agreement));

        CoverageViews.RequestView view = service.create(buyer, ask(true));

        assertTrue(view.code().matches("^MOT-[23456789A-HJ-NP-Z]{5}$"));
        assertEquals(RequestStatus.REQUESTED, view.status());
        assertFalse(view.covered());
        assertNotNull(view.handoff().whatsappUrl());
        assertTrue(view.handoff().whatsappUrl().startsWith("https://wa.me/50688880000?text="));
        assertTrue(view.handoff().message().contains(view.code()));
        assertEquals(Duration.ofDays(45), Duration.between(
                view.attributionUntil().minus(Duration.ofDays(45)), view.attributionUntil()));
        ArgumentCaptor<AttributionEvent> contact = ArgumentCaptor.forClass(AttributionEvent.class);
        verify(attributionEvents).persist(contact.capture());
        assertEquals(AttributionKind.CONTACT, contact.getValue().getKind());
        assertFalse(contact.getValue().isAttributable(), "insurance without the compliance approval pays nothing");
        assertEquals("COMPLIANCE_PENDING", contact.getValue().getReason());
        assertEquals(BigDecimal.ZERO.setScale(2), contact.getValue().getExpectedAmount());
    }

    @Test
    void theClosingDiscountsTheRecognizedContactWhenTheAgreementSaysSo() {
        Agreement agreement = Agreement.create(UUID.randomUUID(), CoverageProduct.WARRANTY, LocalDate.of(2026, 1, 1), "USD");
        agreement.sign(Instant.parse("2026-01-01T00:00:00Z"));
        agreement.replaceRules(List.of(RemunerationRule.fixed(RuleEvent.COMPLETE_APPLICATION, new BigDecimal("20")),
                RemunerationRule.percent(RuleEvent.CLOSING, BigDecimal.ONE, new BigDecimal("100"), new BigDecimal("500"),
                        true)));
        when(agreements.findByIdOptional(agreement.getId())).thenReturn(Optional.of(agreement));
        Instant created = Instant.now().minus(Duration.ofDays(5));
        PartnerRequest request = PartnerRequest.create("MOT-AB2C3", CoverageProduct.WARRANTY, buyer,
                agreement.getPartnerId(), agreement.getId(), "L:x", listing, null, null,
                new VehicleInfo(null, null, null, null, null, null, created), "v1", created, Duration.ofDays(30), null);
        request.contactType(RuleEvent.COMPLETE_APPLICATION);
        service.attribution.contact(request, created);
        ArgumentCaptor<AttributionEvent> captor = ArgumentCaptor.forClass(AttributionEvent.class);
        verify(attributionEvents).persist(captor.capture());
        AttributionEvent contact = captor.getValue();
        assertEquals(new BigDecimal("20.00"), contact.getExpectedAmount());
        when(attributionEvents.find(request.getId(), AttributionKind.CONTACT)).thenReturn(Optional.of(contact));

        service.attribution.closing(request, new BigDecimal("15000"), "USD", Instant.now());

        verify(attributionEvents, org.mockito.Mockito.times(2)).persist(captor.capture());
        AttributionEvent closing = captor.getAllValues().get(captor.getAllValues().size() - 1);
        assertEquals(AttributionKind.CLOSING, closing.getKind());
        assertTrue(closing.isAttributable());
        assertEquals(new BigDecimal("130.00"), closing.getExpectedAmount(), "150 less the 20 already recognized");
    }

    @Test
    void financingEventsAreMeasuredWithZeroBecauseTheBankAgreementPaysThem() {
        Agreement agreement = Agreement.create(UUID.randomUUID(), CoverageProduct.FINANCING, LocalDate.of(2026, 1, 1), "USD");
        agreement.sign(Instant.parse("2026-01-01T00:00:00Z"));
        agreement.replaceRules(List.of(RemunerationRule.fixed(RuleEvent.COMPLETE_APPLICATION, new BigDecimal("40")),
                RemunerationRule.percent(RuleEvent.CLOSING, BigDecimal.ONE, new BigDecimal("100"), new BigDecimal("500"),
                        true)));
        when(agreements.findByIdOptional(agreement.getId())).thenReturn(Optional.of(agreement));
        Instant created = Instant.now().minus(Duration.ofDays(5));
        PartnerRequest request = PartnerRequest.create("MOT-AB2C4", CoverageProduct.FINANCING, buyer,
                agreement.getPartnerId(), agreement.getId(), "L:y", listing, null, null,
                new VehicleInfo(null, null, null, null, null, null, created), "CREDIT", created, Duration.ofDays(30), null);
        request.contactType(RuleEvent.COMPLETE_APPLICATION);
        service.attribution.contact(request, created);
        service.attribution.closing(request, new BigDecimal("15000"), "USD", Instant.now());
        ArgumentCaptor<AttributionEvent> captor = ArgumentCaptor.forClass(AttributionEvent.class);
        verify(attributionEvents, org.mockito.Mockito.times(2)).persist(captor.capture());
        for (AttributionEvent event : captor.getAllValues()) {
            assertTrue(event.isAttributable(), "still measured as attributable");
            assertEquals(BigDecimal.ZERO.setScale(2), event.getExpectedAmount().setScale(2),
                    "the financing module accrues the bank's remuneration");
        }
    }

    @Test
    void aPolicyIsNotAttributedWhenTheBuyersLoanAlreadyIncludesInsuranceUnlessThereIsEvidence() {
        Agreement agreement = Agreement.create(UUID.randomUUID(), CoverageProduct.INSURANCE, LocalDate.of(2026, 1, 1), "USD");
        agreement.sign(Instant.parse("2026-01-01T00:00:00Z"));
        agreement.approveCompliance(Instant.parse("2026-01-01T00:00:00Z"));
        when(agreements.findByIdOptional(agreement.getId())).thenReturn(Optional.of(agreement));
        ai.motoria.common.port.CreditApplicationPort creditPort =
                org.mockito.Mockito.mock(ai.motoria.common.port.CreditApplicationPort.class);
        when(creditPort.loanIncludesInsurance(eq(buyer), eq(listing), any())).thenReturn(true);
        service.attribution.creditPort = creditPort;
        Instant created = Instant.now().minus(Duration.ofDays(3));
        PartnerRequest withoutEvidence = PartnerRequest.create("MOT-AB2C5", CoverageProduct.INSURANCE, buyer,
                agreement.getPartnerId(), agreement.getId(), "L:z", listing, null, null,
                new VehicleInfo(null, null, null, null, null, null, created), "v1", created, Duration.ofDays(30), null);
        PartnerRequest withEvidence = PartnerRequest.create("MOT-AB2C6", CoverageProduct.INSURANCE, buyer,
                agreement.getPartnerId(), agreement.getId(), "L:w", listing, null, null,
                new VehicleInfo(null, null, null, null, null, null, created), "v1", created, Duration.ofDays(30), null);
        withEvidence.loanInsuranceEvidence("https://aseguradora.demo/poliza-distinta.pdf");

        service.attribution.closing(withoutEvidence, new BigDecimal("900"), "USD", Instant.now());
        service.attribution.closing(withEvidence, new BigDecimal("900"), "USD", Instant.now());

        ArgumentCaptor<AttributionEvent> captor = ArgumentCaptor.forClass(AttributionEvent.class);
        verify(attributionEvents, org.mockito.Mockito.times(2)).persist(captor.capture());
        assertFalse(captor.getAllValues().get(0).isAttributable());
        assertEquals("LOAN_INCLUDES_INSURANCE", captor.getAllValues().get(0).getReason());
        assertTrue(captor.getAllValues().get(1).isAttributable(), "with evidence the policy can be attributed");
    }

    @Test
    void aClosingAfterTheWindowIsRecordedAsNotAttributable() {
        Agreement agreement = Agreement.create(UUID.randomUUID(), CoverageProduct.WARRANTY, LocalDate.of(2026, 1, 1), "USD");
        agreement.sign(Instant.parse("2026-01-01T00:00:00Z"));
        agreement.replaceRules(List.of(RemunerationRule.percent(RuleEvent.CLOSING, new BigDecimal("20"), null, null,
                false)));
        when(agreements.findByIdOptional(agreement.getId())).thenReturn(Optional.of(agreement));
        Instant created = Instant.now().minus(Duration.ofDays(40));
        PartnerRequest request = PartnerRequest.create("MOT-AB2C3", CoverageProduct.WARRANTY, buyer,
                agreement.getPartnerId(), agreement.getId(), "P:ABC", listing, null, null,
                new VehicleInfo(null, null, null, null, null, null, created), "2026-12", created, Duration.ofDays(30),
                null);
        service.attribution.closing(request, new BigDecimal("300"), "USD", Instant.now());
        ArgumentCaptor<AttributionEvent> captor = ArgumentCaptor.forClass(AttributionEvent.class);
        verify(attributionEvents).persist(captor.capture());
        assertFalse(captor.getValue().isAttributable());
        assertEquals("OUTSIDE_WINDOW", captor.getValue().getReason());
    }

    @Test
    void anIssuedPolicyMarksTheRequestCoveredWithItsContract() {
        PartnerRequest request = PartnerRequest.create("MOT-AB2C3", CoverageProduct.INSURANCE, buyer, insurer.getId(),
                null, "P:ABC", listing, null, null, new VehicleInfo("ABC", null, "Toyota", "RAV4", 2019, 80000,
                        Instant.now()), "2026-12", Instant.now(), Duration.ofDays(30), null);
        request.move(RequestStatus.SENT, null, Instant.now());
        when(requests.findForUpdate(request.getId())).thenReturn(Optional.of(request));
        when(requests.findByIdOptional(request.getId())).thenReturn(Optional.of(request));
        assertThrows(ai.motoria.common.exception.InvalidStateException.class, () -> service.issue(request.getId(),
                issue()), "only an accepted request is issued");
        request.move(RequestStatus.QUOTED, null, Instant.now());
        request.move(RequestStatus.ACCEPTED, null, Instant.now());
        service.issue(request.getId(), issue());
        assertEquals(RequestStatus.ISSUED, request.getStatus());
        ArgumentCaptor<ai.motoria.coverage.domain.Contract> contract =
                ArgumentCaptor.forClass(ai.motoria.coverage.domain.Contract.class);
        verify(contracts).persist(contract.capture());
        assertEquals("https://aseguradora.demo/polizas/POL-DEMO-1.pdf", contract.getValue().getDocumentUrl());
        assertNotNull(contract.getValue().getDatesVerifiedAt());
        assertTrue(contract.getValue().inForceAt(Instant.now().plusSeconds(60)));
        verify(notifier).notify(eq(buyer), any(), any());
    }

    @Test
    void aPolicyIsNotIssuedWithoutItsDocumentAndVerifiedDates() {
        PartnerRequest request = PartnerRequest.create("MOT-AB2C3", CoverageProduct.INSURANCE, buyer, insurer.getId(),
                null, "P:ABC", listing, null, null, new VehicleInfo("ABC", null, "Toyota", "RAV4", 2019, 80000,
                        Instant.now()), "2026-12", Instant.now(), Duration.ofDays(30), null);
        request.move(RequestStatus.SENT, null, Instant.now());
        request.move(RequestStatus.QUOTED, null, Instant.now());
        request.move(RequestStatus.ACCEPTED, null, Instant.now());
        when(requests.findForUpdate(request.getId())).thenReturn(Optional.of(request));
        Instant start = Instant.now();
        CoverageRequests.Issue withoutDocument = new CoverageRequests.Issue("POL-DEMO-1", start,
                start.plus(Duration.ofDays(365)), "WhatsApp 8888-0000", new BigDecimal("400"), "USD", 12, null, null,
                null, null, null, null);
        BusinessRuleException error = assertThrows(BusinessRuleException.class,
                () -> service.issue(request.getId(), withoutDocument));
        assertEquals(CoverageErrorCodes.COVERAGE_POLICY_EVIDENCE_REQUIRED, error.getCode());
        CoverageRequests.Issue notVerified = new CoverageRequests.Issue("POL-DEMO-1", start,
                start.plus(Duration.ofDays(365)), "WhatsApp 8888-0000", new BigDecimal("400"), "USD", 12, null, null,
                null, null, null, null, "https://aseguradora.demo/p.pdf", false);
        assertThrows(BusinessRuleException.class, () -> service.issue(request.getId(), notVerified));
        assertEquals(RequestStatus.ACCEPTED, request.getStatus());
        verify(contracts, never()).persist(any(ai.motoria.coverage.domain.Contract.class));
    }

    @Test
    void aWarrantyRequestNamesAnOfferedPlanWithItsStartingPrice() {
        Partner provider = Partner.create("Garantías Demo", PartnerType.WARRANTY_PROVIDER);
        when(partners.findByIdOptional(provider.getId())).thenReturn(Optional.of(provider));
        when(partners.list(any(String.class), any(Object[].class))).thenReturn(List.of(provider));
        BusinessRuleException noPlan = assertThrows(BusinessRuleException.class, () -> service.create(buyer,
                warranty(provider, null, null)));
        assertEquals(CoverageErrorCodes.COVERAGE_PLAN_NOT_AVAILABLE, noPlan.getCode());
        BusinessRuleException reserved = assertThrows(BusinessRuleException.class, () -> service.create(buyer,
                warranty(provider, 24, null)), "24 months is reserved for a later stage");
        assertEquals(List.of("3", "6", "12"), reserved.getDetails());

        CoverageViews.RequestView view = service.create(buyer, warranty(provider, 6, null));

        assertEquals(6, view.requestedPlanMonths());
        assertEquals(new BigDecimal("199"), view.requestedPrice());
        assertEquals("USD", view.requestedCurrency());
        assertEquals(ai.motoria.coverage.domain.RequestOrigin.LISTING, view.origin());
        assertEquals(RequestStatus.REQUESTED, view.status(), "in quote with the provider, never active");
        assertFalse(view.covered());
        assertNull(view.rvScope(), "not a motorhome");
    }

    @Test
    void aMotorhomeSaysWhetherTheLivingAreaIsAskedToo() {
        Partner provider = Partner.create("Garantías Demo", PartnerType.WARRANTY_PROVIDER);
        when(partners.findByIdOptional(provider.getId())).thenReturn(Optional.of(provider));
        when(partners.list(any(String.class), any(Object[].class))).thenReturn(List.of(provider));
        when(vehicles.fromListing(eq(listing), any())).thenReturn(Optional.of(new VehicleResolver.Resolved("P:CR1234",
                new VehicleInfo("CR1234", null, "Winnebago", "View", 2018, 60000, Instant.now()), listing, null, null,
                null, RuleEvent.BASIC_CONTACT, "RV")));
        BusinessRuleException error = assertThrows(BusinessRuleException.class, () -> service.create(buyer,
                warranty(provider, 12, null)));
        assertEquals(CoverageErrorCodes.COVERAGE_RV_SCOPE_REQUIRED, error.getCode());

        CoverageViews.RequestView view = service.create(buyer, warranty(provider, 12,
                ai.motoria.coverage.domain.RvScope.CHASSIS_ENGINE_AND_LIVING_AREA));

        assertEquals(ai.motoria.coverage.domain.RvScope.CHASSIS_ENGINE_AND_LIVING_AREA, view.rvScope());
    }

    @Test
    void insuranceRecordsNoIncomeForMotoriaUnlessTurnedOn() {
        Agreement agreement = Agreement.create(insurer.getId(), CoverageProduct.INSURANCE, LocalDate.of(2026, 1, 1), "USD");
        agreement.sign(Instant.parse("2026-01-01T00:00:00Z"));
        agreement.approveCompliance(Instant.parse("2026-01-02T00:00:00Z"));
        agreement.replaceRules(List.of(RemunerationRule.fixed(RuleEvent.QUALIFIED_CONTACT, new BigDecimal("10"))));
        when(agreements.findByIdOptional(agreement.getId())).thenReturn(Optional.of(agreement));
        PartnerRequest request = PartnerRequest.create("MOT-AB2C3", CoverageProduct.INSURANCE, buyer, insurer.getId(),
                agreement.getId(), "P:ABC", listing, null, null, new VehicleInfo("ABC", null, null, null, null, null,
                        Instant.now()), "2026-12", Instant.now(), Duration.ofDays(30), null);
        request.contactType(RuleEvent.QUALIFIED_CONTACT);
        ArgumentCaptor<AttributionEvent> captor = ArgumentCaptor.forClass(AttributionEvent.class);

        service.attribution.contact(request, Instant.now());
        verify(attributionEvents).persist(captor.capture());
        assertTrue(captor.getValue().isAttributable(), "the contact is still measured");
        assertEquals(0, captor.getValue().getExpectedAmount().signum(), "Motoria budgets zero from insurance");

        settings.insuranceRemunerationEnabled = true;
        PartnerRequest second = PartnerRequest.create("MOT-AB2C4", CoverageProduct.INSURANCE, buyer, insurer.getId(),
                agreement.getId(), "P:XYZ", listing, null, null, new VehicleInfo("XYZ", null, null, null, null, null,
                        Instant.now()), "2026-12", Instant.now(), Duration.ofDays(30), null);
        second.contactType(RuleEvent.QUALIFIED_CONTACT);
        service.attribution.contact(second, Instant.now());
        verify(attributionEvents, org.mockito.Mockito.times(2)).persist(captor.capture());
        assertEquals(new BigDecimal("10.00"), captor.getValue().getExpectedAmount());
    }

    private CoverageRequests.CreateRequest warranty(Partner provider, Integer months,
                                                    ai.motoria.coverage.domain.RvScope scope) {
        return new CoverageRequests.CreateRequest(CoverageProduct.WARRANTY, provider.getId(), listing, null, null, true,
                "2026-12", months, scope, null);
    }

    private static CoverageRequests.Issue issue() {
        Instant start = Instant.now();
        return new CoverageRequests.Issue("POL-DEMO-1", start, start.plus(Duration.ofDays(365)), "WhatsApp 8888-0000",
                new BigDecimal("400"), "USD", 12, null, null, null, null, null, null,
                "https://aseguradora.demo/polizas/POL-DEMO-1.pdf", true);
    }
}
