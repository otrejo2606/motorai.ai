package ai.motoria.omniabrain.service;

import ai.motoria.common.port.ExternalChargeConfirmationPort;
import ai.motoria.common.port.ExternalClaimDeskPort;
import ai.motoria.common.port.ExternalInsuranceQuotePort;
import ai.motoria.omniabrain.domain.AgencyContract;
import ai.motoria.omniabrain.domain.AgencyContractStatus;
import ai.motoria.omniabrain.domain.ContractSource;
import ai.motoria.omniabrain.domain.InboundReceipt;
import ai.motoria.omniabrain.domain.LogDirection;
import ai.motoria.omniabrain.domain.OutboundEvent;
import ai.motoria.omniabrain.domain.OutboundStatus;
import ai.motoria.omniabrain.repository.InboundReceiptRepository;
import ai.motoria.omniabrain.repository.IntegrationAlertRepository;
import ai.motoria.omniabrain.repository.OutboundEventRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** add-integracion-omniabrain D7: each inbound event once, routed to the module that owns the state. */
class InboundEventProcessorTest {

    private final ObjectMapper mapper = new ObjectMapper();
    private InboundEventProcessor processor;
    private InboundReceiptRepository receipts;
    private ExternalChargeConfirmationPort charges;
    private ExternalClaimDeskPort claimDesk;
    private ContractService contracts;
    private OutboundEventRepository outbound;

    @BeforeEach
    void setUp() {
        processor = new InboundEventProcessor();
        receipts = mock(InboundReceiptRepository.class);
        charges = mock(ExternalChargeConfirmationPort.class);
        claimDesk = mock(ExternalClaimDeskPort.class);
        contracts = mock(ContractService.class);
        outbound = mock(OutboundEventRepository.class);
        processor.receipts = receipts;
        processor.charges = charges;
        processor.claimDesk = claimDesk;
        processor.contracts = contracts;
        processor.outbound = outbound;
        processor.alerts = mock(IntegrationAlertRepository.class);
        processor.log = mock(IntegrationLog.class);
        insuranceQuotes = mock(ExternalInsuranceQuotePort.class);
        processor.insuranceQuotes = insuranceQuotes;
    }

    private ExternalInsuranceQuotePort insuranceQuotes;

    private InboundEnvelope envelope(String json) {
        return InboundEnvelope.parse(mapper, json.getBytes(StandardCharsets.UTF_8));
    }

    @Test
    void aRepeatedEventIsNotProcessedTwice() {
        when(receipts.exists("OB-1")).thenReturn(true);
        String result = processor.process(envelope("""
                {"eventId":"OB-1","type":"charge.paid","data":{"chargeId":"%s","amount":"10","currency":"CRC"}}"""
                .formatted(UUID.randomUUID())), ContractSource.OMNIABRAIN);
        assertEquals(InboundEventProcessor.DUPLICATE, result);
        verifyNoInteractions(charges);
        verify(receipts, never()).persist(any(InboundReceipt.class));
    }

    @Test
    void paidChargeCarriesAmountAndInvoice() {
        UUID chargeId = UUID.randomUUID();
        when(charges.apply(any())).thenReturn("PAID");
        String result = processor.process(envelope("""
                {"eventId":"OB-2","type":"charge.paid","data":{"chargeId":"%s","externalChargeId":"OB-CH-9",
                 "amount":"15000.00","currency":"CRC","invoiceKey":"50620122000310123456700100001010000000001100000001",
                 "invoiceUrl":"https://omniabrain.test/fe/1"}}""".formatted(chargeId)), ContractSource.OMNIABRAIN);
        assertEquals(InboundEventProcessor.PROCESSED, result);
        ArgumentCaptor<ExternalChargeConfirmationPort.ChargeEvent> event =
                ArgumentCaptor.forClass(ExternalChargeConfirmationPort.ChargeEvent.class);
        verify(charges).apply(event.capture());
        assertEquals(ExternalChargeConfirmationPort.Kind.PAID, event.getValue().kind());
        assertEquals(chargeId, event.getValue().chargeId());
        assertEquals(new BigDecimal("15000.00"), event.getValue().amount());
        assertEquals("https://omniabrain.test/fe/1", event.getValue().documentUrl());
        verify(receipts).persist(any(InboundReceipt.class));
    }

    @Test
    void paidWithoutAmountOrWithAnUnsafeLinkIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> processor.process(envelope("""
                {"eventId":"OB-3","type":"charge.paid","data":{"chargeId":"%s"}}""".formatted(UUID.randomUUID())),
                ContractSource.OMNIABRAIN));
        assertThrows(IllegalArgumentException.class, () -> processor.process(envelope("""
                {"eventId":"OB-4","type":"charge.paid","data":{"chargeId":"%s","amount":"1","currency":"CRC",
                 "invoiceUrl":"javascript:alert(1)"}}""".formatted(UUID.randomUUID())), ContractSource.OMNIABRAIN));
        verifyNoInteractions(charges);
    }

    @Test
    void invalidTransitionPropagatesSoNothingIsRecorded() {
        when(charges.apply(any())).thenThrow(new IllegalStateException("cannot fail"));
        assertThrows(IllegalStateException.class, () -> processor.process(envelope("""
                {"eventId":"OB-5","type":"charge.failed","data":{"chargeId":"%s"}}""".formatted(UUID.randomUUID())),
                ContractSource.OMNIABRAIN));
        verify(receipts, never()).persist(any(InboundReceipt.class));
    }

    @Test
    void contractStatusUpdatesTheAgencyRights() {
        UUID dealer = UUID.randomUUID();
        when(contracts.apply(eq(dealer), any(), eq(LogDirection.INBOUND), eq("OB-6"))).thenReturn(true);
        processor.process(envelope("""
                {"eventId":"OB-6","type":"contract.status_changed","occurredAt":"2026-12-20T10:00:00Z",
                 "data":{"customerReference":"%s","contractRef":"CT-77","status":"suspended","plan":"PRO",
                 "limits":{"maxListings":40},"periodEnd":"2026-12-31T23:59:59Z"}}""".formatted(dealer)),
                ContractSource.OMNIABRAIN);
        ArgumentCaptor<AgencyContract.Change> change = ArgumentCaptor.forClass(AgencyContract.Change.class);
        verify(contracts).apply(eq(dealer), change.capture(), eq(LogDirection.INBOUND), eq("OB-6"));
        assertEquals(AgencyContractStatus.SUSPENDED, change.getValue().status());
        assertEquals(40, change.getValue().maxListings());
        assertEquals(Instant.parse("2026-12-31T23:59:59Z"), change.getValue().periodEnd());
    }

    @Test
    void ticketStatusGoesToTheClaimCase() {
        processor.process(envelope("""
                {"eventId":"OB-7","type":"ticket.status_changed","data":{"caseReference":"MOT-A-12345",
                 "status":"rejected","note":"Desgaste normal","clause":"4.2"}}"""), ContractSource.OMNIABRAIN);
        ArgumentCaptor<ExternalClaimDeskPort.TicketDecision> decision =
                ArgumentCaptor.forClass(ExternalClaimDeskPort.TicketDecision.class);
        verify(claimDesk).applyTicketStatus(eq("MOT-A-12345"), eq("REJECTED"), decision.capture());
        assertEquals("4.2", decision.getValue().clause());
    }

    @Test
    void confirmationsMarkOutboundEventsConfirmed() {
        OutboundEvent sent = OutboundEvent.create("attribution.reported", 1, "attribution:1", "r", "{}", "http", false,
                Instant.now());
        sent.delivered(null, false, Instant.now());
        when(outbound.byKeysOrIds(anyList(), anyList())).thenReturn(List.of(sent));
        UUID reconciliation = UUID.randomUUID();
        processor.process(envelope("""
                {"eventId":"OB-8","type":"reconciliation.confirmed","data":{"reconciliationId":"%s",
                 "idempotencyKeys":["attribution:1"]}}""".formatted(reconciliation)), ContractSource.OMNIABRAIN);
        assertEquals(OutboundStatus.CONFIRMED, sent.getStatus());
        verify(claimDesk).reconciliationConfirmed(eq(reconciliation), any());
    }
    @Test
    void readyQuoteCarriesBrokerNexusOptionsToTheQuote() {
        String result = processor.process(envelope("""
                {"eventId":"OB-Q1","type":"insurance.quote.ready","data":{"quoteReference":"MOT-C-ABCDE",
                "externalReference":"BN-77","options":[{"insurer":"Aseguradora X","product":"Plan","annualPremium":"420000",
                "monthlyPremium":"36750","currency":"CRC","coverages":["CIVIL_LIABILITY","OWN_DAMAGE"],
                "deductible":"15 %","conditions":"Resumen","validUntil":"2027-01-05T00:00:00Z","optionId":"BN-77-1"}]}}"""),
                ContractSource.OMNIABRAIN);
        assertEquals(InboundEventProcessor.PROCESSED, result);
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<ExternalInsuranceQuotePort.QuoteOption>> options = ArgumentCaptor.forClass(List.class);
        verify(insuranceQuotes).quoteReady(eq("MOT-C-ABCDE"), eq("BN-77"), options.capture());
        ExternalInsuranceQuotePort.QuoteOption option = options.getValue().get(0);
        assertEquals(new BigDecimal("420000"), option.annualPremium());
        assertEquals(List.of("CIVIL_LIABILITY", "OWN_DAMAGE"), option.coverages());
        assertEquals(Instant.parse("2027-01-05T00:00:00Z"), option.validUntil());
        assertEquals("BN-77-1", option.externalOptionId());
    }

    @Test
    void aReadyQuoteWithoutOptionsIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> processor.process(envelope("""
                {"eventId":"OB-Q2","type":"insurance.quote.ready","data":{"quoteReference":"MOT-C-ABCDE","options":[]}}"""),
                ContractSource.OMNIABRAIN));
        verifyNoInteractions(insuranceQuotes);
    }

    @Test
    void failedQuoteIsRouted() {
        processor.process(envelope("""
                {"eventId":"OB-Q3","type":"insurance.quote.failed","data":{"quoteReference":"MOT-C-ABCDE","reason":"Sin mercado"}}"""),
                ContractSource.OMNIABRAIN);
        verify(insuranceQuotes).quoteFailed("MOT-C-ABCDE", "Sin mercado");
    }
}
