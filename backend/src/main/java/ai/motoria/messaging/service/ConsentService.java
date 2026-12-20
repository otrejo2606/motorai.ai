package ai.motoria.messaging.service;

import ai.motoria.messaging.domain.Consent;
import ai.motoria.messaging.domain.ConsentSource;
import ai.motoria.messaging.repository.ConsentRepository;
import io.quarkus.logging.Log;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.time.Instant;
import java.util.UUID;

/**
 * Consent to proactive WhatsApp notices (Ley 8968, add-whatsapp-asistente design D8): explicit, per number, revocable
 * at any time by writing BAJA; each change is a new row with its version and evidence.
 */
@ApplicationScoped
public class ConsentService {

    @Inject
    ConsentRepository repository;

    @Inject
    WhatsAppSettings settings;

    @Transactional
    public boolean optedIn(String waId) {
        return repository.latest(waId).map(Consent::isGranted).orElse(false);
    }

    @Transactional
    public void record(String waId, UUID userId, boolean granted, ConsentSource source, String evidence, Instant at) {
        repository.persist(Consent.record(waId, userId, granted, settings.consentVersion(), source, evidence, at));
        Log.infov("whatsapp.consent.recorded granted={0} source={1}", granted, source);
    }
}
