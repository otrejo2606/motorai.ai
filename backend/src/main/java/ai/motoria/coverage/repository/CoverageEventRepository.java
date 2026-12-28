package ai.motoria.coverage.repository;

import ai.motoria.coverage.domain.CoverageEvent;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import io.quarkus.panache.common.Sort;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

@ApplicationScoped
public class CoverageEventRepository implements PanacheRepositoryBase<CoverageEvent, UUID> {

    public List<CoverageEvent> forSubject(UUID subjectId) {
        return list("subjectId", Sort.ascending("occurredAt"), subjectId);
    }

    public List<CoverageEvent> forSubjects(Collection<UUID> subjectIds) {
        return subjectIds.isEmpty() ? List.of() : list("subjectId in ?1", Sort.ascending("occurredAt"), subjectIds);
    }
}
