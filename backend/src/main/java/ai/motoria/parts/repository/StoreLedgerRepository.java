package ai.motoria.parts.repository;

import ai.motoria.parts.domain.LedgerKind;
import ai.motoria.parts.domain.StoreLedgerEntry;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import io.quarkus.panache.common.Sort;
import jakarta.enterprise.context.ApplicationScoped;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@ApplicationScoped
public class StoreLedgerRepository implements PanacheRepositoryBase<StoreLedgerEntry, UUID> {

    /** Movements not yet settled accrued before an instant (the end of a closed period). */
    public List<StoreLedgerEntry> unsettledBefore(UUID storeId, Instant end) {
        return list("storeId = ?1 and settlementId is null and accruedAt < ?2", Sort.ascending("accruedAt"), storeId,
                end);
    }

    /** Stores with movements not yet settled before an instant. */
    public List<UUID> storesWithUnsettled(Instant end) {
        return getEntityManager().createQuery("select distinct e.storeId from StoreLedgerEntry e "
                        + "where e.settlementId is null and e.accruedAt < :end", UUID.class)
                .setParameter("end", end).getResultList();
    }

    public List<StoreLedgerEntry> unsettled(UUID storeId) {
        return list("storeId = ?1 and settlementId is null", Sort.ascending("accruedAt"), storeId);
    }

    public List<StoreLedgerEntry> ofSettlement(UUID settlementId) {
        return list("settlementId", Sort.ascending("accruedAt"), settlementId);
    }

    public List<StoreLedgerEntry> ofOrder(UUID orderId) {
        return list("orderId", Sort.ascending("accruedAt"), orderId);
    }

    public Optional<StoreLedgerEntry> findEntry(UUID orderId, LedgerKind kind) {
        return find("orderId = ?1 and kind = ?2", orderId, kind).firstResultOptional();
    }

    /** Pending commission of every store (backoffice summary). */
    public java.math.BigDecimal unsettledCommission() {
        java.math.BigDecimal total = getEntityManager().createQuery("select coalesce(sum(e.amount), 0) from "
                        + "StoreLedgerEntry e where e.settlementId is null and e.kind in :kinds", java.math.BigDecimal.class)
                .setParameter("kinds", List.of(LedgerKind.COMMISSION, LedgerKind.COMMISSION_REVERSAL))
                .getSingleResult();
        return total.negate();
    }
}
