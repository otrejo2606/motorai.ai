package ai.motoria.parts.repository;

import ai.motoria.parts.domain.PartBrand;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import io.quarkus.panache.common.Sort;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@ApplicationScoped
public class PartBrandRepository implements PanacheRepositoryBase<PartBrand, UUID> {

    public List<PartBrand> all() {
        return listAll(Sort.ascending("sortOrder").and("name"));
    }

    public Optional<PartBrand> bySlug(String slug) {
        return find("slug", slug).firstResultOptional();
    }
}
