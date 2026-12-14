package ai.motoria.promotion.repository;

import ai.motoria.promotion.domain.SocialNetwork;
import ai.motoria.promotion.domain.SocialPost;
import ai.motoria.promotion.domain.SocialPostStatus;
import io.quarkus.hibernate.orm.panache.PanacheQuery;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import io.quarkus.panache.common.Parameters;
import io.quarkus.panache.common.Sort;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.List;
import java.util.UUID;

/**
 * Queries are built from fixed fragments with named parameters (no user text in the query).
 */
@ApplicationScoped
public class SocialPostRepository implements PanacheRepositoryBase<SocialPost, UUID> {

    public boolean existsForPromotion(UUID promotionId, SocialNetwork network) {
        return count("promotionId = ?1 and network = ?2", promotionId, network) > 0;
    }

    public List<UUID> pendingRenderIds(int limit) {
        return find("status", Sort.ascending("createdAt"), SocialPostStatus.PENDING_RENDER)
                .page(0, limit).stream().map(SocialPost::getId).toList();
    }

    public List<SocialPost> page(SocialPostStatus status, SocialNetwork network, int page, int size) {
        return query(status, network).page(page, size).list();
    }

    public long countMatching(SocialPostStatus status, SocialNetwork network) {
        return query(status, network).count();
    }

    private PanacheQuery<SocialPost> query(SocialPostStatus status, SocialNetwork network) {
        Sort sort = Sort.descending("createdAt");
        if (status != null && network != null) {
            return find("status = :status and network = :network", sort,
                    Parameters.with("status", status).and("network", network));
        }
        if (status != null) {
            return find("status = :status", sort, Parameters.with("status", status));
        }
        if (network != null) {
            return find("network = :network", sort, Parameters.with("network", network));
        }
        return findAll(sort);
    }
}
