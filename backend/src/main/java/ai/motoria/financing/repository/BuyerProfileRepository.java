package ai.motoria.financing.repository;

import ai.motoria.financing.domain.BuyerProfile;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.UUID;

@ApplicationScoped
public class BuyerProfileRepository implements PanacheRepositoryBase<BuyerProfile, UUID> {
}
