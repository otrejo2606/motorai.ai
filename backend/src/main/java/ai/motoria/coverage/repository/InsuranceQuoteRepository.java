package ai.motoria.coverage.repository;

import ai.motoria.coverage.domain.InsuranceQuote;
import ai.motoria.coverage.domain.InsuranceQuoteStatus;
import ai.motoria.coverage.domain.PartnerRequest;
import ai.motoria.coverage.domain.RequestStatus;
import io.quarkus.hibernate.orm.panache.PanacheQuery;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import io.quarkus.panache.common.Parameters;
import io.quarkus.panache.common.Sort;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.LockModeType;

import java.time.Instant;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** Persistence of the online insurance quotes (design D14). Fixed fragments with named parameters. */
@ApplicationScoped
public class InsuranceQuoteRepository implements PanacheRepositoryBase<InsuranceQuote, UUID> {

    public Optional<InsuranceQuote> findForUpdate(UUID id) {
        return findByIdOptional(id, LockModeType.PESSIMISTIC_WRITE);
    }

    public Optional<InsuranceQuote> findByCode(String code) {
        return find("code", code).firstResultOptional();
    }

    public Optional<InsuranceQuote> findByCodeForUpdate(String code) {
        return find("code", code).withLock(LockModeType.PESSIMISTIC_WRITE).firstResultOptional();
    }

    /** The quote still waiting for its options for this client and vehicle (one at a time). */
    public Optional<InsuranceQuote> findQuoting(UUID clientId, String vehicleKey) {
        return find("clientId = :client and vehicleKey = :vehicle and status = :status",
                Parameters.with("client", clientId).and("vehicle", vehicleKey)
                        .and("status", InsuranceQuoteStatus.QUOTING)).firstResultOptional();
    }

    public List<InsuranceQuote> mine(UUID clientId, int limit) {
        return find("clientId", Sort.descending("requestedAt"), clientId).page(0, limit).list();
    }

    public PanacheQuery<InsuranceQuote> tray(InsuranceQuoteStatus status) {
        Sort sort = Sort.descending("requestedAt");
        return status == null ? findAll(sort) : find("status", sort, status);
    }

    /** QUOTED whose validity passed, or QUOTING requested before {@code quotingBefore}. */
    public List<InsuranceQuote> due(Instant now, Instant quotingBefore, int limit) {
        return find("(status = :quoted and validUntil <= :now) or (status = :quoting and requestedAt <= :before)",
                Sort.ascending("requestedAt"),
                Parameters.with("quoted", InsuranceQuoteStatus.QUOTED).and("now", now)
                        .and("quoting", InsuranceQuoteStatus.QUOTING).and("before", quotingBefore))
                .withLock(LockModeType.PESSIMISTIC_WRITE).page(0, limit).list();
    }

    public Map<InsuranceQuoteStatus, Long> countByStatus() {
        Map<InsuranceQuoteStatus, Long> counts = new EnumMap<>(InsuranceQuoteStatus.class);
        for (InsuranceQuoteStatus status : InsuranceQuoteStatus.values()) {
            counts.put(status, 0L);
        }
        List<Object[]> rows = getEntityManager().createQuery(
                "select q.status, count(q) from InsuranceQuote q group by q.status", Object[].class).getResultList();
        for (Object[] row : rows) {
            counts.put((InsuranceQuoteStatus) row[0], (Long) row[1]);
        }
        return counts;
    }

    /** Chosen quotes whose formalization reached a policy (the request is ISSUED or ACTIVE: contract with evidence). */
    public long countWithPolicy() {
        return getEntityManager().createQuery("select count(q) from InsuranceQuote q, " + PartnerRequest.class.getSimpleName()
                        + " r where q.partnerRequestId = r.id and q.status = :chosen and r.status in :covered", Long.class)
                .setParameter("chosen", InsuranceQuoteStatus.CHOSEN)
                .setParameter("covered", EnumSet.of(RequestStatus.ISSUED, RequestStatus.ACTIVE))
                .getSingleResult();
    }
}
