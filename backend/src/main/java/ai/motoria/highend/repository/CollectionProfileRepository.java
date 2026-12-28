package ai.motoria.highend.repository;

import ai.motoria.highend.domain.CollectionProfile;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.UUID;

@ApplicationScoped
public class CollectionProfileRepository implements PanacheRepositoryBase<CollectionProfile, UUID> {
}
