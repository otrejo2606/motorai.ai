package ai.motoria.parts.repository;

import ai.motoria.parts.domain.PartsKit;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.List;
import java.util.UUID;

@ApplicationScoped
public class PartsKitRepository implements PanacheRepositoryBase<PartsKit, UUID> {

    public List<PartsKit> active() {
        return list("active = true order by sortOrder, name");
    }

    public List<PartsKit> all() {
        return list("order by active desc, sortOrder, name");
    }
}
