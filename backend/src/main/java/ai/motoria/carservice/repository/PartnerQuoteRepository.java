package ai.motoria.carservice.repository;

import ai.motoria.carservice.domain.PartnerQuote;
import ai.motoria.carservice.domain.PartnerQuoteStatus;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import io.quarkus.panache.common.Sort;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

/**
 * Persistence only.
 */
@ApplicationScoped
public class PartnerQuoteRepository implements PanacheRepositoryBase<PartnerQuote, UUID> {

    public List<PartnerQuote> ofRequest(UUID requestId) {
        return list("requestId", Sort.ascending("distanceKm"), requestId);
    }

    public List<PartnerQuote> ofRequests(Collection<UUID> requestIds) {
        if (requestIds.isEmpty()) {
            return List.of();
        }
        return list("requestId in ?1", List.copyOf(requestIds));
    }

    /** The quotes sent to these partners (the inbox of an operator), newest first. */
    public List<PartnerQuote> ofPartners(Collection<UUID> partnerIds, PartnerQuoteStatus status) {
        if (partnerIds.isEmpty()) {
            return List.of();
        }
        if (status == null) {
            return list("partnerId in ?1", Sort.descending("createdAt"), List.copyOf(partnerIds));
        }
        return list("partnerId in ?1 and status = ?2", Sort.descending("createdAt"), List.copyOf(partnerIds), status);
    }
}
