package ai.motoria.parts.repository;

import ai.motoria.parts.domain.OrderStatus;
import ai.motoria.parts.domain.PartsOrder;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import io.quarkus.panache.common.Page;
import io.quarkus.panache.common.Sort;
import jakarta.enterprise.context.ApplicationScoped;

import java.time.Instant;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@ApplicationScoped
public class PartsOrderRepository implements PanacheRepositoryBase<PartsOrder, UUID> {

    /** The order locked for update (payment callbacks and jobs). */
    public java.util.Optional<PartsOrder> findForUpdate(UUID id) {
        return java.util.Optional.ofNullable(findById(id, jakarta.persistence.LockModeType.PESSIMISTIC_WRITE));
    }

    public List<PartsOrder> ofBuyer(UUID buyerId) {
        return list("buyerId", Sort.descending("createdAt"), buyerId);
    }

    public List<PartsOrder> ofStore(UUID storeId, Collection<OrderStatus> statuses) {
        if (statuses == null || statuses.isEmpty()) {
            return find("storeId = ?1 and status <> ?2", Sort.descending("createdAt"), storeId,
                    OrderStatus.PENDING_PAYMENT).page(Page.ofSize(200)).list();
        }
        return list("storeId = ?1 and status in ?2", Sort.descending("createdAt"), storeId, statuses);
    }

    /** Paid or reserved orders whose store did not confirm in time. */
    public List<PartsOrder> unconfirmedBefore(Instant now) {
        return list("status in ?1 and confirmBy <= ?2", List.of(OrderStatus.PAID, OrderStatus.RESERVED), now);
    }

    /** Delivered orders whose return window closed without an open return. */
    public List<PartsOrder> returnWindowClosed(Instant now) {
        return list("status = ?1 and returnRequestedAt is null and returnUntil <= ?2", OrderStatus.DELIVERED, now);
    }

    /** Units sold per offer since a moment (completed or delivered), for «Más vendido». */
    public Map<UUID, Long> soldSince(Instant since) {
        Map<UUID, Long> sold = new HashMap<>();
        getEntityManager().createQuery("select i.offerId, sum(i.quantity) from PartsOrder o join o.items i "
                        + "where o.status in :statuses and o.createdAt >= :since group by i.offerId", Object[].class)
                .setParameter("statuses", List.of(OrderStatus.DELIVERED, OrderStatus.COMPLETED))
                .setParameter("since", since).getResultList()
                .forEach(row -> sold.put((UUID) row[0], ((Number) row[1]).longValue()));
        return sold;
    }

    public List<PartsOrder> search(UUID storeId, OrderStatus status, int page, int size) {
        return query(storeId, status).page(Page.of(page, size)).list();
    }

    public long countSearch(UUID storeId, OrderStatus status) {
        return query(storeId, status).count();
    }

    public long countByStatus(Collection<OrderStatus> statuses) {
        return count("status in ?1", statuses);
    }

    private io.quarkus.hibernate.orm.panache.PanacheQuery<PartsOrder> query(UUID storeId, OrderStatus status) {
        StringBuilder where = new StringBuilder("1 = 1");
        Map<String, Object> params = new HashMap<>();
        if (storeId != null) {
            where.append(" and storeId = :store");
            params.put("store", storeId);
        }
        if (status != null) {
            where.append(" and status = :status");
            params.put("status", status);
        }
        return find(where.toString(), Sort.descending("createdAt"), params);
    }

    /**
     * Serialises the order checks of one buyer until the transaction ends (Postgres advisory lock), so two orders
     * placed at the same time cannot both pass the open-order limits.
     */
    public void lockBuyer(UUID buyerId) {
        getEntityManager().createNativeQuery("select pg_advisory_xact_lock(hashtextextended(:key, 0))")
                .setParameter("key", "parts-buyer:" + buyerId).getSingleResult();
    }

    /** Open orders to pay at the store of a buyer (reserved or confirmed), in every store or in one (storeId). */
    public long openInStore(UUID buyerId, UUID storeId) {
        List<OrderStatus> open = List.of(OrderStatus.RESERVED, OrderStatus.CONFIRMED);
        return storeId == null
                ? count("buyerId = ?1 and paymentMode = ?2 and status in ?3", buyerId,
                        ai.motoria.parts.domain.PaymentMode.IN_STORE, open)
                : count("buyerId = ?1 and paymentMode = ?2 and status in ?3 and storeId = ?4", buyerId,
                        ai.motoria.parts.domain.PaymentMode.IN_STORE, open, storeId);
    }

    /** Orders a store cancelled after confirming them since a moment (a signal the backoffice watches). */
    public long cancelledAfterConfirm(UUID storeId, Instant since) {
        return count("storeId = ?1 and storeCancelledAt is not null and storeCancelledAt >= ?2", storeId, since);
    }

    /** The orders of a purchase of several stores, locked (one charge pays or closes them all). */
    public List<PartsOrder> ofPurchaseForUpdate(UUID purchaseId) {
        return find("purchaseId = ?1", Sort.ascending("createdAt"), purchaseId)
                .withLock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE).list();
    }

    public List<PartsOrder> byIds(Collection<UUID> ids) {
        return ids.isEmpty() ? List.of() : list("id in ?1", ids);
    }
}
