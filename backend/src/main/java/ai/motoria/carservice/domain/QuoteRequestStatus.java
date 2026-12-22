package ai.motoria.carservice.domain;

/** OPEN while partners answer and the customer chooses; BOOKED once a quote was accepted; CLOSED without a choice. */
public enum QuoteRequestStatus {
    OPEN,
    BOOKED,
    CLOSED,
    CANCELLED
}
