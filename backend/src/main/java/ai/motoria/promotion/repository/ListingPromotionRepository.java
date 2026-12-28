package ai.motoria.promotion.repository;

import ai.motoria.promotion.domain.ListingPromotion;
import ai.motoria.promotion.domain.PromotionStatus;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import io.quarkus.panache.common.Sort;
import jakarta.enterprise.context.ApplicationScoped;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@ApplicationScoped
public class ListingPromotionRepository implements PanacheRepositoryBase<ListingPromotion, UUID> {

    public boolean existsAwaitingPayment(UUID listingId) {
        return count("listingId = ?1 and status = ?2", listingId, PromotionStatus.AWAITING_PAYMENT) > 0;
    }

    public List<ListingPromotion> listByListing(UUID listingId) {
        return find("listingId", Sort.descending("createdAt"), listingId).list();
    }

    public List<UUID> endedActiveIds(Instant now, int limit) {
        return find("status = ?1 and endsAt <= ?2", Sort.ascending("endsAt"), PromotionStatus.ACTIVE, now)
                .page(0, limit).stream().map(ListingPromotion::getId).toList();
    }

    /** add-captacion-mercado D8: a listing gets each free placement (welcome, certification) only once. */
    public boolean existsForSource(UUID listingId, ai.motoria.promotion.domain.PromotionSource source) {
        return count("listingId = ?1 and source = ?2", listingId, source) > 0;
    }
}
