package ai.motoria.inspection.repository;

import ai.motoria.inspection.domain.TiveCard;
import ai.motoria.inspection.domain.TiveCardStatus;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import io.quarkus.panache.common.Page;
import io.quarkus.panache.common.Sort;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@ApplicationScoped
public class TiveCardRepository implements PanacheRepositoryBase<TiveCard, UUID> {

    /** The confirmed card of the listing (there is at most one: a newer one supersedes it). */
    public Optional<TiveCard> findConfirmed(UUID listingId) {
        return find("listingId = ?1 and status = ?2", Sort.descending("reviewedAt"), listingId, TiveCardStatus.CONFIRMED)
                .firstResultOptional();
    }

    /** The card waiting for the analyst, if any. */
    public Optional<TiveCard> findPending(UUID listingId) {
        return find("listingId = ?1 and status = ?2", Sort.descending("createdAt"), listingId,
                TiveCardStatus.PENDING_REVIEW).firstResultOptional();
    }

    /** Latest card of the listing whatever its state (the seller sees a rejection). */
    public Optional<TiveCard> findLatest(UUID listingId) {
        return find("listingId", Sort.descending("createdAt"), listingId).firstResultOptional();
    }

    public List<TiveCard> listPendingOf(UUID listingId) {
        return list("listingId = ?1 and status = ?2", listingId, TiveCardStatus.PENDING_REVIEW);
    }

    /** Backoffice queue: oldest first. */
    public List<TiveCard> page(TiveCardStatus status, int page, int size) {
        return find("status", Sort.ascending("createdAt"), status).page(Page.of(page, size)).list();
    }

    /**
     * add-marketplace-accesorios: the latest confirmed card whose confirmed plate is this one (plate without spaces or
     * dashes, upper case), for the tire warning of a car of «Mi Garaje».
     */
    public Optional<TiveCard> findConfirmedByPlate(String plateKey) {
        @SuppressWarnings("unchecked")
        List<TiveCard> cards = getEntityManager().createNativeQuery("select * from inspection.tive_card "
                        + "where status = 'CONFIRMED' and upper(replace(replace(confirmed::jsonb ->> 'plate', '-', ''), ' ', '')) = ?1 "
                        + "order by inspection_date desc nulls last, reviewed_at desc limit 1", TiveCard.class)
                .setParameter(1, plateKey).getResultList();
        return cards.stream().findFirst();
    }

    public long countByStatus(TiveCardStatus status) {
        return count("status", status);
    }
}
