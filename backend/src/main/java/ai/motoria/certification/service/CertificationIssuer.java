package ai.motoria.certification.service;

import ai.motoria.certification.domain.Certification;
import ai.motoria.certification.domain.CertificationLevel;
import ai.motoria.certification.event.CertificationEventProducer;
import ai.motoria.certification.repository.CertificationRepository;
import io.quarkus.logging.Log;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/**
 * Issues the certificate of an inspection closed with a level (F2 design D8). Idempotent per inspection: a redelivered
 * event does not issue a second certificate. The previous active certificate of the listing is superseded.
 */
@ApplicationScoped
public class CertificationIssuer {

    static final String OUTCOME_COMPLETED = "COMPLETED";

    @Inject
    CertificationRepository certificationRepository;

    @Inject
    CertificationEventProducer certificationEventProducer;

    @ConfigProperty(name = "motoria.certification.validity", defaultValue = "P90D")
    Duration validity;

    @Transactional
    public Optional<Certification> handleInspectionCompleted(UUID inspectionId, UUID listingId, UUID vehicleId,
                                                             String outcome, String level) {
        if (certificationRepository.findByInspection(inspectionId).isPresent()) {
            Log.infov("Certification already issued for inspection {0}", inspectionId);
            return Optional.empty();
        }
        Optional<CertificationLevel> certified = parse(level);
        if (!OUTCOME_COMPLETED.equals(outcome) || certified.isEmpty()) {
            return Optional.empty();
        }
        for (Certification previous : certificationRepository.listActiveByListing(listingId)) {
            previous.supersede();
            certificationEventProducer.certificationChanged(previous);
        }
        // Updates run after inserts in a Hibernate flush: flush now so the partial unique index sees the old one
        // superseded before the new ACTIVE row is inserted.
        certificationRepository.flush();
        Certification certification = Certification.issue(inspectionId, listingId, vehicleId, certified.get(),
                Instant.now(), validity);
        certificationRepository.persist(certification);
        certificationRepository.flush();
        certificationEventProducer.certificationChanged(certification);
        return Optional.of(certification);
    }

    static Optional<CertificationLevel> parse(String level) {
        if (level == null) {
            return Optional.empty();
        }
        try {
            return Optional.of(CertificationLevel.valueOf(level));
        } catch (IllegalArgumentException exception) {
            return Optional.empty();
        }
    }
}
