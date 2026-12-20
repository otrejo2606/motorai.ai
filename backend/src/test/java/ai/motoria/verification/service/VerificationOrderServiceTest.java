package ai.motoria.verification.service;

import ai.motoria.common.domain.ChargePurpose;
import ai.motoria.common.exception.BusinessRuleException;
import ai.motoria.common.exception.InvalidRequestException;
import ai.motoria.common.exception.InvalidStateException;
import ai.motoria.common.exception.NotFoundException;
import ai.motoria.common.port.ChargePort;
import ai.motoria.common.port.ChargeRequest;
import ai.motoria.common.port.ChargeSnapshot;
import ai.motoria.common.port.NotificationPort;
import ai.motoria.common.port.PartnerPublicSnapshot;
import ai.motoria.common.port.PartnerSchedulingPort;
import ai.motoria.common.port.VehicleRegistryPort;
import ai.motoria.verification.domain.ReportTokens;
import ai.motoria.verification.domain.VerificationLevel;
import ai.motoria.verification.domain.VerificationOrder;
import ai.motoria.verification.domain.VerificationStatus;
import ai.motoria.verification.domain.VerificationVerdict;
import ai.motoria.verification.dto.VerificationRequests;
import ai.motoria.verification.dto.VerificationViews;
import ai.motoria.verification.exception.VerificationErrorCodes;
import ai.motoria.verification.repository.VerificationOrderRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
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
 * add-orden-verificacion: price from configuration, payment first, consent for the in-person review, delivery rules,
 * refund path and the public report by token.
 */
class VerificationOrderServiceTest {

    private final VerificationOrderRepository repository = mock(VerificationOrderRepository.class);
    private final ChargePort chargePort = mock(ChargePort.class);
    private final VehicleRegistryPort registry = mock(VehicleRegistryPort.class);
    private final PartnerSchedulingPort partners = mock(PartnerSchedulingPort.class);
    private final NotificationPort notifications = mock(NotificationPort.class);
    private final UUID requester = UUID.randomUUID();
    private VerificationOrderService service;
    private VerificationPayments payments;

    @BeforeEach
    void setUp() {
        service = new VerificationOrderService();
        service.repository = repository;
        service.chargePort = chargePort;
        service.vehicleRegistryPort = registry;
        service.partnerPort = partners;
        service.notificationPort = notifications;
        VerificationSettings settings = new VerificationSettings();
        settings.basicPrice = Optional.of(new BigDecimal("29"));
        settings.fullPrice = Optional.of(new BigDecimal("99"));
        settings.currency = "USD";
        settings.country = "CR";
        settings.consentVersion = "2026-12";
        settings.reportLinkValidity = Duration.ofDays(30);
        settings.maxPendingPerUser = 3;
        service.settings = settings;
        payments = new VerificationPayments();
        payments.repository = repository;
        when(chargePort.available()).thenReturn(true);
        when(chargePort.open(any())).thenAnswer(invocation -> {
            ChargeRequest request = invocation.getArgument(0);
            return new ChargeSnapshot(UUID.randomUUID(), request.purpose(), request.referenceId(), "PENDING",
                    request.amount(), request.currency(), "/payments/x", Instant.now().plusSeconds(1800));
        });
    }

    private VerificationRequests.CreateOrder request(VerificationLevel level, String price, boolean consent) {
        return new VerificationRequests.CreateOrder(" bcd 123 ", "https://otro-sitio.example/anuncio/9", level,
                new BigDecimal(price), "Ana Mora", "+506 8888-0000", "ana@example.com", consent);
    }

    @Test
    void anOrderWaitsForPaymentWithThePriceFromTheConfiguration() {
        VerificationViews.Order order = service.create(requester, request(VerificationLevel.BASIC, "29.00", false));

        ArgumentCaptor<ChargeRequest> charge = ArgumentCaptor.forClass(ChargeRequest.class);
        verify(chargePort).open(charge.capture());
        assertEquals(ChargePurpose.VERIFICATION_ORDER, charge.getValue().purpose());
        assertEquals(0, new BigDecimal("29").compareTo(charge.getValue().amount()));
        assertEquals("USD", charge.getValue().currency());
        assertEquals(VerificationStatus.PENDING_PAYMENT, order.status());
        assertEquals("BCD123", order.plate());
        assertTrue(order.code().matches("^VER-[A-Z0-9]{5}$"));
        assertEquals("/payments/x", order.checkoutUrl());
    }

    @Test
    void aDifferentPriceIsRejected() {
        BusinessRuleException error = assertThrows(BusinessRuleException.class,
                () -> service.create(requester, request(VerificationLevel.FULL, "29", true)));
        assertEquals(VerificationErrorCodes.VERIFICATION_PRICE_MISMATCH, error.getCode());
        verify(chargePort, never()).open(any());
    }

    @Test
    void withoutPaymentProviderNothingIsOffered() {
        when(chargePort.available()).thenReturn(false);

        assertFalse(service.offers().available());
        BusinessRuleException error = assertThrows(BusinessRuleException.class,
                () -> service.create(requester, request(VerificationLevel.BASIC, "29", false)));
        assertEquals(VerificationErrorCodes.VERIFICATION_NOT_AVAILABLE, error.getCode());
    }

    @Test
    void theFullEvaluationNeedsTheOwnerConsent() {
        BusinessRuleException error = assertThrows(BusinessRuleException.class,
                () -> service.create(requester, request(VerificationLevel.FULL, "99", false)));
        assertEquals(VerificationErrorCodes.VERIFICATION_OWNER_CONSENT_REQUIRED, error.getCode());
    }

    @Test
    void badPlatesAndLinksAreRejected() {
        VerificationRequests.CreateOrder plate = new VerificationRequests.CreateOrder("ab", null,
                VerificationLevel.BASIC, new BigDecimal("29"), "Ana", "88880000", null, false);
        VerificationRequests.CreateOrder link = new VerificationRequests.CreateOrder("BCD123", "javascript:alert(1)",
                VerificationLevel.BASIC, new BigDecimal("29"), "Ana", "88880000", null, false);

        assertEquals(VerificationErrorCodes.VERIFICATION_INVALID_PLATE,
                assertThrows(InvalidRequestException.class, () -> service.create(requester, plate)).getCode());
        assertEquals(VerificationErrorCodes.VERIFICATION_INVALID_LINK,
                assertThrows(InvalidRequestException.class, () -> service.create(requester, link)).getCode());
    }

    @Test
    void tooManyUnpaidOrdersAreRefused() {
        when(repository.countPendingPayment(requester)).thenReturn(3L);

        assertEquals(VerificationErrorCodes.VERIFICATION_TOO_MANY_OPEN, assertThrows(BusinessRuleException.class,
                () -> service.create(requester, request(VerificationLevel.BASIC, "29", false))).getCode());
    }

    private VerificationOrder stored(VerificationLevel level) {
        VerificationOrder order = VerificationOrder.create("VER-ABC23", requester, "CR", "BCD123", null, level,
                new BigDecimal(level == VerificationLevel.FULL ? "99" : "29"), "USD", "Ana", "88880000", null,
                level == VerificationLevel.FULL, "2026-12");
        order.attachCharge(UUID.randomUUID());
        when(repository.findForUpdate(order.getId())).thenReturn(Optional.of(order));
        when(repository.findByIdOptional(order.getId())).thenReturn(Optional.of(order));
        return order;
    }

    @Test
    void paymentUnlocksTheOrderAndALatePaymentIsRefunded() {
        VerificationOrder order = stored(VerificationLevel.BASIC);

        assertTrue(payments.onPaid(order.getId(), order.getChargeId()));
        assertEquals(VerificationStatus.PAID, order.getStatus());

        VerificationOrder cancelled = stored(VerificationLevel.BASIC);
        service.cancelMine(requester, cancelled.getId());
        assertFalse(payments.onPaid(cancelled.getId(), cancelled.getChargeId()),
                "the payment module refunds a payment for a cancelled order");

        VerificationOrder expired = stored(VerificationLevel.BASIC);
        payments.onUnpaid(expired.getId(), expired.getChargeId());
        assertEquals(VerificationStatus.CANCELLED, expired.getStatus());
    }

    @Test
    void anotherPersonsOrderIsNotFound() {
        VerificationOrder order = stored(VerificationLevel.BASIC);

        assertThrows(NotFoundException.class, () -> service.getMine(UUID.randomUUID(), order.getId()));
    }

    @Test
    void deliveryNeedsTheResultsAndNotifiesTheRequester() {
        VerificationOrder order = stored(VerificationLevel.FULL);
        payments.onPaid(order.getId(), order.getChargeId());
        service.start(order.getId(), "analyst");

        BusinessRuleException missing = assertThrows(BusinessRuleException.class, () -> service.deliver(order.getId()));
        assertEquals(VerificationErrorCodes.VERIFICATION_NOT_DELIVERABLE, missing.getCode());

        UUID partnerId = UUID.randomUUID();
        when(partners.findPartner(partnerId)).thenReturn(Optional.of(
                new PartnerPublicSnapshot(partnerId, "Taller Central", "WORKSHOP", "SAN_JOSE")));
        service.assignPartner(order.getId(), partnerId);
        order.recordRegistry(UUID.randomUUID(), "DATA", Instant.now());
        service.saveResults(order.getId(), new VerificationRequests.SaveResults("Sin daños", "Motor sano",
                "Recomendado", VerificationVerdict.NO_FINDINGS));
        VerificationViews.BackofficeOrder delivered = service.deliver(order.getId());

        assertEquals(VerificationStatus.DELIVERED, delivered.status());
        assertEquals("Taller Central", delivered.partnerName());
        assertNull(delivered.missingForDelivery());
        verify(notifications).notify(eq(requester), eq(NotificationPort.NotificationType.VERIFICATION_ORDER),
                anyString(), anyString(), eq("/mis-verificaciones"));
    }

    @Test
    void anUnknownPartnerCannotBeAssigned() {
        VerificationOrder order = stored(VerificationLevel.FULL);

        assertThrows(NotFoundException.class, () -> service.assignPartner(order.getId(), UUID.randomUUID()));
    }

    @Test
    void anInvalidTransitionIsAConflict() {
        VerificationOrder order = stored(VerificationLevel.BASIC);

        InvalidStateException error = assertThrows(InvalidStateException.class, () -> service.start(order.getId(), "x"));
        assertEquals(VerificationErrorCodes.VERIFICATION_INVALID_STATE, error.getCode());
    }

    @Test
    void refundClosesTheOrderAndGivesThePaymentBack() {
        VerificationOrder order = stored(VerificationLevel.FULL);
        payments.onPaid(order.getId(), order.getChargeId());

        service.refund(order.getId(), "El propietario no aceptó");

        assertEquals(VerificationStatus.REFUNDED, order.getStatus());
        verify(chargePort).refundPaid(eq(order.getChargeId()), anyString());
    }

    @Test
    void theSharedReportOpensOnlyWithAValidToken() {
        VerificationOrder order = stored(VerificationLevel.BASIC);
        payments.onPaid(order.getId(), order.getChargeId());
        order.start("analyst", Instant.now());
        order.recordRegistry(UUID.randomUUID(), "NO_DATA", Instant.now());
        order.saveResults("Fotos sin hallazgos", null, "Sin hallazgos", VerificationVerdict.NO_FINDINGS);
        order.deliver(Instant.now());

        VerificationViews.ShareLink link = service.share(requester, order.getId());
        assertEquals("/informe/" + link.token(), link.path());
        when(repository.findByTokenHash(ReportTokens.hash(link.token()))).thenReturn(Optional.of(order));

        VerificationViews.Report report = service.sharedReport(link.token());
        assertEquals("VER-ABC23", report.code());
        assertEquals("NO_DATA", report.registry().answer());

        assertThrows(NotFoundException.class, () -> service.sharedReport("not-a-token"));
        assertThrows(NotFoundException.class, () -> service.sharedReport(ReportTokens.newToken()));
        service.revokeShare(requester, order.getId());
        assertThrows(NotFoundException.class, () -> service.sharedReport(link.token()));
    }
}
