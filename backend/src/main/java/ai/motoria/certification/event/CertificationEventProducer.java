package ai.motoria.certification.event;

import ai.motoria.certification.domain.Certification;
import ai.motoria.certification.domain.CertificationStatus;
import ai.motoria.common.event.DomainEventPublisher;
import ai.motoria.common.event.EventType;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.time.Instant;
import java.util.UUID;

/**
 * listing.certification.completed: a certificate was issued, revoked or expired (F2 design D1). When the status is not
 * ACTIVE the listing clears its level if it still shows this certificate.
 */
@ApplicationScoped
public class CertificationEventProducer {

    private static final String MODULE = "certification";

    @Inject
    DomainEventPublisher eventPublisher;

    public void certificationChanged(Certification certification) {
        boolean active = certification.getStatus() == CertificationStatus.ACTIVE;
        eventPublisher.publish(EventType.LISTING_CERTIFICATION_COMPLETED, MODULE, certification.getListingId(),
                new ListingCertificationPayload(
                        certification.getListingId(),
                        certification.getId(),
                        certification.getInspectionId(),
                        certification.getStatus().name(),
                        active ? certification.getLevel().name() : null,
                        active ? certification.getLevel().rank() : 0,
                        active ? certification.getValidUntil() : null));
    }

    public record ListingCertificationPayload(
            UUID listingId,
            UUID certificationId,
            UUID inspectionId,
            String status,
            String level,
            int rank,
            Instant validUntil) {
    }
}
