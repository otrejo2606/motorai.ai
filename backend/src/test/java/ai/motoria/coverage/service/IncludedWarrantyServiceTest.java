package ai.motoria.coverage.service;

import ai.motoria.common.domain.ListingStatus;
import ai.motoria.common.exception.BusinessRuleException;
import ai.motoria.common.port.CertificationSnapshot;
import ai.motoria.common.port.CertificationStatusPort;
import ai.motoria.common.port.ChargePort;
import ai.motoria.common.port.ChargeRequest;
import ai.motoria.common.port.ChargeSnapshot;
import ai.motoria.common.port.ListingInspectionPort;
import ai.motoria.common.port.ListingInspectionSnapshot;
import ai.motoria.common.port.ListingSalePort;
import ai.motoria.common.port.ListingSaleSnapshot;
import ai.motoria.common.port.UserLookupPort;
import ai.motoria.common.domain.ChargePurpose;
import ai.motoria.coverage.domain.Contract;
import ai.motoria.coverage.domain.IncludedWarranty;
import ai.motoria.coverage.domain.IncludedWarrantyStatus;
import ai.motoria.coverage.domain.PremiumPayable;
import ai.motoria.coverage.dto.CoverageRequests;
import ai.motoria.coverage.dto.CoverageViews;
import ai.motoria.coverage.exception.CoverageErrorCodes;
import ai.motoria.coverage.repository.ContractRepository;
import ai.motoria.coverage.repository.CoverageEventRepository;
import ai.motoria.coverage.repository.IncludedWarrantyRepository;
import ai.motoria.coverage.repository.PremiumPayableRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * add-respaldo-aliados D11, replaced by D12: off by default (no longer offered nor enrollable); when turned back on, the
 * seller pays the surcharge, the sale activates the coverage for the buyer with the premium owed, and an expired
 * certification without a sale activates nothing. Records already made keep their lifecycle while it is off.
 */
class IncludedWarrantyServiceTest {

    private final IncludedWarrantyRepository repository = mock(IncludedWarrantyRepository.class);
    private final ContractRepository contracts = mock(ContractRepository.class);
    private final PremiumPayableRepository premiums = mock(PremiumPayableRepository.class);
    private final ChargePort chargePort = mock(ChargePort.class);
    private final ListingSalePort listingSalePort = mock(ListingSalePort.class);
    private final ListingInspectionPort listingInspectionPort = mock(ListingInspectionPort.class);
    private final CertificationStatusPort certifications = mock(CertificationStatusPort.class);
    private final UserLookupPort users = mock(UserLookupPort.class);
    private final CoverageNotifier notifier = mock(CoverageNotifier.class);
    private final VehicleResolver vehicles = mock(VehicleResolver.class);
    private final UUID seller = UUID.randomUUID();
    private final UUID buyer = UUID.randomUUID();
    private final UUID listing = UUID.randomUUID();
    private final UUID partner = UUID.randomUUID();
    private IncludedWarrantyService service;

    @BeforeEach
    void setUp() {
        service = new IncludedWarrantyService();
        service.repository = repository;
        service.contracts = contracts;
        service.premiums = premiums;
        service.chargePort = chargePort;
        service.listingSalePort = listingSalePort;
        service.listingInspectionPort = listingInspectionPort;
        service.certificationStatusPort = certifications;
        service.userLookupPort = users;
        service.notifier = notifier;
        service.vehicleResolver = vehicles;
        CoverageTimeline timeline = new CoverageTimeline();
        timeline.repository = mock(CoverageEventRepository.class);
        service.timeline = timeline;
        CoverageSettings settings = new CoverageSettings();
        settings.includedEnabled = true;
        settings.includedSurcharge = Optional.of(new BigDecimal("74"));
        settings.includedTotalReference = Optional.of(new BigDecimal("173"));
        settings.includedCurrency = "USD";
        settings.includedPlanMonths = 3;
        settings.includedTermsVersion = "2026-12";
        settings.includedPolicyNumber = Optional.of("COL-DEMO-001");
        settings.includedClaimsChannel = Optional.of("WhatsApp +506 8888-0000");
        settings.includedPartnerId = Optional.of(partner.toString());
        settings.includedPremium = Optional.of(new BigDecimal("45"));
        settings.includedPremiumDue = Duration.ofDays(15);
        settings.includedMaxClaim = Optional.empty();
        settings.includedWaitingDays = 30;
        settings.includedWaitingKm = 1000;
        service.settings = settings;
        when(chargePort.available()).thenReturn(true);
        when(users.findUserIdByEmail("ana@demo.cr")).thenReturn(Optional.of(buyer));
        when(vehicles.failuresOfListing(listing)).thenReturn("ENGINE:ENGINE_LEAKS");
    }

    private IncludedWarranty onSale(Instant validUntil, UUID certification) {
        IncludedWarranty warranty = IncludedWarranty.enroll(listing, seller, new BigDecimal("74"), "USD", 3, "2026-12");
        UUID charge = UUID.randomUUID();
        warranty.attachCharge(charge);
        warranty.markPaid(charge, Instant.now());
        warranty.certified(certification, validUntil);
        when(repository.findForUpdate(warranty.getId())).thenReturn(Optional.of(warranty));
        return warranty;
    }

    private void listingIs(ListingStatus status) {
        when(listingSalePort.findSale(listing)).thenReturn(Optional.of(new ListingSaleSnapshot(listing, seller,
                UUID.randomUUID(), "CR", status, "Toyota RAV4 2019", "Toyota", "RAV4", 2019, new BigDecimal("15000"),
                "USD", false, null)));
    }

    @Test
    void replacedByTheOptionalWarrantyItIsNoLongerOfferedByDefault() throws NoSuchFieldException {
        service.settings.includedEnabled = false;
        assertFalse(service.offer().available(), "D11 replaced: off even with the policy configured");
        BusinessRuleException error = assertThrows(BusinessRuleException.class, () -> service.enroll(seller,
                new CoverageRequests.EnrollIncluded(listing, new BigDecimal("74"), true)));
        assertEquals(CoverageErrorCodes.COVERAGE_INCLUDED_NOT_AVAILABLE, error.getCode());
        verify(repository, never()).persist(any(IncludedWarranty.class));
        verify(chargePort, never()).open(any());
        assertEquals("false", CoverageSettings.class.getDeclaredField("includedEnabled")
                .getAnnotation(org.eclipse.microprofile.config.inject.ConfigProperty.class).defaultValue(),
                "motoria.coverage.included.enabled is false by default");
    }

    @Test
    void anExistingRecordKeepsItsLifecycleWhileTheOfferIsOff() {
        service.settings.includedEnabled = false;
        IncludedWarranty warranty = onSale(Instant.now().minus(Duration.ofMinutes(5)), UUID.randomUUID());
        listingIs(ListingStatus.PUBLISHED);
        when(certifications.findCurrentByListing(listing)).thenReturn(Optional.empty());
        assertTrue(service.refresh(warranty, Instant.now()));
        assertEquals(IncludedWarrantyStatus.EXPIRED_UNSOLD, warranty.getStatus(), "nothing is deleted nor activated");
        verify(premiums, never()).persist(any(PremiumPayable.class));
    }

    @Test
    void theOfferNeedsThePolicyTheChannelThePremiumAndOnlinePayment() {
        assertTrue(service.offer().available());
        assertEquals(new BigDecimal("173"), service.offer().totalReference());
        service.settings.includedPolicyNumber = Optional.empty();
        assertFalse(service.offer().available(), "not offered before owner gate 0.7");
        service.settings.includedPolicyNumber = Optional.of("COL-DEMO-001");
        when(chargePort.available()).thenReturn(false);
        assertFalse(service.offer().available());
    }

    @Test
    void theSellerPaysTheSurchargeOnTop() {
        when(listingInspectionPort.findForInspection(listing)).thenReturn(Optional.of(new ListingInspectionSnapshot(
                listing, seller, UUID.randomUUID(), "CR", "PUBLISHED", 80000, List.of(), "CAR")));
        when(repository.openForListing(listing)).thenReturn(Optional.empty());
        when(chargePort.open(any())).thenReturn(new ChargeSnapshot(UUID.randomUUID(), ChargePurpose.INCLUDED_WARRANTY,
                UUID.randomUUID(), "PENDING", new BigDecimal("74"), "USD", "/payments/x", Instant.now()));
        assertThrows(BusinessRuleException.class, () -> service.enroll(seller,
                new CoverageRequests.EnrollIncluded(listing, new BigDecimal("70"), true)));
        CoverageViews.IncludedView view = service.enroll(seller,
                new CoverageRequests.EnrollIncluded(listing, new BigDecimal("74"), true));
        assertEquals(IncludedWarrantyStatus.PENDING_PAYMENT, view.status());
        assertEquals("/payments/x", view.checkoutUrl());
        ArgumentCaptor<ChargeRequest> charge = ArgumentCaptor.forClass(ChargeRequest.class);
        verify(chargePort).open(charge.capture());
        assertEquals(ChargePurpose.INCLUDED_WARRANTY, charge.getValue().purpose());
        assertEquals(new BigDecimal("74"), charge.getValue().amount());
    }

    @Test
    void theSaleActivatesTheCoverageForTheBuyerAndRecordsThePremium() {
        Instant saleDate = Instant.now().minus(Duration.ofDays(2));
        IncludedWarranty warranty = onSale(Instant.now().plus(Duration.ofDays(30)), UUID.randomUUID());
        listingIs(ListingStatus.SOLD);

        CoverageViews.BackofficeIncluded result = service.registerSale(warranty.getId(),
                new CoverageRequests.RegisterSale("ana@demo.cr", saleDate, 81000));

        assertEquals(IncludedWarrantyStatus.ACTIVE, result.included().status());
        assertEquals(buyer, warranty.getBuyerId());
        ArgumentCaptor<Contract> contract = ArgumentCaptor.forClass(Contract.class);
        verify(contracts).persist(contract.capture());
        assertEquals(buyer, contract.getValue().getHolderId());
        assertEquals(saleDate, contract.getValue().getStartsAt());
        assertTrue(contract.getValue().getNumber().startsWith("COL-DEMO-001-"));
        assertEquals("ENGINE:ENGINE_LEAKS", contract.getValue().getRecordedFailures(),
                "the sale inspection fixes what is preexisting");
        assertTrue(contract.getValue().isUpgradeOffered());
        ArgumentCaptor<PremiumPayable> premium = ArgumentCaptor.forClass(PremiumPayable.class);
        verify(premiums).persist(premium.capture());
        assertEquals(new BigDecimal("45"), premium.getValue().getAmount());
        assertEquals(partner, premium.getValue().getPartnerId());
        assertEquals(saleDate.plus(Duration.ofDays(15)), premium.getValue().getDueAt());
        verify(notifier).notify(eq(buyer), anyString(), anyString());
    }

    @Test
    void aSaleAfterTheCertificationEndedActivatesNothing() {
        IncludedWarranty warranty = onSale(Instant.now().minus(Duration.ofDays(3)), UUID.randomUUID());
        listingIs(ListingStatus.SOLD);
        BusinessRuleException error = assertThrows(BusinessRuleException.class, () -> service.registerSale(
                warranty.getId(), new CoverageRequests.RegisterSale("ana@demo.cr", Instant.now().minusSeconds(60), null)));
        assertEquals(CoverageErrorCodes.COVERAGE_CERTIFICATION_NOT_CURRENT, error.getCode());
        assertEquals(IncludedWarrantyStatus.EXPIRED_UNSOLD, warranty.getStatus());
        verify(premiums, never()).persist(any(PremiumPayable.class));
        verify(contracts, never()).persist(any(Contract.class));
    }

    @Test
    void theSaleMustBeRecordedOnTheListingFirst() {
        IncludedWarranty warranty = onSale(Instant.now().plus(Duration.ofDays(30)), UUID.randomUUID());
        listingIs(ListingStatus.PUBLISHED);
        BusinessRuleException error = assertThrows(BusinessRuleException.class, () -> service.registerSale(
                warranty.getId(), new CoverageRequests.RegisterSale("ana@demo.cr", Instant.now(), null)));
        assertEquals(CoverageErrorCodes.COVERAGE_LISTING_NOT_SOLD, error.getCode());
    }

    @Test
    void anExpiredCertificationWithoutSaleEndsIt() {
        UUID certification = UUID.randomUUID();
        IncludedWarranty warranty = onSale(Instant.now().minus(Duration.ofMinutes(5)), certification);
        listingIs(ListingStatus.PUBLISHED);
        when(certifications.findCurrentByListing(listing)).thenReturn(Optional.empty());

        assertTrue(service.refresh(warranty, Instant.now()));

        assertEquals(IncludedWarrantyStatus.EXPIRED_UNSOLD, warranty.getStatus());
        verify(premiums, never()).persist(any(PremiumPayable.class));
        verify(notifier).notify(eq(seller), anyString(), anyString());
    }

    @Test
    void aPaidEnrollmentGoesOnSaleWhenTheCertificationIsIssued() {
        IncludedWarranty warranty = IncludedWarranty.enroll(listing, seller, new BigDecimal("74"), "USD", 3, "2026-12");
        UUID charge = UUID.randomUUID();
        warranty.attachCharge(charge);
        warranty.markPaid(charge, Instant.now());
        listingIs(ListingStatus.PUBLISHED);
        UUID certification = UUID.randomUUID();
        Instant validUntil = Instant.now().plus(Duration.ofDays(90));
        when(certifications.findCurrentByListing(listing)).thenReturn(Optional.empty());
        assertFalse(service.refresh(warranty, Instant.now()), "keeps waiting while there is no certificate");
        when(certifications.findCurrentByListing(listing)).thenReturn(Optional.of(new CertificationSnapshot(
                certification, UUID.randomUUID(), listing, "AI_INSPECTED", "ACTIVE", Instant.now(), validUntil)));
        assertTrue(service.refresh(warranty, Instant.now()));
        assertEquals(IncludedWarrantyStatus.ON_SALE, warranty.getStatus());
        assertEquals(validUntil, warranty.getCertificationValidUntil());
    }
}
