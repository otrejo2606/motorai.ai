package ai.motoria.inspection.domain;

/**
 * Whether a code suspends the «Motoria Trust Verified» seal (add-lectura-obd, design D6): an active code (ACTIVE,
 * PERMANENT or UNKNOWN) at or above the configured severity (CRITICAL by default). HIGH, MEDIUM and LOW active codes are
 * observations (amber); pending, history and INFO codes are informative.
 */
public final class ObdCriticality {

    private ObdCriticality() {
    }

    public static boolean critical(ObdCodeStatus status, DtcSeverity severity, DtcSeverity threshold) {
        return status != null && status.countsAsActive() && severity != null && severity.atLeast(threshold);
    }

    /** Active code below the threshold that is still worth an observation (not INFO). */
    public static boolean observation(ObdCodeStatus status, DtcSeverity severity, DtcSeverity threshold) {
        return status != null && status.countsAsActive() && severity != null && severity != DtcSeverity.INFO
                && !severity.atLeast(threshold);
    }
}
