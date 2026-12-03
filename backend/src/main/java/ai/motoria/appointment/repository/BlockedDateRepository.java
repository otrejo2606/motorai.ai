package ai.motoria.appointment.repository;

import ai.motoria.appointment.domain.BlockedDate;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import io.quarkus.panache.common.Parameters;
import io.quarkus.panache.common.Sort;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.List;
import java.util.UUID;

@ApplicationScoped
public class BlockedDateRepository implements PanacheRepositoryBase<BlockedDate, UUID> {

    public List<BlockedDate> listByListing(UUID listingId) {
        return list("listingId = :listingId", Sort.ascending("blockedOn"), Parameters.with("listingId", listingId));
    }

    public long deleteByListing(UUID listingId) {
        return delete("listingId = :listingId", Parameters.with("listingId", listingId));
    }
}
