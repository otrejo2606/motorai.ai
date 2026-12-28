package ai.motoria.promotion.repository;

import ai.motoria.promotion.domain.PromotionCredit;
import ai.motoria.promotion.domain.PromotionSource;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import io.quarkus.panache.common.Sort;
import jakarta.enterprise.context.ApplicationScoped;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@ApplicationScoped
public class PromotionCreditRepository implements PanacheRepositoryBase<PromotionCredit, UUID> {

    public List<PromotionCredit> forUser(UUID userId) {
        return list("userId", Sort.descending("createdAt"), userId);
    }

    public long countSince(UUID userId, PromotionSource source, Instant since) {
        return count("userId = ?1 and source = ?2 and createdAt >= ?3", userId, source, since);
    }

    public long countBySource(UUID userId, PromotionSource source) {
        return count("userId = ?1 and source = ?2", userId, source);
    }

    public boolean existsForReference(PromotionSource source, UUID referenceId) {
        return count("source = ?1 and referenceId = ?2", source, referenceId) > 0;
    }
}
