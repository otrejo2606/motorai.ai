package ai.motoria.listing.domain;

/**
 * Cargo body of a commercial vehicle (add-caracteristicas-vehiculo design D9). Only declared when the commercial block
 * applies; REFRIGERATED enables the toggle REFRIGERATION_UNIT_WORKING.
 */
public enum CargoBodyType {
    OPEN_BED,
    CLOSED_BOX,
    REFRIGERATED,
    INSULATED,
    FLATBED,
    DUMP,
    TANKER,
    TOW,
    CRANE,
    CHASSIS_CAB,
    NONE
}
