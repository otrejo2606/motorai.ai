package ai.motoria.verification.repository;

import ai.motoria.verification.domain.VerificationOrder;
import ai.motoria.verification.domain.VerificationStatus;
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
 * Persistence only. Queries use fixed fragments with named parameters.
 */
@ApplicationScoped
public class VerificationOrderRepository implements PanacheRepositoryBase<VerificationOrder, UUID> {

    public Optional<VerificationOrder> findForUpdate(UUID id) {
        return findByIdOptional(id, LockModeType.PESSIMISTIC_WRITE);
    }

    public PanacheQuery<VerificationOrder> findByRequester(UUID requesterId, int page, int size) {
        return find("requesterId = :requester", Sort.descending("createdAt"), Parameters.with("requester", requesterId))
                .page(page, size);
    }

    /** Backoffice tray: oldest first, so the order that waits the longest is on top. */
    public PanacheQuery<VerificationOrder> findByStatus(VerificationStatus status, int page, int size) {
        if (status == null) {
            return find("status in :open", Sort.ascending("createdAt"),
                    Parameters.with("open", VerificationStatus.OPEN_PAID)).page(page, size);
        }
        return find("status = :status", Sort.ascending("createdAt"), Parameters.with("status", status)).page(page, size);
    }

    public Optional<VerificationOrder> findByCode(String code) {
        return find("code", code).firstResultOptional();
    }

    public Optional<VerificationOrder> findByTokenHash(String hash) {
        return find("reportTokenHash", hash).firstResultOptional();
    }

    public long countPendingPayment(UUID requesterId) {
        return count("requesterId = ?1 and status = ?2", requesterId, VerificationStatus.PENDING_PAYMENT);
    }

    /** Whether the requester paid an order for the plate key that was not refunded (add-plan-maestro-comercial). */
    public boolean paidByPlate(UUID requesterId, String plateKey) {
        return count("requesterId = :requester and status in :statuses and replace(replace(plate, '-', ''), ' ', '') = :key",
                Parameters.with("requester", requesterId)
                        .and("statuses", List.of(VerificationStatus.PAID, VerificationStatus.IN_PROGRESS,
                                VerificationStatus.WAITING_OWNER, VerificationStatus.DELIVERED))
                        .and("key", plateKey)) > 0;
    }

    /** Delivered orders of a requester for a plate key (add-mi-garaje): dashes and spaces do not count. */
    public List<VerificationOrder> listDeliveredByPlate(UUID requesterId, String plateKey) {
        return find("requesterId = :requester and status = :status and replace(replace(plate, '-', ''), ' ', '') = :key",
                Sort.descending("deliveredAt"), Parameters.with("requester", requesterId)
                        .and("status", VerificationStatus.DELIVERED).and("key", plateKey))
                .page(0, 50).list();
    }
}
