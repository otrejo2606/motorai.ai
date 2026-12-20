package ai.motoria.coverage.repository;

import ai.motoria.coverage.domain.ClaimCase;
import ai.motoria.coverage.domain.ClaimStatus;
import io.quarkus.hibernate.orm.panache.PanacheQuery;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import io.quarkus.panache.common.Parameters;
import io.quarkus.panache.common.Sort;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.LockModeType;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@ApplicationScoped
public class ClaimCaseRepository implements PanacheRepositoryBase<ClaimCase, UUID> {

    public Optional<ClaimCase> findForUpdate(UUID id) {
        return findByIdOptional(id, LockModeType.PESSIMISTIC_WRITE);
    }

    public Optional<ClaimCase> findByCode(String code) {
        return find("code", code).firstResultOptional();
    }

    public List<ClaimCase> forBuyer(UUID buyerId) {
        return list("buyerId", Sort.descending("createdAt"), buyerId);
    }

    /** Claims tray: the most urgent target first. Without a status, every open case; {@code overdue} only the late ones. */
    public PanacheQuery<ClaimCase> tray(ClaimStatus status, boolean overdueOnly, int page, int size) {
        StringBuilder query = new StringBuilder(status == null ? "status <> :closed" : "status = :status");
        Parameters parameters = status == null ? Parameters.with("closed", ClaimStatus.CLOSED)
                : Parameters.with("status", status);
        if (overdueOnly) {
            query.append(" and overdue = true");
        }
        return find(query.toString(), Sort.by("statusDueAt", Sort.Direction.Ascending, Sort.NullPrecedence.NULLS_LAST).and("createdAt"),
                parameters).page(page, size);
    }

    /** Open cases whose target passed and that were not escalated yet (the overdue job). */
    public List<ClaimCase> lateCandidates(Instant now, int limit) {
        return find("overdue = false and statusDueAt is not null and statusDueAt < :now and status <> :closed",
                Sort.ascending("statusDueAt"), Parameters.with("now", now).and("closed", ClaimStatus.CLOSED))
                .page(0, limit).list();
    }
}
