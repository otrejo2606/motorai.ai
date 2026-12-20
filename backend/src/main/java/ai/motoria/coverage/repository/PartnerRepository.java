package ai.motoria.coverage.repository;

import ai.motoria.coverage.domain.Partner;
import ai.motoria.coverage.domain.PartnerType;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import io.quarkus.panache.common.Sort;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@ApplicationScoped
public class PartnerRepository implements PanacheRepositoryBase<Partner, UUID> {

    public List<Partner> all() {
        return listAll(Sort.ascending("type").and("name"));
    }

    public List<Partner> activeOfType(PartnerType type) {
        return list("type = ?1 and active = true", Sort.ascending("name"), type);
    }

    public Optional<Partner> findByBank(UUID bankId) {
        return find("bankId", bankId).firstResultOptional();
    }
}
