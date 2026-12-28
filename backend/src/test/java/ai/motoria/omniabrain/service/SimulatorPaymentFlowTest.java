package ai.motoria.omniabrain.service;

import ai.motoria.common.domain.ChargePurpose;
import ai.motoria.common.port.ExternalClaimDeskPort;
import ai.motoria.common.port.PaidServicePort;
import ai.motoria.common.signal.ChargePaidSignal;
import ai.motoria.omniabrain.TestFields;
import ai.motoria.omniabrain.repository.InboundReceiptRepository;
import ai.motoria.omniabrain.repository.IntegrationAlertRepository;
import ai.motoria.omniabrain.repository.OutboundEventRepository;
import ai.motoria.payment.domain.Charge;
import ai.motoria.payment.domain.ChargeStatus;
import ai.motoria.payment.repository.ChargeRepository;
import ai.motoria.payment.repository.ProviderEventRepository;
import ai.motoria.payment.service.ChargeService;
import ai.motoria.payment.service.OmniaBrainChargeEvents;
import ai.motoria.payment.service.PaymentGateways;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.enterprise.event.Event;
import jakarta.enterprise.inject.Instance;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * add-integracion-omniabrain D3 and task 3.2: with the simulator, «Pagar (demo)» emits the signed «charge paid» webhook,
 * which goes through the real verification and processing: the charge is PAID, the service starts, and the payer gets
 * a clearly marked DEMO invoice.
 */
class SimulatorPaymentFlowTest {

    private OmniaBrainService omniaBrain;
    private Charge charge;
    private PaidServicePort service;
    private Event<ChargePaidSignal> paidSignal;
    private ChargeRepository chargeRepository;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        OmniaBrainSettings settings = TestSettings.of(true, "simulator");
        settings.webhookSecret = Optional.empty(); // the simulator signs with a key of the process
        ObjectMapper mapper = new ObjectMapper();

        charge = Charge.open(ChargePurpose.VERIFICATION_ORDER, UUID.randomUUID(), UUID.randomUUID(),
                new BigDecimal("15000.00"), "CRC", "Verificación BCD123", "omniabrain", Instant.now().plusSeconds(1800));
        charge.attachCheckout("SIM-CH-" + charge.getId(), "http://localhost:5173/payments/" + charge.getId());
        chargeRepository = mock(ChargeRepository.class);
        when(chargeRepository.lock(charge.getId())).thenReturn(Optional.of(charge));
        when(chargeRepository.findByIdOptional(charge.getId())).thenReturn(Optional.of(charge));

        service = mock(PaidServicePort.class);
        when(service.purpose()).thenReturn(ChargePurpose.VERIFICATION_ORDER);
        when(service.onPaid(charge.getReferenceId(), charge.getId())).thenReturn(true);
        Instance<PaidServicePort> services = mock(Instance.class);
        when(services.iterator()).thenAnswer(invocation -> List.of(service).iterator());
        paidSignal = mock(Event.class);
        ChargeService chargeService = new ChargeService();
        TestFields.set(chargeService, "chargeRepository", chargeRepository);
        TestFields.set(chargeService, "eventRepository", mock(ProviderEventRepository.class));
        TestFields.set(chargeService, "gateways", mock(PaymentGateways.class));
        TestFields.set(chargeService, "services", services);
        TestFields.set(chargeService, "paidSignal", paidSignal);
        OmniaBrainChargeEvents chargeEvents = new OmniaBrainChargeEvents();
        TestFields.set(chargeEvents, "chargeRepository", chargeRepository);
        TestFields.set(chargeEvents, "chargeService", chargeService);

        InboundEventProcessor processor = new InboundEventProcessor();
        processor.receipts = mock(InboundReceiptRepository.class);
        processor.outbound = mock(OutboundEventRepository.class);
        processor.alerts = mock(IntegrationAlertRepository.class);
        processor.charges = chargeEvents;
        processor.claimDesk = mock(ExternalClaimDeskPort.class);
        processor.contracts = mock(ContractService.class);
        processor.log = mock(IntegrationLog.class);
        InboundWebhookService webhooks = new InboundWebhookService();
        webhooks.settings = settings;
        webhooks.mapper = mapper;
        webhooks.processor = processor;
        webhooks.log = mock(IntegrationLog.class);
        OmniaBrainSimulator simulator = new OmniaBrainSimulator();
        simulator.settings = settings;
        simulator.mapper = mapper;
        simulator.webhooks = webhooks;

        omniaBrain = new OmniaBrainService();
        omniaBrain.settings = settings;
        omniaBrain.chargePort = chargeService;
        omniaBrain.simulator = simulator;
    }

    @Test
    void simulatedPaymentConfirmsTheChargeStartsTheServiceAndAttachesADemoInvoice() {
        omniaBrain.simulatePayment(charge.getId(), true);
        assertEquals(ChargeStatus.PAID, charge.getStatus());
        verify(service).onPaid(charge.getReferenceId(), charge.getId());
        verify(paidSignal).fire(any(ChargePaidSignal.class));
        assertNotNull(charge.getInvoiceKey());
        assertTrue(charge.getInvoiceKey().startsWith("DEMO-FE-"), charge.getInvoiceKey());
        assertTrue(charge.getInvoiceUrl().contains("comprobante-demo"));
    }

    @Test
    void simulatedDeclineReleasesTheServiceWithoutInvoice() {
        omniaBrain.simulatePayment(charge.getId(), false);
        assertEquals(ChargeStatus.FAILED, charge.getStatus());
        verify(service).onUnpaid(charge.getReferenceId(), charge.getId());
        verify(service, never()).onPaid(any(), any());
        assertNull(charge.getInvoiceKey());
    }
}
