package ai.motoria.coverage.repository;

import ai.motoria.coverage.domain.AttributionEvent;
import ai.motoria.coverage.domain.AttributionKind;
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
}
