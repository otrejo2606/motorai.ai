package ai.motoria.omniabrain.service;

import ai.motoria.common.exception.MotoriaException;
import ai.motoria.common.persistence.UniqueViolations;
import ai.motoria.omniabrain.domain.ContractSource;
import ai.motoria.omniabrain.domain.LogDirection;
import ai.motoria.omniabrain.integration.OmniaBrainEventTypes;
import ai.motoria.omniabrain.integration.OmniaBrainSignature;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.quarkus.logging.Log;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.PersistenceException;

import java.time.Instant;
import java.util.Locale;
import java.util.Map;
import java.util.NoSuchElementException;

/**
 * Inbound webhooks of OmniaBrain (design D7): signature and time window first (nothing is read before), then the
 * envelope, then the idempotent processing. Every rejection is logged with its reason and changes nothing.
 */
@ApplicationScoped
public class InboundWebhookService {

    public static final int MAX_BYTES = 256 * 1024;

    public enum Status { OK, NOT_FOUND, UNAUTHORIZED, BAD_REQUEST, CONFLICT, UNPROCESSABLE }

    public record Result(Status status, String outcome) {
    }

    @Inject
    OmniaBrainSettings settings;

    @Inject
    ObjectMapper mapper;

    @Inject
    InboundEventProcessor processor;

    @Inject
    IntegrationLog log;

    /** @param headers request headers; names are compared ignoring case */
    public Result receive(Map<String, String> headers, byte[] body) {
        return receive(headers, body, ContractSource.OMNIABRAIN);
    }

    Result receive(Map<String, String> headers, byte[] body, ContractSource source) {
        if (!settings.enabled()) {
            return new Result(Status.NOT_FOUND, "DISABLED");
        }
        if (body == null || body.length == 0 || body.length > MAX_BYTES) {
            log.recordSeparately(LogDirection.INBOUND, null, null, null, "REJECTED_INVALID", "empty or too large");
            return new Result(Status.BAD_REQUEST, "REJECTED_INVALID");
        }
        try {
            OmniaBrainSignature.verify(settings.webhookSecret().orElse(null), header(headers, settings.signatureHeader()),
                    header(headers, settings.timestampHeader()), body, Instant.now(), settings.webhookTolerance());
        } catch (OmniaBrainSignature.SignatureException exception) {
            String outcome = exception.failure() == OmniaBrainSignature.Failure.STALE ? "REJECTED_STALE"
                    : "REJECTED_SIGNATURE";
            Log.warnv("omniabrain.webhook.rejected reason={0}", exception.failure());
            log.recordSeparately(LogDirection.INBOUND, null, null, null, outcome, exception.failure().name());
            return new Result(Status.UNAUTHORIZED, outcome);
        }
        InboundEnvelope envelope;
        try {
            envelope = InboundEnvelope.parse(mapper, body);
            if (!OmniaBrainEventTypes.INBOUND.contains(envelope.type())) {
                throw new IllegalArgumentException("Unknown event type");
            }
        } catch (IllegalArgumentException exception) {
            log.recordSeparately(LogDirection.INBOUND, null, null, null, "REJECTED_INVALID", exception.getMessage());
            return new Result(Status.BAD_REQUEST, "REJECTED_INVALID");
        }
        try {
            return new Result(Status.OK, processor.process(envelope, source));
        } catch (IllegalStateException | MotoriaException exception) {
            return reject(envelope, Status.CONFLICT, "REJECTED_STATE", exception.getMessage());
        } catch (NoSuchElementException exception) {
            return reject(envelope, Status.UNPROCESSABLE, "REJECTED_UNKNOWN", exception.getMessage());
        } catch (IllegalArgumentException exception) {
            return reject(envelope, Status.BAD_REQUEST, "REJECTED_INVALID", exception.getMessage());
        } catch (PersistenceException exception) {
            if (UniqueViolations.isUniqueViolation(exception)) {
                // The same event arrived twice at the same time; the other delivery processed it.
                return new Result(Status.OK, InboundEventProcessor.DUPLICATE);
            }
            throw exception;
        }
    }

    private Result reject(InboundEnvelope envelope, Status status, String outcome, String detail) {
        Log.warnv("omniabrain.webhook.rejected event={0} type={1} outcome={2}", envelope.eventId(), envelope.type(),
                outcome);
        log.recordSeparately(LogDirection.INBOUND, envelope.type(), envelope.eventId(), null, outcome, detail);
        return new Result(status, outcome);
    }

    private static String header(Map<String, String> headers, String name) {
        String lower = name.toLowerCase(Locale.ROOT);
        for (Map.Entry<String, String> entry : headers.entrySet()) {
            if (entry.getKey() != null && entry.getKey().toLowerCase(Locale.ROOT).equals(lower)) {
                return entry.getValue();
            }
        }
        return null;
    }
}
