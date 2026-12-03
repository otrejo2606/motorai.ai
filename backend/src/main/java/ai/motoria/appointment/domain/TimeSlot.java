package ai.motoria.appointment.domain;

import java.time.Instant;
import java.util.Objects;

/**
 * A slot as an instant range, start included and end excluded.
 */
public record TimeSlot(Instant startsAt, Instant endsAt) {

    public TimeSlot {
        Objects.requireNonNull(startsAt);
        Objects.requireNonNull(endsAt);
        if (!endsAt.isAfter(startsAt)) {
            throw new IllegalArgumentException("A slot must end after it starts");
        }
    }

    public boolean overlaps(TimeSlot other) {
        return startsAt.isBefore(other.endsAt) && other.startsAt.isBefore(endsAt);
    }
}
