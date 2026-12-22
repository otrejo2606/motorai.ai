package ai.motoria.highend.repository;

import ai.motoria.highend.domain.Reservation;
import ai.motoria.highend.domain.ReservationStatus;
import io.quarkus.hibernate.orm.panache.PanacheQuery;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import io.quarkus.panache.common.Parameters;
import io.quarkus.panache.common.Sort;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.LockModeType;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@ApplicationScoped
public class ReservationRepository implements PanacheRepositoryBase<Reservation, UUID> {

    static final List<ReservationStatus> HOLDING = List.of(ReservationStatus.PENDING_PAYMENT, ReservationStatus.ACTIVE);

    public Optional<Reservation> findForUpdate(UUID id) {
        return findByIdOptional(id, LockModeType.PESSIMISTIC_WRITE);
    }

    /** The reservation that holds the listing now (waiting for its payment or active), if any. */
    public Optional<Reservation> holding(UUID listingId) {
        return find("listingId = ?1 and status in ?2", Sort.descending("createdAt"), listingId, HOLDING)
                .firstResultOptional();
    }

    public List<Reservation> activeOf(Collection<UUID> listingIds) {
        return listingIds.isEmpty() ? List.of()
                : list("listingId in ?1 and status = ?2", listingIds, ReservationStatus.ACTIVE);
    }

    public List<Reservation> mine(UUID buyerId) {
        return list("buyerId", Sort.descending("createdAt"), buyerId);
    }

    public List<UUID> dueToExpire(Instant now, int max) {
        return getEntityManager().createQuery("""
                        select r.id from Reservation r where r.status = :active and r.reservedUntil <= :now
                        order by r.reservedUntil""", UUID.class)
                .setParameter("active", ReservationStatus.ACTIVE)
                .setParameter("now", now)
                .setMaxResults(max)
                .getResultList();
    }

    public PanacheQuery<Reservation> search(ReservationStatus status, int page, int size) {
        if (status == null) {
            return findAll(Sort.descending("createdAt")).page(page, size);
        }
        return find("status = :status", Sort.descending("createdAt"), Parameters.with("status", status)).page(page, size);
    }
}
