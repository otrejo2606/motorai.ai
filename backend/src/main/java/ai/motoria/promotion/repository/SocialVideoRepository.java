package ai.motoria.promotion.repository;

import ai.motoria.promotion.domain.SocialVideo;
import ai.motoria.promotion.domain.SocialVideoStatus;
import io.quarkus.hibernate.orm.panache.PanacheQuery;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import io.quarkus.panache.common.Parameters;
import io.quarkus.panache.common.Sort;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.LockModeType;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Videos for the social networks (add-videos-redes). Fixed query fragments with named parameters.
 */
@ApplicationScoped
public class SocialVideoRepository implements PanacheRepositoryBase<SocialVideo, UUID> {

    public List<SocialVideo> page(SocialVideoStatus status, int page, int size) {
        return query(status).page(page, size).list();
    }

    public long countMatching(SocialVideoStatus status) {
        return query(status).count();
    }

    /** The oldest queued video, locked so that two workers never take the same one. */
    public Optional<SocialVideo> nextQueued() {
        return find("status", Sort.ascending("updatedAt"), SocialVideoStatus.QUEUED)
                .withLock(LockModeType.PESSIMISTIC_WRITE).page(0, 1).firstResultOptional();
    }

    public List<SocialVideo> rendering() {
        return list("status", SocialVideoStatus.RENDERING);
    }

    private PanacheQuery<SocialVideo> query(SocialVideoStatus status) {
        Sort sort = Sort.descending("createdAt");
        return status == null ? findAll(sort) : find("status = :status", sort, Parameters.with("status", status));
    }
}
