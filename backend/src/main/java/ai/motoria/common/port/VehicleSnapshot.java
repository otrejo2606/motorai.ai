package ai.motoria.common.port;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Read model of a vehicle for other modules. Owner attributes are never included.
 *
 * @param status              REGISTRY_PENDING, REGISTRY_IN_REVIEW, REGISTRY_VERIFIED or REGISTRY_REJECTED
 * @param registryDataVisible false when the registry data was left out ({@link #withoutRegistryData()})
 */
public record VehicleSnapshot(
        UUID id,
        String countryCode,
        String plate,
        String status,
        boolean transferBlocked,
        String transferBlockReason,
        Instant registryCheckedAt,
        List<VehicleAttributeSnapshot> attributes,
        boolean registryDataVisible) {

    public static final String STATUS_VERIFIED = "REGISTRY_VERIFIED";

    /** Full read model (registryDataVisible). */
    public VehicleSnapshot(UUID id, String countryCode, String plate, String status, boolean transferBlocked,
                           String transferBlockReason, Instant registryCheckedAt,
                           List<VehicleAttributeSnapshot> attributes) {
        this(id, countryCode, plate, status, transferBlocked, transferBlockReason, registryCheckedAt, attributes, true);
    }

    /**
     * The same vehicle without its registry data (attributes, encumbrance block, registry date): what the owner of a
     * draft listing sees when the current registry data is not theirs (security re-check, R1).
     */
    public VehicleSnapshot withoutRegistryData() {
        return new VehicleSnapshot(id, countryCode, plate, status, false, null, null, List.of(), false);
    }

    public boolean isRegistryVerified() {
        return STATUS_VERIFIED.equals(status);
    }

    public Optional<String> attribute(String key) {
        return attributes.stream()
                .filter(attribute -> attribute.key().equals(key))
                .map(VehicleAttributeSnapshot::value)
                .findFirst();
    }
}
