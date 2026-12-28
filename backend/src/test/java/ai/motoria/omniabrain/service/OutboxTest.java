package ai.motoria.omniabrain.service;

import ai.motoria.omniabrain.domain.AlertKind;
import ai.motoria.omniabrain.domain.IntegrationAlert;
import ai.motoria.omniabrain.domain.OutboundEvent;
import ai.motoria.omniabrain.domain.OutboundStatus;
import ai.motoria.omniabrain.integration.HttpOmniaBrainTransport;
import ai.motoria.omniabrain.integration.ManualOmniaBrainTransport;
import ai.motoria.omniabrain.integration.OmniaBrainTransport;
import ai.motoria.omniabrain.integration.SimulatorOmniaBrainTransport;
import ai.motoria.omniabrain.repository.IntegrationAlertRepository;
import ai.motoria.omniabrain.repository.OutboundEventRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** add-integracion-omniabrain D7: idempotent writes, dispatch with growing wait, DEAD with an alert. */
class OutboxTest {

    private OutboundEventRepository repository;
    private IntegrationAlertRepository alerts;
    private OmniaBrainTransports transports;
    private OmniaBrainTransport http;
    private OutboxWriter writer;
    private OutboxDispatcher dispatcher;

    @BeforeEach
    void setUp() {
        repository = mock(OutboundEventRepository.class);
        alerts = mock(IntegrationAlertRepository.class);
        transports = mock(OmniaBrainTransports.class);
        http = mock(HttpOmniaBrainTransport.class);
        when(http.name()).thenReturn("http");
        when(transports.active()).thenReturn(http);
        writer = new OutboxWriter();
        writer.repository = repository;
        writer.transports = transports;
        writer.mapper = new ObjectMapper();
        writer.log = mock(IntegrationLog.class);
        dispatcher = new OutboxDispatcher();
        dispatcher.repository = repository;
        dispatcher.alerts = alerts;
        dispatcher.transports = transports;
        dispatcher.settings = TestSettings.of(true, "http");
        dispatcher.log = mock(IntegrationLog.class);
    }

    @Test
    void theSameIdempotencyKeyIsWrittenOnce() {
        when(repository.findByKey("usage:FEATURED:p1")).thenReturn(Optional.empty());
        Optional<OutboundEvent> first = writer.enqueue("usage.reported", "usage:FEATURED:p1", "p1", Map.of("k", 1));
        assertTrue(first.isPresent());
        assertEquals(OutboundStatus.PENDING, first.get().getStatus());
        assertEquals("{\"k\":1}", first.get().getPayloadJson());

        when(repository.findByKey("usage:FEATURED:p1")).thenReturn(first);
        assertFalse(writer.enqueue("usage.reported", "usage:FEATURED:p1", "p1", Map.of("k", 1)).isPresent());
        verify(repository, org.mockito.Mockito.times(1)).persist(any(OutboundEvent.class));
    }

    @Test
    void theManualAdapterKeepsEventsForLoadingByHand() {
        ManualOmniaBrainTransport manual = new ManualOmniaBrainTransport();
        when(transports.active()).thenReturn(manual);
        when(repository.findByKey(any())).thenReturn(Optional.empty());
        OutboundEvent event = writer.enqueue("ticket.opened", "ticket:1:opened", "MOT-A-1", Map.of()).orElseThrow();
        assertEquals(OutboundStatus.MANUAL, event.getStatus());
        assertEquals("manual", event.getAdapter());
    }

    private OutboundEvent stored() {
        OutboundEvent event = OutboundEvent.create("attribution.reported", 1, "attribution:" + UUID.randomUUID(),
                "ref", "{}", "http", false, Instant.now());
        when(repository.lock(event.getId())).thenReturn(Optional.of(event));
        return event;
    }

    @Test
    void acceptedEventsAreSentAndWaitForConfirmation() {
        OutboundEvent event = stored();
        when(http.deliver(any())).thenReturn(new OmniaBrainTransport.Delivery("OB-7", false));
        assertTrue(dispatcher.dispatch(event.getId()));
        assertEquals(OutboundStatus.SENT, event.getStatus());
        assertEquals("OB-7", event.getExternalRef());
        ArgumentCaptor<OmniaBrainTransport.OutboundMessage> message =
                ArgumentCaptor.forClass(OmniaBrainTransport.OutboundMessage.class);
        verify(http).deliver(message.capture());
        assertEquals(event.getId(), message.getValue().eventId());
        assertEquals(event.getIdempotencyKey(), message.getValue().idempotencyKey());
        assertFalse(dispatcher.dispatch(event.getId()), "a sent event is not dispatched again");
    }

    @Test
    void failuresBackOffAndEndDeadWithAnAlert() {
        OutboundEvent event = stored();
        when(http.deliver(any())).thenThrow(new OmniaBrainTransport.TransportException("HTTP 503", false));
        Instant before = Instant.now();
        dispatcher.dispatch(event.getId());
        assertEquals(OutboundStatus.FAILED, event.getStatus());
        assertTrue(event.getNextAttemptAt().isAfter(before.plusSeconds(29)));
        dispatcher.dispatch(event.getId());
        assertTrue(event.getNextAttemptAt().isAfter(before.plusSeconds(59)));
        verify(alerts, never()).persist(any(IntegrationAlert.class));
        dispatcher.dispatch(event.getId());
        assertEquals(OutboundStatus.DEAD, event.getStatus());
        ArgumentCaptor<IntegrationAlert> alert = ArgumentCaptor.forClass(IntegrationAlert.class);
        verify(alerts).persist(alert.capture());
        assertEquals(AlertKind.DEAD, alert.getValue().getKind());
    }

    @Test
    void theSimulatorConfirmsAtOnce() {
        OutboundEvent event = stored();
        SimulatorOmniaBrainTransport simulator = new SimulatorOmniaBrainTransport();
        when(transports.active()).thenReturn(simulator);
        dispatcher.dispatch(event.getId());
        assertEquals(OutboundStatus.CONFIRMED, event.getStatus());
    }

    @Test
    void dailyReconciliationAlertsUnconfirmedEventsOnce() {
        DailyReconciliation reconciliation = new DailyReconciliation();
        reconciliation.outbound = repository;
        reconciliation.alerts = alerts;
        reconciliation.settings = TestSettings.of(true, "http");
        OutboundEvent sent = stored();
        sent.delivered(null, false, Instant.now().minusSeconds(25 * 3600));
        when(repository.sentBefore(any(), org.mockito.ArgumentMatchers.anyInt())).thenReturn(java.util.List.of(sent));
        when(repository.dead(org.mockito.ArgumentMatchers.anyInt())).thenReturn(java.util.List.of());
        assertEquals(1, reconciliation.run(Instant.now()));
        when(alerts.exists(AlertKind.UNCONFIRMED, sent.getId())).thenReturn(true);
        assertEquals(0, reconciliation.run(Instant.now()));
    }
}
