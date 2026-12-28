package ai.motoria.assistedsale.service;

import ai.motoria.assistedsale.domain.AssistedSale;
import ai.motoria.assistedsale.domain.AssistedSaleLead;
import ai.motoria.assistedsale.domain.AssistedSaleStatus;
import ai.motoria.assistedsale.domain.CommissionChargeStatus;
import ai.motoria.assistedsale.dto.AssistedSaleRequests;
import ai.motoria.assistedsale.dto.AssistedSaleViews;
import ai.motoria.assistedsale.repository.AssistedSaleLeadRepository;
import ai.motoria.assistedsale.repository.AssistedSaleRepository;
import ai.motoria.common.domain.ChargePurpose;
import ai.motoria.common.exception.BusinessRuleException;
import ai.motoria.common.exception.InvalidStateException;
import ai.motoria.common.exception.NotFoundException;
import ai.motoria.common.port.ChargePort;
import ai.motoria.common.port.ChargeRequest;
import ai.motoria.common.port.ChargeSnapshot;
import ai.motoria.common.port.ListingCodePort;
import ai.motoria.common.port.VerificationOrderingPort;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * add-plan-maestro-comercial D6: the seller asks accepting the current terms; the commission is fixed and charged only at
 * a confirmed closing with an attributable buyer, with the credit of a paid verification.
 */
class AssistedSaleServiceTest {

    private final AssistedSaleRepository repository = mock(AssistedSaleRepository.class);
    private final AssistedSaleLeadRepository leads = mock(AssistedSaleLeadRepository.class);
    private final ListingCodePort listings = mock(ListingCodePort.class);
    private final VerificationOrderingPort verifications = mock(VerificationOrderingPort.class);
    private final ChargePort chargePort = mock(ChargePort.class);
    private final UUID seller = UUID.randomUUID();
    private final UUID listingId = UUID.randomUUID();
    private final LocalDate today = LocalDate.now(ZoneId.of("America/Costa_Rica"));
    private AssistedSaleService service;

    @BeforeEach
    void setUp() {
        service = new AssistedSaleService();
        service.repository = repository;
        service.leads = leads;
        service.listings = listings;
        service.verifications = verifications;
        service.chargePort = chargePort;
        service.settings = settings();
    }

    static AssistedSaleSettings settings() {
        AssistedSaleSettings settings = new AssistedSaleSettings();
        settings.enabled = true;
        settings.termsVersion = "2026-12-21";
        settings.currency = "USD";
        settings.privateRate = new BigDecimal("0.01");
        settings.privateMin = new BigDecimal("100");
        settings.privateMax = new BigDecimal("500");
        settings.dealerRate = new BigDecimal("0.005");
        settings.dealerMin = new BigDecimal("75");
        settings.dealerMax = new BigDecimal("250");
        settings.attributionDays = 30;
        settings.verificationCredit = new BigDecimal("29");
        settings.usdCrcRate = new BigDecimal("505");
        return settings;
    }

    private ListingCodePort.ListingRef listing(boolean published, boolean dealer) {
        return new ListingCodePort.ListingRef(listingId, "MOT-2587", "Toyota RAV4 2019", "BCD123", published, 3, seller,
                dealer);
    }

    private AssistedSale activeSale(boolean dealer) {
        AssistedSale sale = AssistedSale.request(listingId, "MOT-2587", "Toyota RAV4 2019", seller, dealer, "BCD123",
                service.settings.terms(dealer), Instant.now());
        sale.accept("analyst", Instant.now());
        when(repository.findForUpdate(sale.getId())).thenReturn(Optional.of(sale));
        return sale;
    }

    private AssistedSaleLead lead(AssistedSale sale, LocalDate introducedOn, boolean prior) {
        AssistedSaleLead lead = AssistedSaleLead.of(sale.getId(), "Ana Comprador", "8888-7777", introducedOn, prior,
                null);
        when(leads.findByIdOptional(lead.getId())).thenReturn(Optional.of(lead));
        return lead;
    }

    private AssistedSaleRequests.Close close(String price, String currency, UUID lead, boolean priorFilePaid) {
        return new AssistedSaleRequests.Close(new BigDecimal(price), currency, "Escritura 45-2026, notario aliado",
                lead, today, priorFilePaid);
    }

    @Test
    void theSellerAsksAcceptingTheCurrentTermsOfItsKind() {
        when(listings.findById(listingId)).thenReturn(Optional.of(listing(true, true)));
        AssistedSaleViews.Sale view = service.request(seller,
                new AssistedSaleRequests.Create(listingId, "2026-12-21", true));
        assertEquals(AssistedSaleStatus.REQUESTED, view.status());
        assertEquals("DEALER", view.sellerKind());
        assertEquals(new BigDecimal("0.005"), view.rate());
        assertEquals(new BigDecimal("250"), view.maxFee());
        assertEquals("MOT-2587", view.listingCode());
        assertNull(view.leads(), "the seller does not see the buyers");
        verify(repository).persist(any(AssistedSale.class));
    }

    @Test
    void notAcceptedChangedTermsOrAnotherSellersListingAreRefused() {
        when(listings.findById(listingId)).thenReturn(Optional.of(listing(true, false)));
        assertThrows(BusinessRuleException.class, () -> service.request(seller,
                new AssistedSaleRequests.Create(listingId, "2026-12-21", false)));
        assertThrows(BusinessRuleException.class, () -> service.request(seller,
                new AssistedSaleRequests.Create(listingId, "2026-01-01", true)));
        assertThrows(NotFoundException.class, () -> service.request(UUID.randomUUID(),
                new AssistedSaleRequests.Create(listingId, "2026-12-21", true)));
        when(repository.hasOpen(listingId)).thenReturn(true);
        assertThrows(InvalidStateException.class, () -> service.request(seller,
                new AssistedSaleRequests.Create(listingId, "2026-12-21", true)));
        when(listings.findById(listingId)).thenReturn(Optional.of(listing(false, false)));
        assertThrows(BusinessRuleException.class, () -> service.request(seller,
                new AssistedSaleRequests.Create(listingId, "2026-12-21", true)));
        verify(repository, never()).persist(any(AssistedSale.class));
    }

    @Test
    void anAttributedClosingWithAPaidVerificationChargesTheCommissionMinusTheCredit() {
        AssistedSale sale = activeSale(false);
        AssistedSaleLead buyer = lead(sale, today.minusDays(10), false);
        when(verifications.paidFor(seller, "BCD123")).thenReturn(true);
        when(chargePort.available()).thenReturn(true);
        UUID chargeId = UUID.randomUUID();
        when(chargePort.open(any())).thenReturn(new ChargeSnapshot(chargeId, ChargePurpose.ASSISTED_SALE, sale.getId(),
                "PENDING", new BigDecimal("171.00"), "USD", "https://pay.example/1", Instant.now()));

        AssistedSaleViews.Sale view = service.close(sale.getId(), close("20000", "USD", buyer.getId(), false), "admin");

        ArgumentCaptor<ChargeRequest> request = ArgumentCaptor.forClass(ChargeRequest.class);
        verify(chargePort).open(request.capture());
        assertEquals(ChargePurpose.ASSISTED_SALE, request.getValue().purpose());
        assertEquals(new BigDecimal("171.00"), request.getValue().amount());
        assertEquals("USD", request.getValue().currency());
        assertEquals(seller, request.getValue().payerId());
        assertEquals(new BigDecimal("200.00"), view.grossFee());
        assertEquals(new BigDecimal("171.00"), view.commission());
        assertTrue(view.creditApplied());
        assertEquals(CommissionChargeStatus.PENDING, view.chargeStatus());
        assertEquals(chargeId, sale.getChargeId());
    }

    @Test
    void aClosingInColonesUsesTheReferenceRate() {
        AssistedSale sale = activeSale(false);
        AssistedSaleLead buyer = lead(sale, today, false);
        when(chargePort.available()).thenReturn(true);
        when(chargePort.open(any())).thenReturn(new ChargeSnapshot(UUID.randomUUID(), ChargePurpose.ASSISTED_SALE,
                sale.getId(), "PENDING", new BigDecimal("200.00"), "USD", null, Instant.now()));
        service.close(sale.getId(), close("10100000", "CRC", buyer.getId(), false), "admin");
        assertEquals(new BigDecimal("20000.00"), sale.getFinalPriceFee());
        assertEquals(new BigDecimal("505"), sale.getExchangeRate());
        assertEquals(new BigDecimal("200.00"), sale.getCommission());
    }

    @Test
    void aSaleOutsideTheServiceOrOutsideTheWindowChargesNothing() {
        AssistedSale direct = activeSale(false);
        service.close(direct.getId(), close("20000", "USD", null, true), "admin");
        assertEquals(new BigDecimal("0.00"), direct.getCommission());
        assertFalse(direct.getAttributed());

        AssistedSale late = activeSale(false);
        AssistedSaleLead old = lead(late, today.minusDays(31), false);
        service.close(late.getId(), close("20000", "USD", old.getId(), false), "admin");
        assertEquals(new BigDecimal("0.00"), late.getCommission());

        AssistedSale previous = activeSale(false);
        AssistedSaleLead known = lead(previous, today.minusDays(2), true);
        service.close(previous.getId(), close("20000", "USD", known.getId(), false), "admin");
        assertEquals(new BigDecimal("0.00"), previous.getCommission());

        verify(chargePort, never()).open(any());
    }

    @Test
    void withoutPaymentProviderTheClosingStaysAndTheChargeWaits() {
        AssistedSale sale = activeSale(true);
        AssistedSaleLead buyer = lead(sale, today, false);
        when(chargePort.available()).thenReturn(false);
        service.close(sale.getId(), close("20000", "USD", buyer.getId(), true), "admin");
        assertEquals(new BigDecimal("71.00"), sale.getCommission(), "agency 100 - 29 declared outside the portal");
        assertEquals(CommissionChargeStatus.NO_PROVIDER, sale.getChargeStatus());
        verify(chargePort, never()).open(any());
    }

    @Test
    void neverClosedWithoutAcceptedServiceNorWithABuyerOfAnotherSale() {
        AssistedSale requested = AssistedSale.request(listingId, "MOT-2587", "RAV4", seller, false, "BCD123",
                service.settings.terms(false), Instant.now());
        when(repository.findForUpdate(requested.getId())).thenReturn(Optional.of(requested));
        assertThrows(InvalidStateException.class, () -> service.close(requested.getId(),
                close("20000", "USD", null, false), "admin"));

        AssistedSale sale = activeSale(false);
        AssistedSale other = activeSale(false);
        AssistedSaleLead foreign = lead(other, today, false);
        assertThrows(NotFoundException.class, () -> service.close(sale.getId(),
                close("20000", "USD", foreign.getId(), false), "admin"));
        verify(chargePort, never()).open(any());
    }

    @Test
    void theSellerCancelsOnlyItsOwnOpenRequest() {
        AssistedSale sale = activeSale(false);
        assertThrows(NotFoundException.class, () -> service.cancelMine(UUID.randomUUID(), sale.getId(), "No"));
        AssistedSaleViews.Sale view = service.cancelMine(seller, sale.getId(), "Ya lo vendí por mi cuenta");
        assertEquals(AssistedSaleStatus.CANCELLED, view.status());
        assertEquals("Ya lo vendí por mi cuenta", view.cancelReason());
    }

    @Test
    void buyersNeedAnActiveSaleAndAValidPhone() {
        AssistedSale sale = activeSale(false);
        when(leads.listByRequest(sale.getId())).thenReturn(List.of());
        service.addLead(sale.getId(), new AssistedSaleRequests.AddLead("Ana", "8888 7777", today, false, null));
        verify(leads).persist(any(AssistedSaleLead.class));
        assertThrows(RuntimeException.class, () -> service.addLead(sale.getId(),
                new AssistedSaleRequests.AddLead("Ana", "12", today, false, null)));
        assertThrows(RuntimeException.class, () -> service.addLead(sale.getId(),
                new AssistedSaleRequests.AddLead("Ana", "88887777", today.plusDays(1), false, null)));
    }
}
