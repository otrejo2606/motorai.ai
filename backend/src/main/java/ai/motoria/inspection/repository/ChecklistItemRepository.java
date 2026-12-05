package ai.motoria.inspection.repository;

import ai.motoria.inspection.domain.ChecklistItem;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import io.quarkus.panache.common.Sort;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@ApplicationScoped
public class ChecklistItemRepository implements PanacheRepositoryBase<ChecklistItem, UUID> {

    public List<ChecklistItem> listActive(String countryCode) {
        return list("countryCode = ?1 and active = true", Sort.ascending("displayOrder"), countryCode);
    }

    public List<ChecklistItem> listAll(String countryCode) {
        return list("countryCode", Sort.ascending("displayOrder"), countryCode);
    }

    public Optional<ChecklistItem> findByCountryAndCode(String countryCode, String code) {
        return find("countryCode = ?1 and code = ?2", countryCode, code).firstResultOptional();
    }
}
