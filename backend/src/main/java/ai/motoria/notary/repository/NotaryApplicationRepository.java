package ai.motoria.notary.repository;

import ai.motoria.notary.domain.AlertFilter;
import ai.motoria.notary.domain.NotaryApplication;
import ai.motoria.notary.domain.NotaryStatus;
import io.quarkus.hibernate.orm.panache.PanacheQuery;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import io.quarkus.panache.common.Parameters;
import io.quarkus.panache.common.Sort;
import jakarta.enterprise.context.ApplicationScoped;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Persistence only. Queries are built from fixed fragments with named parameters (no user text in the query).
 */
@ApplicationScoped
public class NotaryApplicationRepository implements PanacheRepositoryBase<NotaryApplication, UUID> {

    public Optional<NotaryApplication> findByUser(UUID userId) {
        return find("userId", userId).firstResultOptional();
    }

    public boolean barCardTakenByOther(String barCardNumber, UUID applicationId) {
        return count("barCardNumber = :number and id <> :id and status in :statuses",
                Parameters.with("number", barCardNumber)
                        .and("id", applicationId)
                        .and("statuses", NotaryStatus.HOLDS_NUMBERS)) > 0;
    }

    public boolean dnnCodeTakenByOther(String dnnNotaryCode, UUID applicationId) {
        return count("dnnNotaryCode = :code and id <> :id and status in :statuses",
                Parameters.with("code", dnnNotaryCode)
                        .and("id", applicationId)
                        .and("statuses", NotaryStatus.HOLDS_NUMBERS)) > 0;
    }

    /**
     * @param status null for every status except DRAFT (drafts are private to the applicant)
     * @param today  date in Costa Rica used by the alert filter
     */
    public PanacheQuery<NotaryApplication> search(NotaryStatus status, AlertFilter alert, LocalDate today,
                                                  LocalDate warningLimit) {
        StringBuilder query = new StringBuilder();
        Map<String, Object> parameters = new HashMap<>();
        if (status != null) {
            query.append("status = :status");
            parameters.put("status", status);
        } else {
            query.append("status <> :draft");
            parameters.put("draft", NotaryStatus.DRAFT);
        }
        if (alert == AlertFilter.EXPIRED) {
            query.append(" and earliestExpiryOn < :today");
            parameters.put("today", today);
        } else if (alert == AlertFilter.EXPIRING_SOON) {
            query.append(" and earliestExpiryOn >= :today and earliestExpiryOn <= :limit");
            parameters.put("today", today);
            parameters.put("limit", warningLimit);
        }
        Sort sort = alert == AlertFilter.ANY
                ? Sort.ascending("submittedAt").and("updatedAt")
                : Sort.ascending("earliestExpiryOn").and("updatedAt");
        return find(query.toString(), sort, parameters);
    }

    /** ACTIVE notaries whose earliest declared expiry already passed and were not marked yet (daily job). */
    public List<NotaryApplication> listActiveLapsedNotMarked(LocalDate today) {
        return list("status = :status and earliestExpiryOn < :today and lapsedAt is null",
                Parameters.with("status", NotaryStatus.ACTIVE).and("today", today));
    }
}
