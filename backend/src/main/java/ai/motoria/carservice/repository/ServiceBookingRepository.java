package ai.motoria.carservice.repository;

import ai.motoria.carservice.domain.BookingStatus;
import ai.motoria.carservice.domain.ServiceBooking;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import io.quarkus.panache.common.Page;
import io.quarkus.panache.common.Parameters;
import io.quarkus.panache.common.Sort;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.LockModeType;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Persistence only. Queries use fixed fragments with named parameters.
 */
@ApplicationScoped
public class ServiceBookingRepository implements PanacheRepositoryBase<ServiceBooking, UUID> {

    /** Average rating and number of ratings of a partner. */
    public record Rating(BigDecimal average, long count) {
    }

    /**
     * Bookings that hold a bay of the partner at some moment of [from, to): those that overlap the range, also when
     * they started before it (a service longer than one slot, or a job of several days).
     */
    public List<ServiceBooking> activeOverlapping(UUID partnerId, Instant from, Instant to, Instant now) {
        return find("partnerId = :partner and startsAt < :to and endsAt > :from and (status = :confirmed"
                        + " or (status = :pending and holdUntil > :now))",
                Parameters.with("partner", partnerId).and("from", from).and("to", to)
                        .and("confirmed", BookingStatus.CONFIRMED).and("pending", BookingStatus.PENDING_PAYMENT)
                        .and("now", now))
                .list();
    }

    /** The booking with this id, or the bookings of the purchase with this id, locked. */
    public List<ServiceBooking> ofReferenceForUpdate(UUID referenceId) {
        ServiceBooking one = findById(referenceId, LockModeType.PESSIMISTIC_WRITE);
        if (one != null) {
            return List.of(one);
        }
        return find("purchaseId", Sort.ascending("startsAt"), referenceId)
                .withLock(LockModeType.PESSIMISTIC_WRITE).list();
    }

    /** One page of the bookings of a customer, newest first (pages from 0). */
    public List<ServiceBooking> ofCustomer(UUID customerId, int page, int size) {
        return find("customerId", Sort.descending("createdAt").and("id"), customerId).page(Page.of(page, size)).list();
    }

    public long countOfCustomer(UUID customerId) {
        return count("customerId", customerId);
    }

    public List<ServiceBooking> ofPartners(Collection<UUID> partnerIds, Instant from, Instant to) {
        if (partnerIds.isEmpty()) {
            return List.of();
        }
        return list("partnerId in :partners and startsAt >= :from and startsAt < :to and status in :statuses",
                Sort.ascending("startsAt"), Parameters.with("partners", List.copyOf(partnerIds)).and("from", from)
                        .and("to", to).and("statuses", List.of(BookingStatus.CONFIRMED, BookingStatus.COMPLETED,
                                BookingStatus.NO_SHOW)));
    }

    public List<ServiceBooking> search(BookingStatus status, int page, int size) {
        if (status == null) {
            return findAll(Sort.descending("createdAt")).page(page, size).list();
        }
        return find("status", Sort.descending("createdAt"), status).page(page, size).list();
    }

    public long countSearch(BookingStatus status) {
        return status == null ? count() : count("status", status);
    }

    public List<ServiceBooking> pendingHeldBefore(Instant now) {
        return list("status = ?1 and holdUntil < ?2", BookingStatus.PENDING_PAYMENT, now);
    }

    /** Rating per partner over the bookings its customers rated. */
    public Map<UUID, Rating> ratings(Collection<UUID> partnerIds) {
        Map<UUID, Rating> result = new HashMap<>();
        if (partnerIds.isEmpty()) {
            return result;
        }
        List<Object[]> rows = getEntityManager().createQuery(
                        "select b.partnerId, avg(b.rating), count(b.rating) from ServiceBooking b"
                                + " where b.partnerId in :partners and b.rating is not null group by b.partnerId",
                        Object[].class)
                .setParameter("partners", List.copyOf(partnerIds))
                .getResultList();
        for (Object[] row : rows) {
            Double average = (Double) row[1];
            result.put((UUID) row[0], new Rating(average == null ? null
                    : BigDecimal.valueOf(average).setScale(1, java.math.RoundingMode.HALF_UP), (Long) row[2]));
        }
        return result;
    }
}
