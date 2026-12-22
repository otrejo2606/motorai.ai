package ai.motoria.exchangerate.repository;

import ai.motoria.exchangerate.domain.LoadRun;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import io.quarkus.panache.common.Page;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.List;
import java.util.UUID;

@ApplicationScoped
public class LoadRunRepository implements PanacheRepositoryBase<LoadRun, UUID> {

    /** Newest first. */
    public List<LoadRun> recent(int size) {
        return find("order by startedAt desc").page(Page.ofSize(size)).list();
    }
}
