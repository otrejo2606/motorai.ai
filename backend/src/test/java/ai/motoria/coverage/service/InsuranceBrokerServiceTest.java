package ai.motoria.coverage.service;

import ai.motoria.common.exception.BusinessRuleException;
import ai.motoria.common.port.UserContactPort;
import ai.motoria.common.port.UserContactSnapshot;
import ai.motoria.coverage.domain.AttributionKind;
import ai.motoria.coverage.domain.CoverageEvent;
import ai.motoria.coverage.domain.CoverageProduct;
import ai.motoria.coverage.domain.Partner;
import ai.motoria.coverage.domain.PartnerRequest;
import ai.motoria.coverage.domain.PartnerType;
import ai.motoria.coverage.domain.RequestOrigin;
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

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * add-respaldo-aliados D13: «Solicitar contacto de …» names the broker and its license, needs the authorization to share
 * name, phone and the car, records date, consent, origin and status with a MOT code, logs what was shared, and takes the
 * car from the listing, a shared report, a certification report or «Mi Garaje».
 */
class InsuranceBrokerServiceTest {

    private final PartnerRequestRepository requests = mock(PartnerRequestRepository.class);
    private final PartnerRepository partners = mock(PartnerRepository.class);
    private final AgreementRepository agreements = mock(AgreementRepository.class);
    private final CoverageEventRepository events = mock(CoverageEventRepository.class);
    private final AttributionEventRepository attributionEvents = mock(AttributionEventRepository.class);
    private final VehicleResolver vehicles = mock(VehicleResolver.class);
    private final UserContactPort contacts = mock(UserContactPort.class);
    private final UUID client = UUID.randomUUID();
    private final UUID listing = UUID.randomUUID();
    private InsuranceBrokerService service;
    private CoverageSettings settings;
    private Partner broker;

    @BeforeEach
    void setUp() {
        settings = new CoverageSettings();
        settings.consentVersion = "2026-12";
        settings.attributionDays = 30;
        settings.brokerEnabled = true;
        settings.brokerName = "Corredora Demo (ficticia)";
        settings.brokerLicense = Optional.of("SC-DEMO-00");
        settings.brokerPartnerId = Optional.empty();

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
        attribution.omniaBrain = mock(ai.motoria.common.port.OmniaBrainEventsPort.class);
        attribution.settings = settings;
        requestService.attribution = attribution;

        CoverageCatalogService catalog = new CoverageCatalogService();
        catalog.settings = settings;
        catalog.partners = partners;
        catalog.agreements = agreements;

        service = new InsuranceBrokerService();
        service.requestService = requestService;
        service.catalog = catalog;
        service.settings = settings;
        service.vehicles = vehicles;
        service.userContactPort = contacts;
        service.timeline = timeline;

        broker = Partner.create("Corredora Demo (ficticia)", PartnerType.INSURANCE_BROKER);
        broker.contact(null, "+506 7000-0009", null, null);
        broker.license("SC-DEMO-00");
        broker.markDemo(true);
        when(partners.activeOfType(PartnerType.INSURANCE_BROKER)).thenReturn(List.of(broker));
        when(partners.list(any(String.class), any(Object[].class))).thenReturn(List.of(broker));
        when(contacts.findContact(client)).thenReturn(Optional.of(new UserContactSnapshot(client, "Ana Mora",
                "+50688887777", "ana@demo.cr")));
        when(vehicles.fromListing(eq(listing), any())).thenReturn(Optional.of(new VehicleResolver.Resolved("P:ABC123",
                new VehicleInfo("ABC123", null, "Toyota", "RAV4", 2019, 80000, Instant.now()), listing, null, null,
                null, RuleEvent.QUALIFIED_CONTACT, "CAR")));
        when(requests.findBlocking(any(), any(), any())).thenReturn(Optional.empty());
        when(requests.findByCode(any())).thenReturn(Optional.empty());
        when(attributionEvents.find(any(UUID.class), any(AttributionKind.class))).thenReturn(Optional.empty());
    }

    private CoverageRequests.BrokerContact fromListing(boolean consent) {
        return new CoverageRequests.BrokerContact(RequestOrigin.LISTING, listing, null, null, null, null, consent,
                "2026-12");
    }

    @Test
    void theRequestNamesTheBrokerAndRecordsConsentOriginAndStatus() {
        CoverageViews.BrokerContactView view = service.requestContact(client, fromListing(true));

        assertEquals("Corredora Demo (ficticia)", view.brokerName());
        assertEquals("SC-DEMO-00", view.brokerLicense());
        CoverageViews.RequestView request = view.request();
        assertTrue(request.code().matches("^MOT-[23456789A-HJ-NP-Z]{5}$"));
        assertEquals(CoverageProduct.INSURANCE, request.product());
        assertEquals(RequestStatus.REQUESTED, request.status());
        assertFalse(request.covered(), "a contact request is never a policy");
        assertEquals(RequestOrigin.LISTING, request.origin());
        assertEquals(PartnerType.INSURANCE_BROKER, request.partnerType());
        assertEquals("SC-DEMO-00", request.partnerLicense());
        ArgumentCaptor<PartnerRequest> saved = ArgumentCaptor.forClass(PartnerRequest.class);
        verify(requests).persist(saved.capture());
        assertEquals(broker.getId(), saved.getValue().getPartnerId());
        assertEquals("2026-12", saved.getValue().getConsentVersion());
        assertTrue(saved.getValue().getConsentedAt() != null);
        ArgumentCaptor<CoverageEvent> logged = ArgumentCaptor.forClass(CoverageEvent.class);
        verify(events, atLeastOnce()).persist(logged.capture());
        assertTrue(logged.getAllValues().stream().anyMatch(event -> event.getKind() == CoverageEvent.Kind.DATA_SENT
                && "Corredora Demo (ficticia)".equals(event.getRecipient())),
                "Ley 8968: what was shared and with whom");
    }

    @Test
    void withoutTheAuthorizationNothingIsShared() {
        BusinessRuleException error = assertThrows(BusinessRuleException.class,
                () -> service.requestContact(client, fromListing(false)));
        assertEquals(CoverageErrorCodes.COVERAGE_CONSENT_REQUIRED, error.getCode());
        verify(requests, never()).persist(any(PartnerRequest.class));
        verify(events, never()).persist(any(CoverageEvent.class));
    }

    @Test
    void theBrokerNeedsAPhoneToCall() {
        when(contacts.findContact(client)).thenReturn(Optional.of(new UserContactSnapshot(client, "Ana Mora", null,
                "ana@demo.cr")));
        BusinessRuleException error = assertThrows(BusinessRuleException.class,
                () -> service.requestContact(client, fromListing(true)));
        assertEquals(CoverageErrorCodes.COVERAGE_CONTACT_PHONE_REQUIRED, error.getCode());
        verify(requests, never()).persist(any(PartnerRequest.class));
    }

    @Test
    void withoutABrokerTheButtonIsNotOffered() {
        when(partners.activeOfType(PartnerType.INSURANCE_BROKER)).thenReturn(List.of());
        assertFalse(service.catalog.broker().available());
        BusinessRuleException error = assertThrows(BusinessRuleException.class,
                () -> service.requestContact(client, fromListing(true)));
        assertEquals(CoverageErrorCodes.COVERAGE_BROKER_NOT_AVAILABLE, error.getCode());
        settings.brokerEnabled = false;
        when(partners.activeOfType(PartnerType.INSURANCE_BROKER)).thenReturn(List.of(broker));
        assertFalse(service.catalog.broker().available(), "turned off by configuration");
    }

    @Test
    void miGarajeCanAskForACarRegisteredByHand() {
        when(vehicles.manual(eq("BCD456"), eq("Mazda"), eq("CX-5"), eq(2020), any())).thenReturn(Optional.of(
                new VehicleResolver.Resolved("P:BCD456", new VehicleInfo("BCD456", null, "Mazda", "CX-5", 2020, null,
                        Instant.now()), null, null, null, null, RuleEvent.BASIC_CONTACT)));
        CoverageViews.BrokerContactView view = service.requestContact(client, new CoverageRequests.BrokerContact(
                RequestOrigin.MI_GARAJE, null, null, null, null,
                new CoverageRequests.ManualVehicle("BCD456", "Mazda", "CX-5", 2020), true, "2026-12"));
        assertEquals(RequestOrigin.MI_GARAJE, view.request().origin());
        assertEquals("BCD456", view.request().vehicle().plate());
        assertNull(view.request().listingId());
    }

    @Test
    void aSharedReportAndACertificationReportResolveTheirCar() {
        when(vehicles.fromSharedReport(eq("tok"), any())).thenReturn(Optional.of(new VehicleResolver.Resolved(
                "P:XYZ789", new VehicleInfo("XYZ789", null, null, null, null, null, Instant.now()), null, null, null,
                null, RuleEvent.QUALIFIED_CONTACT)));
        CoverageViews.BrokerContactView shared = service.requestContact(client, new CoverageRequests.BrokerContact(
                RequestOrigin.SHARED_REPORT, null, null, "tok", null, null, true, "2026-12"));
        assertEquals(RequestOrigin.SHARED_REPORT, shared.request().origin());
        assertNull(shared.request().verificationOrderId(), "the reader does not get a link to someone else's order");

        UUID inspection = UUID.randomUUID();
        when(vehicles.fromCertificationReport(eq(inspection), any())).thenReturn(Optional.empty());
        BusinessRuleException error = assertThrows(BusinessRuleException.class, () -> service.requestContact(client,
                new CoverageRequests.BrokerContact(RequestOrigin.CERTIFICATION_REPORT, null, null, null, inspection,
                        null, true, "2026-12")));
        assertEquals(CoverageErrorCodes.COVERAGE_VEHICLE_REQUIRED, error.getCode());
    }
}
