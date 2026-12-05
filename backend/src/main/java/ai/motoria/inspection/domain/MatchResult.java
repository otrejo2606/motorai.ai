package ai.motoria.inspection.domain;

/**
 * Result of comparing a value read in the photos with the registry: UNREADABLE when not read or read with too little
 * confidence, UNKNOWN when the registry has no value to compare.
 */
public enum MatchResult {
    MATCH,
    MISMATCH,
    UNREADABLE,
    UNKNOWN
}
