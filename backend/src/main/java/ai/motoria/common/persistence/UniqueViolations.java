package ai.motoria.common.persistence;

import org.hibernate.exception.ConstraintViolationException;

import java.sql.SQLException;
import java.util.IdentityHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * Detects a unique-constraint violation anywhere in an exception chain (PostgreSQL SQLState 23505).
 * Used by the concurrent-creation pattern: create in its own transaction, and on a duplicate re-read the winner.
 */
public final class UniqueViolations {

    static final String UNIQUE_VIOLATION_SQL_STATE = "23505";

    private UniqueViolations() {
    }

    public static boolean isUniqueViolation(Throwable throwable) {
        Map<Throwable, Boolean> seen = new IdentityHashMap<>();
        Throwable current = throwable;
        while (current != null && seen.put(current, Boolean.TRUE) == null) {
            if (current instanceof ConstraintViolationException violation) {
                String sqlState = violation.getSQLState();
                if (sqlState == null || UNIQUE_VIOLATION_SQL_STATE.equals(sqlState)) {
                    return true;
                }
            } else if (current instanceof SQLException sqlException
                    && UNIQUE_VIOLATION_SQL_STATE.equals(sqlException.getSQLState())) {
                return true;
            }
            current = current.getCause();
        }
        return false;
    }

    /**
     * Name of the violated constraint as Hibernate extracted it (lower case), searching the whole exception chain;
     * empty when the chain has no {@link ConstraintViolationException} with a name. Reads the exception only: it never
     * queries the database, so it is safe inside the catch of an aborted transaction.
     */
    public static Optional<String> constraintName(Throwable throwable) {
        Map<Throwable, Boolean> seen = new IdentityHashMap<>();
        Throwable current = throwable;
        while (current != null && seen.put(current, Boolean.TRUE) == null) {
            if (current instanceof ConstraintViolationException violation && violation.getConstraintName() != null) {
                return Optional.of(violation.getConstraintName().toLowerCase(Locale.ROOT));
            }
            current = current.getCause();
        }
        return Optional.empty();
    }

    /** True when the violated constraint is the given one (the name may come qualified with its schema). */
    public static boolean isViolationOf(Throwable throwable, String constraint) {
        String expected = constraint.toLowerCase(Locale.ROOT);
        return constraintName(throwable)
                .map(name -> name.equals(expected) || name.endsWith("." + expected))
                .orElse(false);
    }
}
