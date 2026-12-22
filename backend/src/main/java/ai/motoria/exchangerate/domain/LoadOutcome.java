package ai.motoria.exchangerate.domain;

/**
 * Result of a load. OK: rates stored; UP_TO_DATE: nothing was missing (no call); EMPTY: the BCCR answered without
 * rates for the range; SKIPPED: the service is disabled or has no credentials (no call); FAILED: the call or the
 * answer failed after the retries.
 */
public enum LoadOutcome {
    OK,
    UP_TO_DATE,
    EMPTY,
    SKIPPED,
    FAILED
}
