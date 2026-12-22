package ai.motoria.vehicle.domain;

/**
 * Optional registry data for the «Informe Motoria» (add-informe-vehiculo, design D3). Whether Credid delivers them is
 * NOT confirmed: each one is read only when its field name is configured
 * (motoria.vehicle.registry.credid.*-field, empty by default) and is kept as the text the registry sent.
 */
public enum RegistryExtraKey {
    /** Number of transfers (previous owners) of the vehicle. */
    TRANSFER_COUNT,
    /** Date the vehicle was first registered. */
    REGISTRATION_DATE,
    /** Annotation of a collision (parte) on the vehicle. */
    COLLISION_ANNOTATION,
    /** Annotations of the vehicle as text. */
    ANNOTATIONS
}
