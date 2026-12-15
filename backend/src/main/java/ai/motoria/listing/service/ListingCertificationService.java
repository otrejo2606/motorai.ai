package ai.motoria.listing.service;

import ai.motoria.common.signal.ListingCertifiedSignal;
import jakarta.enterprise.event.Event;
import ai.motoria.listing.domain.CertificationLevel;
import ai.motoria.listing.domain.Listing;
import ai.motoria.listing.repository.ListingRepository;
import io.quarkus.logging.Log;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/**
 * Reacts to listing.certification.completed (F2 design D1): shows an ACTIVE certificate on the listing, or clears it
 * when the certificate the listing shows was revoked, expired or superseded. Order of delivery does not matter.
 */
@ApplicationScoped
public class ListingCertificationService {

    static final String STATUS_ACTIVE = "ACTIVE";

    @Inject
    ListingRepository listingRepository;

    @Inject
    Event<ListingCertifiedSignal> listingCertifiedSignal;

    @Transactional
    public boolean apply(UUID listingId, UUID certificationId, UUID inspectionId, String status, String level,
                         Instant validUntil) {
        Optional<Listing> found = listingRepository.findByIdOptional(listingId);
        if (found.isEmpty()) {
            Log.warnv("Certification {0} for unknown listing {1}", certificationId, listingId);
            return false;
        }
        Listing listing = found.get();
        if (STATUS_ACTIVE.equals(status)) {
            Optional<CertificationLevel> parsed = parse(level);
            if (parsed.isEmpty() || validUntil == null) {
                throw new IllegalArgumentException("An ACTIVE certification needs a level and a validity");
            }
            boolean applied = listing.applyCertification(certificationId, inspectionId, parsed.get(), validUntil);
            if (applied && includesFeaturedPlacement(parsed.get())
                    && listing.getStatus() == ai.motoria.common.domain.ListingStatus.PUBLISHED) {
                // add-captacion-mercado D8: a workshop certificate includes a featured placement (once per listing).
                listingCertifiedSignal.fire(new ListingCertifiedSignal(listingId, listing.getSellerId(),
                        parsed.get().name()));
            }
            return applied;
        }
        return listing.clearCertification(certificationId);
    }

    /** Only a certificate from a partner workshop includes the placement, not the AI inspection alone. */
    static boolean includesFeaturedPlacement(CertificationLevel level) {
        return level == CertificationLevel.PARTNER_INSPECTED || level == CertificationLevel.MOTORIA_CERTIFIED;
    }

    private static Optional<CertificationLevel> parse(String level) {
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
