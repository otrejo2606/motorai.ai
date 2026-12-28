package ai.motoria.coverage.service;

import ai.motoria.common.port.CreditApplicationPort;
import ai.motoria.common.port.CreditApplicationPort.CreditApplicationSnapshot;
import ai.motoria.coverage.domain.CoverageProduct;
import ai.motoria.coverage.domain.Partner;
import ai.motoria.coverage.domain.PartnerRequest;
import ai.motoria.coverage.domain.RequestSource;
import ai.motoria.coverage.domain.RequestStatus;
import ai.motoria.coverage.repository.AgreementRepository;
import ai.motoria.coverage.repository.AttributionEventRepository;
import ai.motoria.coverage.repository.CoverageEventRepository;
import ai.motoria.coverage.repository.PartnerRepository;
import ai.motoria.coverage.repository.PartnerRequestRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** add-respaldo-aliados D3: the financing request links the existing credit request and mirrors its status. */
class FinancingMirrorTest {

    private final CreditApplicationPort creditPort = mock(CreditApplicationPort.class);
    private final PartnerRequestRepository requests = mock(PartnerRequestRepository.class);
    private final PartnerRepository partners = mock(PartnerRepository.class);
    private final UUID buyer = UUID.randomUUID();
    private final UUID bank = UUID.randomUUID();
    private FinancingMirror mirror;

    @BeforeEach
    void setUp() {
        mirror = new FinancingMirror();
        mirror.creditPort = creditPort;
        mirror.requests = requests;
        mirror.partners = partners;
        mirror.agreements = mock(AgreementRepository.class);
        AttributionService attribution = new AttributionService();
        attribution.events = mock(AttributionEventRepository.class);
        attribution.agreements = mirror.agreements;
        attribution.requests = requests;
        attribution.omniaBrain = org.mockito.Mockito.mock(ai.motoria.common.port.OmniaBrainEventsPort.class);
        mirror.attribution = attribution;
        CoverageTimeline timeline = new CoverageTimeline();
        timeline.repository = mock(CoverageEventRepository.class);
        mirror.timeline = timeline;
        CoverageSettings settings = new CoverageSettings();
        settings.attributionDays = 30;
        mirror.settings = settings;
        when(requests.findByCode(any())).thenReturn(Optional.empty());
        when(partners.findByBank(bank)).thenReturn(Optional.empty());
    }

    private CreditApplicationSnapshot application(UUID id, String status) {
        return new CreditApplicationSnapshot(id, buyer, UUID.randomUUID(), bank, "Banco Aurora (demo)", status,
                new BigDecimal("12000"), "USD", "Toyota RAV4", 2019, Instant.now());
    }

    @Test
    void aNewCreditRequestIsLinkedNotDuplicated() {
        UUID applicationId = UUID.randomUUID();
        when(requests.findByCreditApplication(applicationId)).thenReturn(Optional.empty());
        when(creditPort.forBuyer(buyer)).thenReturn(List.of(application(applicationId, "SENT")));
        mirror.syncBuyer(buyer);
        ArgumentCaptor<PartnerRequest> created = ArgumentCaptor.forClass(PartnerRequest.class);
        verify(requests).persist(created.capture());
        assertEquals(CoverageProduct.FINANCING, created.getValue().getProduct());
        assertEquals(applicationId, created.getValue().getCreditApplicationId());
        assertEquals(RequestSource.CREDIT_APPLICATION, created.getValue().getSource());
        ArgumentCaptor<Partner> partner = ArgumentCaptor.forClass(Partner.class);
        verify(partners).persist(partner.capture());
        assertEquals(bank, partner.getValue().getBankId());
    }

    @Test
    void theBanksDecisionMovesTheMirror() {
        UUID applicationId = UUID.randomUUID();
        PartnerRequest existing = PartnerRequest.create("MOT-AB2C3", CoverageProduct.FINANCING, buyer, UUID.randomUUID(),
                null, "L:x:B:y", null, null, null, new ai.motoria.coverage.domain.VehicleInfo(null, null, null, null,
                        null, null, Instant.now()), "CREDIT", Instant.now(), java.time.Duration.ofDays(30),
                RequestSource.CREDIT_APPLICATION);
        when(requests.findByCreditApplication(applicationId)).thenReturn(Optional.of(existing));
        when(creditPort.forBuyer(buyer)).thenReturn(List.of(application(applicationId, "PREAPPROVED")));
        mirror.syncBuyer(buyer);
        assertEquals(RequestStatus.PREAPPROVED, existing.getStatus());
        verify(requests, never()).persist(any(PartnerRequest.class));
        when(creditPort.forBuyer(buyer)).thenReturn(List.of(application(applicationId, "WITHDRAWN")));
        mirror.syncBuyer(buyer);
        assertEquals(RequestStatus.DECLINED_BY_BUYER, existing.getStatus());
    }

    @Test
    void aFormalizationReportedByTheBankDisbursesTheMirrorWithItsCode() {
        UUID applicationId = UUID.randomUUID();
        when(requests.findByCreditApplication(applicationId)).thenReturn(Optional.empty());
        when(creditPort.forBuyer(buyer)).thenReturn(List.of(new CreditApplicationSnapshot(applicationId, buyer,
                UUID.randomUUID(), bank, "Banco Aurora (demo)", "FORMALIZED", new BigDecimal("12000"), "USD",
                "Toyota RAV4", 2019, Instant.now(), "MOT-AUR7K", new BigDecimal("11500"), true)));
        mirror.syncBuyer(buyer);
        ArgumentCaptor<PartnerRequest> created = ArgumentCaptor.forClass(PartnerRequest.class);
        verify(requests).persist(created.capture());
        PartnerRequest request = created.getValue();
        assertEquals("MOT-AUR7K", request.getCode(), "the mirror keeps the code of the credit request");
        assertEquals(RequestStatus.DISBURSED, request.getStatus());
    }

    @Test
    void aCancellationReportedByTheBankCancelsTheMirror() {
        UUID applicationId = UUID.randomUUID();
        PartnerRequest existing = PartnerRequest.create("MOT-AB2C7", CoverageProduct.FINANCING, buyer, UUID.randomUUID(),
                null, "L:x:B:z", null, null, null, new ai.motoria.coverage.domain.VehicleInfo(null, null, null, null,
                        null, null, Instant.now()), "CREDIT", Instant.now(), java.time.Duration.ofDays(30),
                RequestSource.CREDIT_APPLICATION);
        when(requests.findByCreditApplication(applicationId)).thenReturn(Optional.of(existing));
        when(creditPort.forBuyer(buyer)).thenReturn(List.of(application(applicationId, "CANCELLED")));
        mirror.syncBuyer(buyer);
        assertEquals(RequestStatus.CANCELLED, existing.getStatus());
    }
}
