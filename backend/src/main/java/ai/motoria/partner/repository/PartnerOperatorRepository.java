package ai.motoria.partner.repository;

import ai.motoria.partner.domain.PartnerOperator;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import io.quarkus.panache.common.Sort;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@ApplicationScoped
public class PartnerOperatorRepository implements PanacheRepositoryBase<PartnerOperator, UUID> {

    public Optional<PartnerOperator> findByPartnerAndUser(UUID partnerId, UUID userId) {
        return find("partnerId = ?1 and userId = ?2", partnerId, userId).firstResultOptional();
    }

    public boolean isActiveOperator(UUID partnerId, UUID userId) {
        return count("partnerId = ?1 and userId = ?2 and active = true", partnerId, userId) > 0;
    }

    public List<PartnerOperator> listByPartner(UUID partnerId) {
        return list("partnerId", Sort.ascending("createdAt"), partnerId);
    }

    public List<PartnerOperator> listActiveByUser(UUID userId) {
        return list("userId = ?1 and active = true", userId);
    }
}
