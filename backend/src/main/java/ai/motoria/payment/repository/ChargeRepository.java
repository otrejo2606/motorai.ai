package ai.motoria.payment.repository;

import ai.motoria.common.domain.ChargePurpose;
import ai.motoria.payment.domain.Charge;
import ai.motoria.payment.domain.ChargeStatus;
import io.quarkus.hibernate.orm.panache.PanacheQuery;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import io.quarkus.panache.common.Sort;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.LockModeType;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@ApplicationScoped
public class ChargeRepository implements PanacheRepositoryBase<Charge, UUID> {

    public Optional<Charge> lock(UUID id) {
        return findByIdOptional(id, LockModeType.PESSIMISTIC_WRITE);
    }

    public List<UUID> expiredPendingIds(Instant now, int limit) {
        return find("status = ?1 and expiresAt < ?2", Sort.ascending("expiresAt"), ChargeStatus.PENDING, now)
                .page(0, limit).stream().map(Charge::getId).toList();
    }

    /**
     * Pending charges of the given providers opened before a moment and not yet past their deadline, the closest to
     * expiry first (the overdue ones are asked about when they are about to be expired).
     */
    public List<UUID> pendingIdsForReconciliation(List<String> providers, Instant openedBefore, Instant now, int limit) {
        if (providers.isEmpty()) {
            return List.of();
        }
        return find("status = ?1 and provider in ?2 and createdAt < ?3 and expiresAt >= ?4", Sort.ascending("expiresAt"),
                ChargeStatus.PENDING, providers, openedBefore, now).page(0, limit).stream().map(Charge::getId).toList();
    }

    /**
     * Closed charges (EXPIRED or FAILED) of the given providers, closed after a moment and not asked to the provider
     * since {@code askedBefore}: the ones never asked first, then the ones asked longest ago. A payment made on a form
     * signed just before the expiry still has to be found, to give the money back.
     */
    public List<UUID> closedIdsForReconciliation(List<String> providers, Instant closedAfter, Instant askedBefore,
                                                 int limit) {
        if (providers.isEmpty()) {
            return List.of();
        }
        return find("status in ?1 and provider in ?2 and closedAt > ?3 and (reconciledAt is null or reconciledAt < ?4)"
                        + " order by reconciledAt asc nulls first, closedAt asc",
                List.of(ChargeStatus.EXPIRED, ChargeStatus.FAILED), providers, closedAfter, askedBefore)
                .page(0, limit).stream().map(Charge::getId).toList();
    }

    /** Records that the provider answered «no payment» now. A bulk update: the version of the charge does not change. */
    public void markReconciled(UUID id, Instant now) {
        update("reconciledAt = ?1 where id = ?2", now, id);
    }

    /**
     * Charges whose refund in course is due (its wait after the last attempt ended) and still has attempts left, the
     * longest waiting first. A refund the provider keeps rejecting moves back with each attempt, so it cannot starve
     * the others.
     */
    public List<UUID> refundPendingIds(Instant now, int maxAttempts, int limit) {
        return find("status = ?1 and refundAttempts < ?2 and (refundNextAttemptAt is null or refundNextAttemptAt <= ?3)"
                        + " order by refundNextAttemptAt asc nulls first",
                ChargeStatus.REFUND_PENDING, maxAttempts, now).page(0, limit).stream().map(Charge::getId).toList();
    }

    public Optional<Charge> findOpen(ChargePurpose purpose, UUID referenceId) {
        return find("purpose = ?1 and referenceId = ?2 and status = ?3", purpose, referenceId, ChargeStatus.PENDING)
                .firstResultOptional();
    }

    public PanacheQuery<Charge> pageForPayer(UUID payerId, int page, int size) {
        return find("payerId", Sort.descending("createdAt"), payerId).page(page, size);
    }

    public PanacheQuery<Charge> page(ChargeStatus status, int page, int size) {
        PanacheQuery<Charge> query = status == null
                ? findAll(Sort.descending("createdAt"))
                : find("status", Sort.descending("createdAt"), status);
        return query.page(page, size);
    }
}
