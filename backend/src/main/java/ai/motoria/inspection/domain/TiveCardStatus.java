package ai.motoria.inspection.domain;

/**
 * Review state of a TIVE card uploaded by the seller (add-lectura-tive-dekra, design D4). Only a CONFIRMED card counts
 * for the listing, the traffic light and the seal; a newer card replaces the older one (SUPERSEDED).
 */
public enum TiveCardStatus {
    PENDING_REVIEW,
    CONFIRMED,
    REJECTED,
    SUPERSEDED
}
