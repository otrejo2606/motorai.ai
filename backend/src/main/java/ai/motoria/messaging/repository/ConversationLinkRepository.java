package ai.motoria.messaging.repository;

import ai.motoria.messaging.domain.ConversationLink;
import ai.motoria.messaging.domain.LinkKind;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import io.quarkus.panache.common.Parameters;
import io.quarkus.panache.common.Sort;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.List;
import java.util.UUID;

@ApplicationScoped
public class ConversationLinkRepository implements PanacheRepositoryBase<ConversationLink, UUID> {

    public List<ConversationLink> forConversation(UUID conversationId) {
        return find("conversationId = :conversation", Sort.descending("createdAt"),
                Parameters.with("conversation", conversationId)).list();
    }

    public boolean exists(UUID conversationId, LinkKind kind, UUID refId) {
        return count("conversationId = :conversation and kind = :kind and refId = :ref",
                Parameters.with("conversation", conversationId).and("kind", kind).and("ref", refId)) > 0;
    }

    public List<ConversationLink> byRef(LinkKind kind, UUID refId) {
        return list("kind = :kind and refId = :ref", Parameters.with("kind", kind).and("ref", refId));
    }
}
