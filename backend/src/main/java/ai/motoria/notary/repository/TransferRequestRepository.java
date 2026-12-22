package ai.motoria.notary.repository;

import ai.motoria.notary.domain.NotaryApplication;
import ai.motoria.notary.domain.NotaryStatus;
import ai.motoria.notary.domain.TransferRequest;
import ai.motoria.notary.domain.TransferStatus;
import io.quarkus.hibernate.orm.panache.PanacheQuery;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import io.quarkus.panache.common.Page;
import io.quarkus.panache.common.Parameters;
import io.quarkus.panache.common.Sort;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.LockModeType;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

/**
 * Persistence only. Fixed query fragments with named parameters (no request text in the query).
 */
@ApplicationScoped
public class TransferRequestRepository implements PanacheRepositoryBase<TransferRequest, UUID> {

    /**
     * Reloads a transfer already loaded (and checked) with a row lock (SELECT … FOR UPDATE) held until the end of the
     * transaction: acceptances, cancellation and the payment of the expenses of one file run one after the other.
     */
    public TransferRequest lockForUpdate(TransferRequest transfer) {
        getEntityManager().refresh(transfer, LockModeType.PESSIMISTIC_WRITE);
        return transfer;
    }

    public java.util.Optional<TransferRequest> findForUpdate(UUID id) {
        return findByIdOptional(id, LockModeType.PESSIMISTIC_WRITE);
    }

    /** Any transfer of the listing that is not cancelled (unique index ux_transfer_request_listing_open). */
    public boolean listingHasOpen(UUID listingId) {
        return count("listingId = :listingId and status <> :cancelled",
                Parameters.with("listingId", listingId).and("cancelled", TransferStatus.CANCELLED)) > 0;
    }

    public PanacheQuery<TransferRequest> pageByParty(UUID userId, int page, int size) {
        return find("buyerId = :userId or sellerId = :userId", Sort.descending("createdAt").and("id"),
                Parameters.with("userId", userId))
                .page(Page.of(page, size));
    }

    public PanacheQuery<TransferRequest> pageByNotary(UUID notaryUserId, int page, int size) {
        return find("notaryUserId = :notary and status <> :requested", Sort.descending("statusChangedAt").and("id"),
                Parameters.with("notary", notaryUserId).and("requested", TransferStatus.REQUESTED))
                .page(Page.of(page, size));
    }

    public PanacheQuery<TransferRequest> pageByStatuses(Collection<TransferStatus> statuses, int page, int size) {
        return find("status in :statuses", Sort.ascending("statusChangedAt").and("id"),
                Parameters.with("statuses", statuses))
                .page(Page.of(page, size));
    }

    /** Next number of a notarial file: TR-2026-0142 (add-modulo-notarios). */
    public String nextCaseNumber(int year) {
        Number next = (Number) getEntityManager().createNativeQuery("select nextval('notary.transfer_case_seq')")
                .getSingleResult();
        return "TR-" + year + "-" + String.format("%04d", next.longValue());
    }

    /** Files of a notary, optionally of some states, the most recent change first. */
    public List<TransferRequest> listByNotary(UUID notaryUserId, Collection<TransferStatus> statuses, int limit) {
        if (statuses == null || statuses.isEmpty()) {
            return find("notaryUserId = :notary and status <> :requested", Sort.descending("statusChangedAt").and("id"),
                    Parameters.with("notary", notaryUserId).and("requested", TransferStatus.REQUESTED))
                    .page(Page.of(0, limit)).list();
        }
        return find("notaryUserId = :notary and status in :statuses", Sort.descending("statusChangedAt").and("id"),
                Parameters.with("notary", notaryUserId).and("statuses", statuses))
                .page(Page.of(0, limit)).list();
    }

    /** Transfers whose retention period ended (Ley 8968). */
    public List<TransferRequest> listRetentionExpired(java.time.LocalDate today, int limit) {
        return find("retentionUntil is not null and retentionUntil < :today", Parameters.with("today", today))
                .page(Page.of(0, limit)).list();
    }

    /** ACTIVE notaries of the country by name; the service keeps those assignable today. */
    public List<NotaryApplication> listActiveNotaries(String countryCode) {
        return getEntityManager()
                .createQuery(ACTIVE_NOTARIES, NotaryApplication.class)
                .setParameter("status", NotaryStatus.ACTIVE)
                .setParameter("country", countryCode)
                .getResultList();
    }

    private static final String ACTIVE_NOTARIES = "select a from NotaryApplication a where a.status = :status and a.countryCode = :country order by a.fullName";
}
