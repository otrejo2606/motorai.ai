package ai.motoria.messaging.repository;

import ai.motoria.messaging.domain.Message;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import io.quarkus.panache.common.Parameters;
import io.quarkus.panache.common.Sort;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.LockModeType;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@ApplicationScoped
public class MessageRepository implements PanacheRepositoryBase<Message, UUID> {

    public boolean existsByWaMessageId(String waMessageId) {
        return count("waMessageId", waMessageId) > 0;
    }

    public Optional<Message> findByWaMessageIdForUpdate(String waMessageId) {
        return find("waMessageId", waMessageId).withLock(LockModeType.PESSIMISTIC_WRITE).firstResultOptional();
    }

    /**
     * The latest messages of a conversation, oldest first (timeline). Ordered by arrival at Motoria: Meta's timestamps
     * have whole seconds and would put a reply before the message it answers.
     */
    public List<Message> timeline(UUID conversationId, int limit) {
        List<Message> latest = find("conversationId = :conversation", Sort.descending("createdAt"),
                Parameters.with("conversation", conversationId)).page(0, limit).list();
        List<Message> ordered = new ArrayList<>(latest);
        Collections.reverse(ordered);
        return ordered;
    }

    public Optional<Message> last(UUID conversationId) {
        return find("conversationId = :conversation", Sort.descending("createdAt"),
                Parameters.with("conversation", conversationId)).firstResultOptional();
    }
}
