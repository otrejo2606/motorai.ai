package ai.motoria.highend.repository;

import ai.motoria.highend.domain.CollectionDocument;
import ai.motoria.highend.domain.DocumentStatus;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import io.quarkus.panache.common.Sort;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.List;
import java.util.UUID;

@ApplicationScoped
public class CollectionDocumentRepository implements PanacheRepositoryBase<CollectionDocument, UUID> {

    public List<CollectionDocument> byListing(UUID listingId) {
        return list("listingId", Sort.ascending("createdAt").and("id"), listingId);
    }

    public List<CollectionDocument> pending(int max) {
        return find("status", Sort.ascending("createdAt").and("id"), DocumentStatus.PENDING).page(0, max).list();
    }
}
