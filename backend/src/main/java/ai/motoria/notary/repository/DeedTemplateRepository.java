package ai.motoria.notary.repository;

import ai.motoria.notary.domain.*;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import io.quarkus.panache.common.Parameters;
import io.quarkus.panache.common.Sort;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Persistence only (add-modulo-notarios). Fixed query fragments with named parameters. */
@ApplicationScoped
public class DeedTemplateRepository implements PanacheRepositoryBase<DeedTemplate, UUID> {

    /** Global templates and the notary own ones. */
    public List<DeedTemplate> listVisibleTo(String countryCode, UUID notaryUserId) {
        return list("countryCode = :country and (ownerUserId is null or ownerUserId = :owner)",
                Sort.ascending("name").and("id"), Parameters.with("country", countryCode).and("owner", notaryUserId));
    }

    public List<DeedTemplate> listGlobal(String countryCode) {
        return list("countryCode = :country and ownerUserId is null", Sort.ascending("name").and("id"),
                Parameters.with("country", countryCode));
    }
}
