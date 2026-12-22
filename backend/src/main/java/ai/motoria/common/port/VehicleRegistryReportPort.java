package ai.motoria.common.port;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Implemented by {@code vehicle} (add-informe-vehiculo): the registry data of a vehicle as the «Informe Motoria»
 * composes it. Owner data (name, identity hash) is never returned. The VIN, the engine number and the free text of the
 * encumbrances are returned so the report can decode the VIN and show the annotations to whoever may read them: the
 * report module decides what each reader sees.
 */
public interface VehicleRegistryReportPort {

    Optional<RegistryReport> find(UUID vehicleId);

    /** The vehicle registered for a plate (compared by its key: upper case letters and digits only). */
    Optional<UUID> findVehicleId(String countryCode, String plateKey);

    /**
     * @param status       REGISTRY_PENDING, REGISTRY_IN_REVIEW, REGISTRY_VERIFIED or REGISTRY_REJECTED
     * @param source       DOCUMENT (registry PDF) or AGREEMENT (Credid); null while there is no registry data
     * @param attributes   registry values, owner data excluded (VIN and ENGINE_NUMBER included)
     * @param extras       optional registry data whose Credid field is configurable (add-informe-vehiculo, design D3):
     *                     empty until the field names are confirmed and configured
     */
    record RegistryReport(UUID vehicleId, String countryCode, String plate, String status, String source,
                          Instant checkedAt, boolean transferBlocked, List<Attribute> attributes,
                          List<Encumbrance> encumbrances, List<Extra> extras) {

        public static final String STATUS_VERIFIED = "REGISTRY_VERIFIED";

        public RegistryReport {
            attributes = attributes == null ? List.of() : List.copyOf(attributes);
            encumbrances = encumbrances == null ? List.of() : List.copyOf(encumbrances);
            extras = extras == null ? List.of() : List.copyOf(extras);
        }

        public boolean verified() {
            return STATUS_VERIFIED.equals(status);
        }

        public Optional<String> attribute(String key) {
            return attributes.stream().filter(attribute -> attribute.key().equals(key)).map(Attribute::value)
                    .findFirst();
        }

        public Optional<Extra> extra(String key) {
            return extras.stream().filter(extra -> extra.key().equals(key)).findFirst();
        }
    }

    /** @param publicValue false for the identifiers that are never shown outside the backoffice (VIN, engine number) */
    record Attribute(String key, String value, boolean publicValue) {
    }

    /**
     * @param type        PLEDGE, SEIZURE, ANNOTATION, COLLISION or OTHER, as the registry document or the agreement
     *                    reported it
     * @param description text as received (it may name people: not for the public)
     */
    record Encumbrance(String type, String description, boolean blocksTransfer) {
    }

    /**
     * @param key   TRANSFER_COUNT, REGISTRATION_DATE, COLLISION_ANNOTATION or ANNOTATIONS
     * @param value text as the registry sent it, never interpreted
     */
    record Extra(String key, String value, String source, Instant observedAt) {
    }
}
