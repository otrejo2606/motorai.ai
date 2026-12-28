package ai.motoria.coverage.repository;

import ai.motoria.coverage.domain.AttributionEvent;
import ai.motoria.coverage.domain.AttributionKind;
import ai.motoria.coverage.domain.CoverageProduct;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import io.quarkus.panache.common.Sort;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@ApplicationScoped
public class AttributionEventRepository implements PanacheRepositoryBase<AttributionEvent, UUID> {

    public Optional<AttributionEvent> find(UUID requestId, AttributionKind kind) {
        return find("requestId = ?1 and kind = ?2", requestId, kind).firstResultOptional();
    }

    public List<AttributionEvent> forRequest(UUID requestId) {
        return list("requestId", Sort.ascending("occurredAt"), requestId);
    }

    public List<AttributionEvent> forPeriod(UUID partnerId, String period) {
        return list("partnerId = ?1 and period = ?2", Sort.ascending("occurredAt"), partnerId, period);
    }

    public List<UUID> partnersWithEvents(String period) {
        return getEntityManager().createQuery(
                        "select distinct e.partnerId from AttributionEvent e where e.period = :period", UUID.class)
                .setParameter("period", period).getResultList();
    }

    /** Renewals reported for requests of the product (measured apart from first policies, design D13). */
    public long countRenewals(CoverageProduct product) {
        return getEntityManager().createQuery("select count(e) from AttributionEvent e where e.kind = :kind"
                        + " and e.requestId in (select r.id from PartnerRequest r where r.product = :product)", Long.class)
                .setParameter("kind", AttributionKind.RENEWAL).setParameter("product", product).getSingleResult();
    }
}
