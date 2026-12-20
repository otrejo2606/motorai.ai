package ai.motoria.omniabrain.service;

import ai.motoria.common.exception.InvalidStateException;
import ai.motoria.omniabrain.domain.ContractSource;
import ai.motoria.omniabrain.domain.LogDirection;
import ai.motoria.omniabrain.integration.OmniaBrainSignature;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Map;
import java.util.NoSuchElementException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** add-integracion-omniabrain D7: signature and window first, then envelope, then idempotent processing. */
class InboundWebhookServiceTest {

    private InboundWebhookService service;
    private InboundEventProcessor processor;
    private IntegrationLog log;

    private static final String BODY = """
            {"eventId":"OB-EVT-1","type":"charge.paid","occurredAt":"2026-12-20T12:00:00Z",
             "data":{"chargeId":"6b1f7a3e-0000-4000-8000-000000000001","amount":"15000.00","currency":"CRC"}}""";

    @BeforeEach
    void setUp() {
        service = new InboundWebhookService();
        processor = mock(InboundEventProcessor.class);
        log = mock(IntegrationLog.class);
        service.settings = TestSettings.of(true, "http");
        service.mapper = new ObjectMapper();
        service.processor = processor;
        service.log = log;
    }

    private static Map<String, String> signed(String body, String secret, long timestamp) {
        return Map.of("x-omniabrain-signature", OmniaBrainSignature.sign(secret, timestamp,
                        body.getBytes(StandardCharsets.UTF_8)),
                "X-OMNIABRAIN-TIMESTAMP", Long.toString(timestamp));
    }

    private InboundWebhookService.Result receive(String body, Map<String, String> headers) {
        return service.receive(headers, body.getBytes(StandardCharsets.UTF_8));
    }

    @Test
    void validWebhookIsProcessed() {
        when(processor.process(any(), eq(ContractSource.OMNIABRAIN))).thenReturn(InboundEventProcessor.PROCESSED);
        InboundWebhookService.Result result = receive(BODY, signed(BODY, TestSettings.WEBHOOK_SECRET,
                Instant.now().getEpochSecond()));
        assertEquals(InboundWebhookService.Status.OK, result.status());
        assertEquals("PROCESSED", result.outcome());
    }

    @Test
    void invalidSignatureIsRejectedWithoutReadingAndLogged() {
        InboundWebhookService.Result result = receive(BODY, signed(BODY, "attacker-secret",
                Instant.now().getEpochSecond()));
        assertEquals(InboundWebhookService.Status.UNAUTHORIZED, result.status());
        verifyNoInteractions(processor);
        verify(log).recordSeparately(eq(LogDirection.INBOUND), isNull(), isNull(), isNull(), eq("REJECTED_SIGNATURE"),
                eq("INVALID"));
    }

    @Test
    void replayOutsideTheWindowIsRejected() {
        long old = Instant.now().minusSeconds(6 * 60).getEpochSecond();
        InboundWebhookService.Result result = receive(BODY, signed(BODY, TestSettings.WEBHOOK_SECRET, old));
        assertEquals(InboundWebhookService.Status.UNAUTHORIZED, result.status());
        assertEquals("REJECTED_STALE", result.outcome());
        verifyNoInteractions(processor);
    }

    @Test
    void withoutConfiguredKeyEverythingIsRejected() {
        service.settings.webhookSecret = java.util.Optional.empty();
        InboundWebhookService.Result result = receive(BODY, signed(BODY, TestSettings.WEBHOOK_SECRET,
                Instant.now().getEpochSecond()));
        assertEquals(InboundWebhookService.Status.UNAUTHORIZED, result.status());
        verifyNoInteractions(processor);
    }

    @Test
    void disabledIntegrationAnswersNotFoundAndTouchesNothing() {
        service.settings.enabled = false;
        InboundWebhookService.Result result = receive(BODY, signed(BODY, TestSettings.WEBHOOK_SECRET,
                Instant.now().getEpochSecond()));
        assertEquals(InboundWebhookService.Status.NOT_FOUND, result.status());
        verifyNoInteractions(processor, log);
    }

    @Test
    void unknownTypeOrBrokenEnvelopeIsBadRequest() {
        String unknown = "{\"eventId\":\"x\",\"type\":\"invoice.deleted\",\"data\":{}}";
        assertEquals(InboundWebhookService.Status.BAD_REQUEST, receive(unknown, signed(unknown,
                TestSettings.WEBHOOK_SECRET, Instant.now().getEpochSecond())).status());
        String broken = "{\"type\":\"charge.paid\"}";
        assertEquals(InboundWebhookService.Status.BAD_REQUEST, receive(broken, signed(broken,
                TestSettings.WEBHOOK_SECRET, Instant.now().getEpochSecond())).status());
        verifyNoInteractions(processor);
    }

    @Test
    void invalidTransitionIsRejectedAsConflictAndLogged() {
        when(processor.process(any(), any())).thenThrow(new IllegalStateException("A charge in status PAID cannot fail"));
        InboundWebhookService.Result result = receive(BODY, signed(BODY, TestSettings.WEBHOOK_SECRET,
                Instant.now().getEpochSecond()));
        assertEquals(InboundWebhookService.Status.CONFLICT, result.status());
        assertEquals("REJECTED_STATE", result.outcome());
        verify(log).recordSeparately(eq(LogDirection.INBOUND), eq("charge.paid"), eq("OB-EVT-1"), isNull(),
                eq("REJECTED_STATE"), anyString());

        org.mockito.Mockito.doThrow(new InvalidStateException("X", "invalid")).when(processor).process(any(), any());
        assertEquals(InboundWebhookService.Status.CONFLICT, receive(BODY, signed(BODY, TestSettings.WEBHOOK_SECRET,
                Instant.now().getEpochSecond())).status());
    }

    @Test
    void unknownReferenceIsUnprocessable() {
        when(processor.process(any(), any())).thenThrow(new NoSuchElementException("Unknown charge"));
        assertEquals(InboundWebhookService.Status.UNPROCESSABLE, receive(BODY, signed(BODY,
                TestSettings.WEBHOOK_SECRET, Instant.now().getEpochSecond())).status());
        verify(log, never()).record(any(), any(), any(), any(), any(), any());
    }
}
