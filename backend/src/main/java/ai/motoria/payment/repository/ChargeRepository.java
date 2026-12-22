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

    /** Pending charges of the given providers opened before a moment, the closest to expiry first. */
    public List<UUID> pendingIdsForReconciliation(List<String> providers, Instant openedBefore, int limit) {
        if (providers.isEmpty()) {
            return List.of();
        }
        return find("status = ?1 and provider in ?2 and createdAt < ?3", Sort.ascending("expiresAt"),
                ChargeStatus.PENDING, providers, openedBefore).page(0, limit).stream().map(Charge::getId).toList();
    }

    public List<UUID> refundPendingIds(int limit) {
        return find("status", Sort.ascending("updatedAt"), ChargeStatus.REFUND_PENDING)
                .page(0, limit).stream().map(Charge::getId).toList();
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
