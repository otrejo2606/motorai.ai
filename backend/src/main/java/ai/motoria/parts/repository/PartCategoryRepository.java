package ai.motoria.parts.repository;

import ai.motoria.parts.domain.PartCategory;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import io.quarkus.panache.common.Sort;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@ApplicationScoped
public class PartCategoryRepository implements PanacheRepositoryBase<PartCategory, UUID> {

    public List<PartCategory> ordered() {
        return listAll(Sort.ascending("sortOrder").and("code"));
    }

    public Optional<PartCategory> byCode(String code) {
        return find("code", code).firstResultOptional();
    }
}
