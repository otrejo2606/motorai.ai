package ai.motoria.omniabrain.service;

import ai.motoria.common.domain.ChargePurpose;
import ai.motoria.common.exception.BusinessRuleException;
import ai.motoria.common.port.ChargePort;
import ai.motoria.common.port.ExternalChargePort;
import ai.motoria.common.port.OmniaBrainEventsPort;
import ai.motoria.common.port.UserContactPort;
import ai.motoria.omniabrain.integration.ManualOmniaBrainTransport;
import ai.motoria.omniabrain.integration.OmniaBrainTransport;
import ai.motoria.omniabrain.integration.SimulatorOmniaBrainTransport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.startsWith;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** add-integracion-omniabrain: the port writes to the outbox only when enabled; charges depend on the adapter. */
class OmniaBrainServiceTest {

    private OmniaBrainService service;
    private OutboxWriter outbox;
    private OmniaBrainTransports transports;

    @BeforeEach
    void setUp() {
        service = new OmniaBrainService();
        outbox = mock(OutboxWriter.class);
        transports = mock(OmniaBrainTransports.class);
        service.settings = TestSettings.of(true, "manual");
        service.outbox = outbox;
        service.transports = transports;
        service.log = mock(IntegrationLog.class);
        service.contacts = mock(UserContactPort.class);
        service.chargePort = mock(ChargePort.class);
        service.simulator = mock(OmniaBrainSimulator.class);
        when(service.contacts.findContact(any())).thenReturn(Optional.empty());
        ManualOmniaBrainTransport manual = new ManualOmniaBrainTransport();
        ai.motoria.omniabrain.TestFields.set(manual, "settings", service.settings);
        when(transports.active()).thenReturn(manual);
    }

    private static OmniaBrainEventsPort.UsageReport usage() {
        return new OmniaBrainEventsPort.UsageReport("FEATURED", UUID.randomUUID(), "promo-1", 1, BigDecimal.TEN, "CRC",
                UUID.randomUUID(), Instant.now());
    }

    @Test
    void disabledIntegrationWritesNothing() {
        service.settings.enabled = false;
        service.reportUsage(usage());
        service.reportAttribution(new OmniaBrainEventsPort.AttributionReport(UUID.randomUUID(), UUID.randomUUID(), null,
                null, "CONTACT", null, BigDecimal.ONE, "USD", true, "2026-12", Instant.now()));
        service.openTicket(new OmniaBrainEventsPort.ClaimTicketData(UUID.randomUUID(), "MOT-A-1", null, "ENGINE",
                "REPORTED", false));
        verifyNoInteractions(outbox, transports);
        assertFalse(service.refundCharge(new ExternalChargePort.RefundOrder(UUID.randomUUID(), "x", BigDecimal.ONE,
                "CRC")));
        assertThrows(BusinessRuleException.class, () -> service.requestCharge(order()));
    }

    @Test
    void usageIsKeyedByKindAndReference() {
        service.reportUsage(usage());
        verify(outbox).enqueue(eq("usage.reported"), eq("usage:FEATURED:promo-1"), eq("promo-1"), any());
    }

    private static ExternalChargePort.ChargeOrder order() {
        return new ExternalChargePort.ChargeOrder(UUID.randomUUID(), ChargePurpose.VERIFICATION_ORDER,
                UUID.randomUUID(), new BigDecimal("15000.00"), "CRC", "Verificación", "http://localhost/payments/x");
    }

    @Test
    void manualChargePointsToThePortalAndIsQueuedForLoadingByHand() {
        ExternalChargePort.ChargeOrder order = order();
        ExternalChargePort.ChargeLink link = service.requestCharge(order);
        assertEquals("MAN-" + order.chargeId(), link.externalChargeId());
        assertEquals("http://localhost:5173/payments/" + order.chargeId(), link.paymentUrl());
        verify(outbox).enqueue(eq("charge.requested"), eq("charge:" + order.chargeId()), any(), any());
    }

    @Test
    void manualRefundStaysPendingUntilTheOperatorRecordsIt() {
        UUID chargeId = UUID.randomUUID();
        assertFalse(service.refundCharge(new ExternalChargePort.RefundOrder(chargeId, "MAN-x", BigDecimal.TEN, "CRC")));
        verify(outbox).enqueue(eq("charge.refund_requested"), eq("refund:" + chargeId), any(), any());
    }

    @Test
    void simulatedRefundIsAcceptedAtOnce() {
        SimulatorOmniaBrainTransport simulator = new SimulatorOmniaBrainTransport();
        ai.motoria.omniabrain.TestFields.set(simulator, "settings", TestSettings.of(true, "simulator"));
        @SuppressWarnings("unchecked")
        jakarta.enterprise.event.Event<ai.motoria.omniabrain.integration.SimulatedWebhook> events =
                mock(jakarta.enterprise.event.Event.class);
        ai.motoria.omniabrain.TestFields.set(simulator, "webhooks", events);
        when(transports.active()).thenReturn(simulator);
        assertTrue(service.refundCharge(new ExternalChargePort.RefundOrder(UUID.randomUUID(), "SIM-CH-1", BigDecimal.TEN,
                "CRC")));
        verify(events).fire(any());
    }

    @Test
    void providerFailureOnAChargeIsADependencyError() {
        OmniaBrainTransport broken = mock(OmniaBrainTransport.class);
        when(broken.requestCharge(any(), any())).thenThrow(new OmniaBrainTransport.TransportException("HTTP 500",
                false));
        when(transports.active()).thenReturn(broken);
        assertThrows(ai.motoria.common.exception.DependencyUnavailableException.class,
                () -> service.requestCharge(order()));
        verify(service.log).recordSeparately(any(), eq("charge.requested"), any(), any(), eq("FAILED"),
                startsWith("Transport"));
    }
    // ---------- add-respaldo-aliados D14: online insurance quotes for Broker Nexus ----------

    private static OmniaBrainEventsPort.InsuranceQuoteRequest quoteRequest(UUID id) {
        return new OmniaBrainEventsPort.InsuranceQuoteRequest(id, "MOT-C-ABCDE", "Corredora Demo (ficticia)",
                "BKL482", "Toyota", "Corolla", 2019, "CAR", "PRIVATE", new BigDecimal("9500000"), "CRC", "Ana Mora",
                "CEDULA", "102340567", java.time.LocalDate.of(1990, 5, 4), "SAN_JOSE", "+50688887777", "ana@demo.cr",
                java.util.List.of("CIVIL_LIABILITY", "OWN_DAMAGE"), "MEDIUM", "2026-12-COT", Instant.now(),
                Instant.now());
    }

    @Test
    void aMonthlySettlementGoesToTheOutboxAsSettlementReady() {
        UUID id = UUID.randomUUID();
        UUID applicationId = UUID.randomUUID();
        java.time.Instant at = java.time.Instant.parse("2026-11-20T15:00:00Z");
        service.reportSettlement(new OmniaBrainEventsPort.SettlementReport(id, "FINANCING", UUID.randomUUID(),
                "Banco Aurora (demo)", "2026-11", "USD", new java.math.BigDecimal("145.00"),
                java.util.List.of(new OmniaBrainEventsPort.SettlementLine("MOT-AUR7K", applicationId, at,
                        "PER_DISBURSEMENT", "DISBURSEMENT_FEE", new java.math.BigDecimal("20000.00"),
                        new java.math.BigDecimal("25.00"), new java.math.BigDecimal("145.00"))), at));
        org.mockito.ArgumentCaptor<Object> data = org.mockito.ArgumentCaptor.forClass(Object.class);
        verify(outbox).enqueue(eq("settlement.ready"), eq("settlement:" + id), eq(id.toString()), data.capture());
        @SuppressWarnings("unchecked")
        java.util.Map<String, Object> payload = (java.util.Map<String, Object>) data.getValue();
        assertEquals("2026-11", payload.get("period"));
        assertEquals("145.00", payload.get("totalAmount"));
        @SuppressWarnings("unchecked")
        java.util.List<java.util.Map<String, Object>> lines = (java.util.List<java.util.Map<String, Object>>) payload.get("lines");
        assertEquals("MOT-AUR7K", lines.get(0).get("code"));
        assertEquals("25.00", lines.get(0).get("advanceDeducted"));
    }

    @Test
    void insuranceQuoteGoesToTheOutboxKeyedByTheQuote() {
        UUID id = UUID.randomUUID();
        service.requestInsuranceQuote(quoteRequest(id));
        org.mockito.ArgumentCaptor<Object> data = org.mockito.ArgumentCaptor.forClass(Object.class);
        verify(outbox).enqueue(eq("insurance.quote.requested"), eq("insurance-quote:" + id + ":requested"),
                eq("MOT-C-ABCDE"), data.capture());
        @SuppressWarnings("unchecked")
        java.util.Map<String, Object> payload = (java.util.Map<String, Object>) data.getValue();
        assertEquals("MOT-C-ABCDE", payload.get("quoteReference"));
        assertEquals(java.util.List.of("CIVIL_LIABILITY", "OWN_DAMAGE"), payload.get("coverages"));
        @SuppressWarnings("unchecked")
        java.util.Map<String, Object> vehicle = (java.util.Map<String, Object>) payload.get("vehicle");
        assertEquals("9500000", vehicle.get("insuredValue"));
        assertEquals("2026-12-COT", payload.get("consentVersion"));
    }

    @Test
    void theChosenOptionGoesToTheOutboxOnce() {
        UUID id = UUID.randomUUID();
        service.reportInsuranceQuoteChosen(new OmniaBrainEventsPort.InsuranceQuoteChoice(id, "MOT-C-ABCDE", null,
                "SIMULATOR", "Corredora Demo (ficticia)", "Aseguradora Demo A (ficticia)", "SIM-0",
                new BigDecimal("400000.00"), new BigDecimal("35000.00"), "CRC", "MOT-ABCDE", Instant.now()));
        verify(outbox).enqueue(eq("insurance.quote.chosen"), eq("insurance-quote:" + id + ":chosen"),
                eq("MOT-C-ABCDE"), any());
    }

    @Test
    void insuranceQuotesWriteNothingWhileTheIntegrationIsOff() {
        service.settings.enabled = false;
        service.requestInsuranceQuote(quoteRequest(UUID.randomUUID()));
        verifyNoInteractions(outbox);
    }
}
