package ai.motoria.omniabrain.service;

import ai.motoria.omniabrain.domain.LogDirection;
import ai.motoria.omniabrain.domain.OutboundEvent;
import ai.motoria.omniabrain.integration.OmniaBrainEventTypes;
import ai.motoria.omniabrain.integration.OmniaBrainTransport;
import ai.motoria.omniabrain.repository.OutboundEventRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.time.Instant;
import java.util.Optional;

/**
 * Writes outbox events in the caller's transaction (design D7): the event exists if and only if the change that caused
 * it commits. A repeated idempotency key writes nothing (the same fact is reported once).
 */
@ApplicationScoped
public class OutboxWriter {

    @Inject
    OutboundEventRepository repository;

    @Inject
    OmniaBrainTransports transports;

    @Inject
    ObjectMapper mapper;

    @Inject
    IntegrationLog log;

    /** @return the new event, or empty when the key was already registered */
    @Transactional(Transactional.TxType.MANDATORY)
    public Optional<OutboundEvent> enqueue(String type, String idempotencyKey, String reference, Object data) {
        if (repository.findByKey(idempotencyKey).isPresent()) {
            return Optional.empty();
        }
        String json;
        try {
            json = mapper.writeValueAsString(data);
        } catch (JsonProcessingException exception) {
            throw new IllegalArgumentException("Event data is not serializable", exception);
        }
        OmniaBrainTransport transport = transports.active();
        OutboundEvent event = OutboundEvent.create(type, OmniaBrainEventTypes.SCHEMA_VERSION, idempotencyKey,
                reference, json, transport.name(), transport.manual(), Instant.now());
        repository.persist(event);
        log.record(LogDirection.OUTBOUND, type, event.getId().toString(), reference, event.getStatus().name(), null);
        return Optional.of(event);
    }
}
