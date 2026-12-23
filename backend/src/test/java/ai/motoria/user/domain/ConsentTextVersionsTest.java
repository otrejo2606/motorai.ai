package ai.motoria.user.domain;

import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ConsentTextVersionsTest {

    private static final String CURRENT = "2027-03";

    @Test
    void withoutHistoryTheVersionIsTheCurrentOne() {
        assertEquals(CURRENT, ConsentTextVersions.parse(null).at(Instant.parse("2026-12-23T00:00:00Z"), CURRENT));
        assertEquals(CURRENT, ConsentTextVersions.parse("  ").at(Instant.parse("2026-12-23T00:00:00Z"), CURRENT));
    }

    @Test
    void theVersionIsTheLastOnePublishedBeforeTheMoment() {
        // Out of order on purpose: the history is sorted by date.
        ConsentTextVersions versions = ConsentTextVersions.parse("2027-03@2027-03-15T06:00:00Z, 2026-11@2026-11-01");
        assertEquals("2026-11", versions.at(Instant.parse("2026-12-23T02:30:00Z"), CURRENT));
        assertEquals("2026-11", versions.at(Instant.parse("2027-03-15T05:59:59Z"), CURRENT));
        assertEquals("2027-03", versions.at(Instant.parse("2027-03-15T06:00:00Z"), CURRENT));
        assertEquals("2027-03", versions.at(Instant.parse("2028-01-01T00:00:00Z"), CURRENT));
    }

    @Test
    void aMomentBeforeTheHistoryUsesTheCurrentVersion() {
        ConsentTextVersions versions = ConsentTextVersions.parse("2026-11@2026-11-01");
        assertEquals(CURRENT, versions.at(Instant.parse("2026-10-31T23:59:59Z"), CURRENT));
    }

    @Test
    void aMalformedHistoryIsRejectedAtStartup() {
        assertThrows(IllegalArgumentException.class, () -> ConsentTextVersions.parse("2026-11"));
        assertThrows(IllegalArgumentException.class, () -> ConsentTextVersions.parse("@2026-11-01"));
        assertThrows(IllegalArgumentException.class, () -> ConsentTextVersions.parse("2026-11@noviembre"));
    }
}
