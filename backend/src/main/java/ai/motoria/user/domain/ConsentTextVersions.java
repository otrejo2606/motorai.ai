package ai.motoria.user.domain;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Which version of a consent text was in force at a given moment. The history is a comma-separated list of
 * {@code version@since} entries ({@code since} is an ISO date, taken at 00:00 UTC, or an ISO instant), for example
 * {@code 2026-11@2026-11-01,2027-03@2027-03-15T06:00:00Z}. It is only needed once the text changes: without history,
 * or for a moment before its first entry, the version is the one in force today.
 */
public final class ConsentTextVersions {

    private record Entry(String version, Instant since) {
    }

    private final List<Entry> entries;

    private ConsentTextVersions(List<Entry> entries) {
        this.entries = entries;
    }

    /**
     * @throws IllegalArgumentException when an entry is not {@code version@date}
     */
    public static ConsentTextVersions parse(String history) {
        List<Entry> entries = new ArrayList<>();
        if (history != null) {
            for (String raw : history.split(",")) {
                String item = raw.strip();
                if (item.isEmpty()) {
                    continue;
                }
                int at = item.indexOf('@');
                if (at <= 0 || at == item.length() - 1) {
                    throw new IllegalArgumentException("Consent text version history entry must be version@date: " + item);
                }
                entries.add(new Entry(item.substring(0, at).strip(), parseSince(item.substring(at + 1).strip())));
            }
        }
        entries.sort(Comparator.comparing(Entry::since));
        return new ConsentTextVersions(List.copyOf(entries));
    }

    private static Instant parseSince(String value) {
        try {
            return value.contains("T") ? Instant.parse(value) : LocalDate.parse(value).atStartOfDay(ZoneOffset.UTC).toInstant();
        } catch (DateTimeParseException exception) {
            throw new IllegalArgumentException("Consent text version history has an invalid date: " + value, exception);
        }
    }

    /** The version in force at {@code moment}; {@code current} when the history does not cover it. */
    public String at(Instant moment, String current) {
        String version = current;
        boolean covered = false;
        for (Entry entry : entries) {
            if (!entry.since().isAfter(moment)) {
                version = entry.version();
                covered = true;
            }
        }
        return covered ? version : current;
    }
}
