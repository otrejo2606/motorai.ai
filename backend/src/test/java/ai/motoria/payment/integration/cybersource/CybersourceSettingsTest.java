package ai.motoria.payment.integration.cybersource;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** add-pagos-cybersource: profiles by logical id, chosen by currency; nothing tied to a particular acquirer. */
class CybersourceSettingsTest {

    @Test
    void theProfileOfANewChargeIsChosenByCurrency() {
        CybersourceSettings settings = CybersourceFixtures.settings("https://apitest.cybersource.com", "jwt");
        assertTrue(settings.problems().isEmpty(), settings.problems().toString());
        assertEquals("crc", settings.forNewCharge("CRC").orElseThrow().logicalId());
        assertEquals("usd", settings.forNewCharge("USD").orElseThrow().logicalId());
        assertTrue(settings.forNewCharge("EUR").isEmpty());
    }

    @Test
    void aProfileBeingRetiredStillServesItsChargesButTakesNoNewOnes() {
        CybersourceProfile old = new CybersourceProfile("banco-a", Set.of("CRC"), "m1", "p1", "a", "s", null, null,
                "k", CybersourceFixtures.REST_SECRET, false);
        CybersourceProfile current = new CybersourceProfile("banco-b", Set.of("CRC", "USD"), "m2", "p2", "a2", "s2",
                null, null, "k2", CybersourceFixtures.REST_SECRET, true);
        CybersourceSettings settings = new CybersourceSettings("production", CybersourceSettings.PRODUCTION_CHECKOUT,
                CybersourceSettings.PRODUCTION_REST, "jwt", "", "", "es-mx", "en-us", Duration.ofSeconds(5),
                List.of(old, current));
        assertEquals("banco-b", settings.forNewCharge("CRC").orElseThrow().logicalId());
        assertTrue(settings.byLogicalId("banco-a").isPresent());
    }

    @Test
    void incompleteOrInsecureConfigurationIsReportedWithoutSecrets() {
        CybersourceProfile incomplete = new CybersourceProfile("crc", Set.of("CRC"), "m", "p", "a",
                "super-secret-value", null, null, null, null, true);
        CybersourceSettings settings = new CybersourceSettings("staging", "http://insecure", "https://api", "basic",
                "http://motoria/receipt", "", "es-mx", "en-us", Duration.ofSeconds(5), List.of(incomplete));
        List<String> problems = settings.problems();
        assertTrue(problems.stream().anyMatch(problem -> problem.contains("environment")));
        assertTrue(problems.stream().anyMatch(problem -> problem.contains("rest-auth")));
        assertTrue(problems.stream().anyMatch(problem -> problem.contains("https")));
        assertTrue(problems.stream().anyMatch(problem -> problem.contains("rest-key-id")));
        assertFalse(problems.toString().contains("super-secret-value"));
        assertFalse(incomplete.toString().contains("super-secret-value"));
    }

    @Test
    void rotatedKeysStillVerifyResponses() {
        CybersourceProfile profile = CybersourceFixtures.crc();
        assertEquals(CybersourceFixtures.SECRET, profile.secretFor(CybersourceFixtures.ACCESS_KEY).orElseThrow());
        assertEquals(CybersourceFixtures.OLD_SECRET, profile.secretFor(CybersourceFixtures.OLD_ACCESS_KEY).orElseThrow());
        assertTrue(profile.secretFor("unknown").isEmpty());
    }

    @Test
    void currenciesAreReadFromACommaSeparatedList() {
        assertEquals(Set.of("CRC", "USD"), CybersourceSettings.currencies(" crc, USD ,"));
    }
}
