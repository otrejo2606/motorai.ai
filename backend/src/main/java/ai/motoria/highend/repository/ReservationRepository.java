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

    public Optional<Reservation> findForUpdate(UUID id) {
        return findByIdOptional(id, LockModeType.PESSIMISTIC_WRITE);
    }

    /**
     * The reservation that holds the listing now: only an ACTIVE (paid) one. A reservation waiting for its payment
     * does not block other buyers; the first deposit paid wins and the others are refunded.
     */
    public Optional<Reservation> holding(UUID listingId) {
        return find("listingId = ?1 and status = ?2", Sort.descending("createdAt"), listingId,
                ReservationStatus.ACTIVE).firstResultOptional();
    }

    /** The buyer's reservations waiting for their payment (at most one, unique index of V104). */
    public List<Reservation> pendingOf(UUID buyerId) {
        return list("buyerId = ?1 and status = ?2", buyerId, ReservationStatus.PENDING_PAYMENT);
    }

    /** Reservations of the buyer closed without payment since a moment (cool-down before reserving again). */
    public long unpaidSince(UUID buyerId, Instant since) {
        return count("buyerId = ?1 and status = ?2 and paidAt is null and updatedAt >= ?3", buyerId,
                ReservationStatus.CANCELLED, since);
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
