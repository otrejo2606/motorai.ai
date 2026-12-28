package ai.motoria.listing.service;

import ai.motoria.common.port.ListingTrustSealPort;
import ai.motoria.listing.domain.TrustSeal;
import ai.motoria.listing.repository.ListingRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/**
 * Implementation of {@link ListingTrustSealPort} (add-sello-trust-verified): the seal computed now from the stored
 * evidence, without the critical reasons.
 */
@ApplicationScoped
public class ListingTrustSealPortAdapter implements ListingTrustSealPort {

    @Inject
    ListingRepository listingRepository;

    @Override
    @Transactional
    public Optional<TrustSealSnapshot> find(UUID listingId) {
        if (listingId == null) {
            return Optional.empty();
        }
        return listingRepository.findByIdOptional(listingId).map(listing -> {
            TrustSeal seal = listing.trustSeal(Instant.now());
            return new TrustSealSnapshot(seal.status().name(), seal.validUntil(), seal.registry().validUntil(),
                    seal.aiInspection().validUntil(), seal.mechanicalReview().validUntil(), seal.observations(),
                    seal.suspensionReasons().stream().map(Enum::name).toList(), seal.suspendedSince());
        });
    }
}
