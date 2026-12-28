package ai.motoria.omniabrain.repository;

import ai.motoria.omniabrain.domain.OutboundEvent;
import ai.motoria.omniabrain.domain.OutboundStatus;
import io.quarkus.hibernate.orm.panache.PanacheQuery;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import io.quarkus.panache.common.Parameters;
import io.quarkus.panache.common.Sort;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.LockModeType;

import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@ApplicationScoped
public class OutboundEventRepository implements PanacheRepositoryBase<OutboundEvent, UUID> {

    public Optional<OutboundEvent> findByKey(String idempotencyKey) {
        return find("idempotencyKey", idempotencyKey).firstResultOptional();
    }

    public Optional<OutboundEvent> lock(UUID id) {
        return findByIdOptional(id, LockModeType.PESSIMISTIC_WRITE);
    }

    /** Events due for dispatch, skipping those another node is sending right now. */
    @SuppressWarnings("unchecked")
    public List<UUID> dueIds(Instant now, int limit) {
        List<Object> raw = getEntityManager().createNativeQuery("""
                        SELECT id FROM integration.omniabrain_outbox
                        WHERE status IN ('PENDING', 'FAILED') AND next_attempt_at <= :now
                          AND (locked_until IS NULL OR locked_until < :now)
                        ORDER BY next_attempt_at
                        FOR UPDATE SKIP LOCKED""")
                .setParameter("now", now)
                .setMaxResults(limit)
                .getResultList();
        return raw.stream().map(value -> value instanceof UUID uuid ? uuid : UUID.fromString(value.toString())).toList();
    }

    public List<OutboundEvent> sentBefore(Instant before, int limit) {
        return find("status = ?1 and sentAt < ?2", Sort.ascending("sentAt"), OutboundStatus.SENT, before)
                .page(0, limit).list();
    }

    public List<OutboundEvent> dead(int limit) {
        return find("status", Sort.ascending("updatedAt"), OutboundStatus.DEAD).page(0, limit).list();
    }

    public PanacheQuery<OutboundEvent> page(OutboundStatus status, String eventType, int page, int size) {
        StringBuilder query = new StringBuilder("1 = 1");
        Parameters parameters = new Parameters();
        if (status != null) {
            query.append(" and status = :status");
            parameters.and("status", status);
        }
        if (eventType != null && !eventType.isBlank()) {
            query.append(" and eventType = :type");
            parameters.and("type", eventType);
        }
        return find(query.toString(), Sort.descending("createdAt"), parameters).page(page, size);
    }

    public Map<OutboundStatus, Long> countByStatus() {
        Map<OutboundStatus, Long> counts = new EnumMap<>(OutboundStatus.class);
        for (OutboundStatus status : OutboundStatus.values()) {
            counts.put(status, count("status", status));
        }
        return counts;
    }

    public List<OutboundEvent> byKeysOrIds(List<String> keys, List<UUID> ids) {
        List<OutboundEvent> found = new ArrayList<>();
        if (keys != null && !keys.isEmpty()) {
            found.addAll(list("idempotencyKey in ?1", keys));
        }
        if (ids != null && !ids.isEmpty()) {
            found.addAll(list("id in ?1", ids));
        }
        return found;
    }
}
