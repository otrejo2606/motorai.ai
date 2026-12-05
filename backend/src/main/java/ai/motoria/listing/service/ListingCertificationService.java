package ai.motoria.listing.service;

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
            return listing.applyCertification(certificationId, inspectionId, parsed.get(), validUntil);
        }
        return listing.clearCertification(certificationId);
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
