package ai.motoria.parts.repository;

import ai.motoria.common.domain.TireSize;
import ai.motoria.parts.domain.OfferStatus;
import ai.motoria.parts.domain.PartOffer;
import ai.motoria.parts.domain.StoreStatus;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import io.quarkus.panache.common.Page;
import io.quarkus.panache.common.Sort;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.LockModeType;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@ApplicationScoped
public class PartOfferRepository implements PanacheRepositoryBase<PartOffer, UUID> {

    /** Active products of some categories whose store is active (the marketplace filters and counts in memory). */
    public List<PartOffer> active(Collection<String> categories) {
        return list("category in ?1 and status = ?2 and storeId in (select s.id from PartsStore s where s.status = ?3)",
                categories, OfferStatus.ACTIVE, StoreStatus.ACTIVE);
    }

    /** Active products of every category whose store is active (home, «Para su carro» and text search). */
    public List<PartOffer> allActive() {
        return list("status = ?1 and storeId in (select s.id from PartsStore s where s.status = ?2)",
                OfferStatus.ACTIVE, StoreStatus.ACTIVE);
    }

    /** Active tires of a size whose store is active. */
    public List<PartOffer> activeTires(TireSize size) {
        return list("status = ?1 and tire.width = ?2 and tire.profile = ?3 and tire.rim = ?4 "
                        + "and storeId in (select s.id from PartsStore s where s.status = ?5)",
                OfferStatus.ACTIVE, size.width(), size.profile(), size.rim(), StoreStatus.ACTIVE);
    }

    /** Sizes with active tires (width, profile, rim), for the selectors. */
    public List<Object[]> activeSizes() {
        return getEntityManager().createQuery("select distinct o.tire.width, o.tire.profile, o.tire.rim from PartOffer o "
                        + "where o.tire.width is not null and o.status = :status", Object[].class)
                .setParameter("status", OfferStatus.ACTIVE).getResultList();
    }

    /** Active products per category (for the category grid). */
    public List<Object[]> countActiveByCategory() {
        return getEntityManager().createQuery("select o.category, count(o) from PartOffer o where o.status = :status "
                        + "and o.storeId in (select s.id from PartsStore s where s.status = :active) group by o.category",
                Object[].class).setParameter("status", OfferStatus.ACTIVE).setParameter("active", StoreStatus.ACTIVE)
                .getResultList();
    }

    /**
     * Reads the product again with a row lock ({@code SELECT ... FOR UPDATE}) before its stock changes: two orders (or
     * an order and a cancellation) of the same product wait for each other and each one decides on the current stock,
     * instead of one of them failing at commit with a version conflict.
     */
    public void lockForStock(PartOffer offer) {
        getEntityManager().refresh(offer, LockModeType.PESSIMISTIC_WRITE);
    }

    public List<PartOffer> ofStore(UUID storeId) {
        return list("storeId", Sort.descending("updatedAt"), storeId);
    }

    public Optional<PartOffer> bySku(UUID storeId, String sku) {
        return find("storeId = ?1 and sku = ?2", storeId, sku).firstResultOptional();
    }

    /** Backoffice: newest first, filters optional. */
    public List<PartOffer> search(UUID storeId, OfferStatus status, boolean sponsoredOnly, String category, int page,
                                  int size) {
        return query(storeId, status, sponsoredOnly, category).page(Page.of(page, size)).list();
    }

    public long countSearch(UUID storeId, OfferStatus status, boolean sponsoredOnly, String category) {
        return query(storeId, status, sponsoredOnly, category).count();
    }

    private io.quarkus.hibernate.orm.panache.PanacheQuery<PartOffer> query(UUID storeId, OfferStatus status,
                                                                         boolean sponsoredOnly, String category) {
        StringBuilder where = new StringBuilder("1 = 1");
        java.util.Map<String, Object> params = new java.util.HashMap<>();
        if (storeId != null) {
            where.append(" and storeId = :store");
            params.put("store", storeId);
        }
        if (status != null) {
            where.append(" and status = :status");
            params.put("status", status);
        }
        if (category != null) {
            where.append(" and category = :category");
            params.put("category", category);
        }
        if (sponsoredOnly) {
            where.append(" and sponsoredFrom is not null");
        }
        return find(where.toString(), Sort.descending("updatedAt"), params);
    }
}
