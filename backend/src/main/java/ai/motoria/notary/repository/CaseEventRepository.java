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
public class CaseEventRepository implements PanacheRepositoryBase<CaseEvent, UUID> {

    public List<CaseEvent> listByTransfer(UUID transferId, int limit) {
        return find("transferId", Sort.descending("occurredAt").and("id"), transferId).page(0, limit).list();
    }

    public List<CaseEvent> listByActor(UUID transferId, String actorId, int limit) {
        return find("transferId = :transfer and actorId = :actor", Sort.descending("occurredAt").and("id"),
                Parameters.with("transfer", transferId).and("actor", actorId)).page(0, limit).list();
    }

    public long countByTransfer(UUID transferId) {
        return count("transferId", transferId);
    }

    /** Whether the same actor already left the same entry recently (views are logged once per window). */
    public boolean recent(UUID transferId, String actorId, String action, java.time.Instant since) {
        return count("transferId = :transfer and actorId = :actor and action = :action and occurredAt >= :since",
                Parameters.with("transfer", transferId).and("actor", actorId).and("action", action)
                        .and("since", since)) > 0;
    }
}
