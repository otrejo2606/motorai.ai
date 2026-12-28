package ai.motoria.listing.service;

import ai.motoria.common.port.ListingFairPricePort;
import ai.motoria.listing.repository.ListingRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Implementation of {@link ListingFairPricePort} owned by the listing module (add-disponibilidad-publica-precio-tarjeta).
 * The verdict is written in its own transaction, so a failure there never rolls back the fair price the ai module is
 * delivering (and its ai_inference row).
 */
@ApplicationScoped
public class ListingFairPricePortAdapter implements ListingFairPricePort {

    /** Most ids returned in one page, whatever the caller asks. */
    static final int MAX_LIMIT = 500;

    static final Set<String> POSITIONS = Set.of("BELOW", "WITHIN", "ABOVE");

    @Inject
    ListingRepository listingRepository;

    @Override
    @Transactional
    public List<UUID> listingsToRefresh(Instant checkedBefore, UUID afterId, int max) {
        if (checkedBefore == null) {
            return List.of();
        }
        return listingRepository.listFairPriceDue(checkedBefore, afterId, Math.min(Math.max(max, 1), MAX_LIMIT));
    }

    @Override
    @Transactional(Transactional.TxType.REQUIRES_NEW)
    public boolean saveVerdict(Verdict verdict) {
        if (verdict == null || verdict.listingId() == null || verdict.checkedAt() == null || verdict.price() == null
                || verdict.currency() == null) {
            return false;
        }
        String position = verdict.position() != null && POSITIONS.contains(verdict.position())
                ? verdict.position() : null;
        return listingRepository.updateFairPrice(verdict.listingId(), position, verdict.checkedAt(), verdict.price(),
                verdict.currency()) > 0;
    }
}
