package ai.motoria.inspection.domain;

/**
 * Severity of a diagnostic trouble code (add-lectura-obd, design D3), from the most to the least serious. CRITICAL
 * suspends the «Motoria Trust Verified» seal (mechanical risk); HIGH, MEDIUM and LOW are visible observations; INFO is
 * informative only.
 */
public enum DtcSeverity {
    CRITICAL,
    HIGH,
    MEDIUM,
    LOW,
    INFO;

    /** true when this severity is at least as serious as {@code other}. */
    public boolean atLeast(DtcSeverity other) {
        return ordinal() <= other.ordinal();
    }

    /** The less serious of both: caps a severity (a pending code is at most LOW). */
    public DtcSeverity atMost(DtcSeverity cap) {
        return ordinal() >= cap.ordinal() ? this : cap;
    }
}
