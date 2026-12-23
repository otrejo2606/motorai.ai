package ai.motoria.carservice.repository;

import ai.motoria.carservice.domain.QuoteRequest;
import ai.motoria.carservice.domain.QuoteRequestStatus;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import io.quarkus.panache.common.Page;
import io.quarkus.panache.common.Sort;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.LockModeType;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

/**
 * Persistence only.
 */
@ApplicationScoped
public class QuoteRequestRepository implements PanacheRepositoryBase<QuoteRequest, UUID> {

    public QuoteRequest findForUpdate(UUID id) {
        return findById(id, LockModeType.PESSIMISTIC_WRITE);
    }

    /** One page of the quote requests of a customer, newest first (pages from 0). */
    public List<QuoteRequest> ofCustomer(UUID customerId, int page, int size) {
        return find("customerId", Sort.descending("createdAt").and("id"), customerId).page(Page.of(page, size)).list();
    }

    public long countOfCustomer(UUID customerId) {
        return count("customerId", customerId);
    }

    public long openOf(UUID customerId) {
        return count("customerId = ?1 and status = ?2", customerId, QuoteRequestStatus.OPEN);
    }

    public List<QuoteRequest> byIds(Collection<UUID> ids) {
        if (ids.isEmpty()) {
            return List.of();
        }
        return list("id in ?1", List.copyOf(ids));
    }

    public List<QuoteRequest> openPastDeadline(Instant deadline) {
        return list("status = ?1 and respondBy < ?2", QuoteRequestStatus.OPEN, deadline);
    }

    public List<QuoteRequest> search(QuoteRequestStatus status, int page, int size) {
        if (status == null) {
            return findAll(Sort.descending("createdAt")).page(page, size).list();
        }
        return find("status", Sort.descending("createdAt"), status).page(page, size).list();
    }

    public long countSearch(QuoteRequestStatus status) {
        return status == null ? count() : count("status", status);
    }
}
