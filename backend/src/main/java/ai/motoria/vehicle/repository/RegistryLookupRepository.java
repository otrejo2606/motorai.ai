package ai.motoria.vehicle.repository;

import ai.motoria.vehicle.domain.RegistryLookup;
import ai.motoria.vehicle.domain.RegistryLookupOutcome;
import ai.motoria.vehicle.domain.RegistryLookupPurpose;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import jakarta.enterprise.context.ApplicationScoped;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@ApplicationScoped
public class RegistryLookupRepository implements PanacheRepositoryBase<RegistryLookup, UUID> {

    /**
     * Answered calls to {@code provider} made at or after {@code since} (FOUND or NOT_FOUND: the ones the provider
     * bills). Failed calls do not consume the daily quota.
     */
    public long countAnsweredSince(String provider, Instant since) {
        return count("provider = ?1 and checkedAt >= ?2 and outcome in ?3", provider, since,
                List.of(RegistryLookupOutcome.FOUND, RegistryLookupOutcome.NOT_FOUND));
    }

    /** Calls to the registry asked by this user for {@code purpose} at or after {@code since}, whatever the outcome. */
    public long countRequestedBySince(UUID requester, RegistryLookupPurpose purpose, Instant since) {
        return count("requestedBy = ?1 and purpose = ?2 and checkedAt >= ?3", requester, purpose, since);
    }

    /** Calls to the registry for this vehicle and {@code purpose} at or after {@code since}, whoever asked. */
    public long countForVehicleSince(UUID vehicleId, RegistryLookupPurpose purpose, Instant since) {
        return count("vehicleId = ?1 and purpose = ?2 and checkedAt >= ?3", vehicleId, purpose, since);
    }
}
