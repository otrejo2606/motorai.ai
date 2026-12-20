package ai.motoria.messaging.repository;

import ai.motoria.messaging.domain.Conversation;
import ai.motoria.messaging.domain.ConversationState;
import io.quarkus.hibernate.orm.panache.PanacheQuery;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import io.quarkus.panache.common.Parameters;
import io.quarkus.panache.common.Sort;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.LockModeType;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Persistence only. Queries use fixed fragments with named parameters. */
@ApplicationScoped
public class ConversationRepository implements PanacheRepositoryBase<Conversation, UUID> {

    public Optional<Conversation> findByWaId(String waId) {
        return find("waId", waId).firstResultOptional();
    }

    public Optional<Conversation> findByWaIdForUpdate(String waId) {
        return find("waId", waId).withLock(LockModeType.PESSIMISTIC_WRITE).firstResultOptional();
    }

    public Optional<Conversation> findForUpdate(UUID id) {
        return findByIdOptional(id, LockModeType.PESSIMISTIC_WRITE);
    }

    /** Conversations of a person: linked to their account, or opened for them as guest (the id is the requester). */
    public List<Conversation> forPerson(UUID personId) {
        return list("userId = :person or id = :person", Parameters.with("person", personId));
    }

    /**
     * Backoffice list, most recent customer message first. Each filter is optional.
     *
     * @param windowSince when not null, only conversations whose customer wrote after this instant (window open)
     */
    public PanacheQuery<Conversation> search(ConversationState state, boolean unassignedOnly, Instant windowSince,
                                             int page, int size) {
        List<String> where = new ArrayList<>();
        Parameters parameters = new Parameters();
        if (state != null) {
            where.add("state = :state");
            parameters = parameters.and("state", state);
        }
        if (unassignedOnly) {
            where.add("assignedTo is null and state = :human");
            parameters = parameters.and("human", ConversationState.HUMAN);
        }
        if (windowSince != null) {
            where.add("lastInboundAt > :since");
            parameters = parameters.and("since", windowSince);
        }
        Sort sort = Sort.descending("lastInboundAt").and("createdAt", Sort.Direction.Descending);
        PanacheQuery<Conversation> query = where.isEmpty() ? findAll(sort)
                : find(String.join(" and ", where), sort, parameters);
        return query.page(page, size);
    }
}
