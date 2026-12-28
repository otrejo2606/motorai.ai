package ai.motoria.inspection.domain;

/**
 * Classification of what an inspection found for the «Motoria Trust Verified» seal (add-sello-trust-verified, design
 * D4). Critical denies the seal: an alert of HIGH severity, a fraud signal or a blocking alert (VIN or plate mismatch,
 * odometer rollback, reused photos, structural damage), and a SEVERE or STRUCTURAL damage. Everything else that still
 * counts is a minor observation, always shown next to the seal. Dismissed alerts and findings do not count.
 */
public final class SealFindingPolicy {

    public static final String ALERT_PREFIX = "ALERT_";
    public static final String DAMAGE_PREFIX = "DAMAGE_";

    private SealFindingPolicy() {
    }

    public static boolean isCritical(AlertCode code, AlertSeverity severity) {
        return severity == AlertSeverity.HIGH || code.fraudSignal() || code.blocking();
    }

    public static boolean isCritical(DamageSeverity severity) {
        return severity == DamageSeverity.SEVERE || severity == DamageSeverity.STRUCTURAL;
    }

    public static boolean counts(AlertStatus status) {
        return status != AlertStatus.DISMISSED;
    }

    public static String code(AlertCode code) {
        return ALERT_PREFIX + code.name();
    }

    public static String code(DamageSeverity severity) {
        return DAMAGE_PREFIX + severity.name();
    }
}
