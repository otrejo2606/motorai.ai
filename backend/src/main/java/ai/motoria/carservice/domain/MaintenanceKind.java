package ai.motoria.carservice.domain;

import java.util.Locale;

/**
 * Which maintenance a service of the category {@link ServiceCategory#MAINTENANCE} is (add-costo-de-uso). It is the key
 * of «Mantenimiento estimado por servicio» of the listing: the prices the allied workshops publish for the same kind
 * are summarized together. Same list as the CHECK of V123.
 */
public enum MaintenanceKind {
    OIL_CHANGE,
    BRAKE_PADS,
    TUNE_UP,
    ALIGNMENT_BALANCE,
    TRANSMISSION_FLUID,
    COOLANT,
    BATTERY,
    TIMING_BELT,
    AIR_CONDITIONING,
    SCHEDULED_SERVICE;

    public static MaintenanceKind parse(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return valueOf(value.strip().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            return null;
        }
    }
}
