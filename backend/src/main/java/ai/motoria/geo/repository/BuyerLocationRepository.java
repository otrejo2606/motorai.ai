package ai.motoria.geo.repository;

import ai.motoria.geo.domain.BuyerLocation;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.UUID;

@ApplicationScoped
public class BuyerLocationRepository implements PanacheRepositoryBase<BuyerLocation, UUID> {
}
