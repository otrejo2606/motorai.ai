package ai.motoria.inspection.domain;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Odometer rules (inspeccion-ia "Verificacion del kilometraje").
 */
class OdometerPolicyTest {

    private static final OdometerPolicy.Settings SETTINGS = new OdometerPolicy.Settings(0.80, 500, 0.10);

    @Test
    void lowerThanAConfirmedReadingOfThePlateShouldBeARollback() {
        OdometerPolicy.Result result = OdometerPolicy.evaluate(
                new OdometerPolicy.Input(80_000, 0.95, 80_000, 120_000, null), SETTINGS);

        assertTrue(result.usable());
        assertEquals(List.of(AlertCode.ODOMETER_ROLLBACK), codes(result));
        assertTrue(AlertCode.ODOMETER_ROLLBACK.fraudSignal());
        assertTrue(AlertCode.ODOMETER_ROLLBACK.requiresReview());
    }

    @Test
    void differenceInsideTheToleranceShouldNotRaiseAlerts() {
        OdometerPolicy.Result result = OdometerPolicy.evaluate(
                new OdometerPolicy.Input(119_800, 0.95, 120_000, 120_000, 119_000), SETTINGS);

        assertTrue(result.usable());
        assertTrue(result.alerts().isEmpty());
    }

    @Test
    void lowConfidenceReadingShouldBeUnreadable() {
        OdometerPolicy.Result result = OdometerPolicy.evaluate(
                new OdometerPolicy.Input(50_000, 0.40, 50_000, null, null), SETTINGS);

        assertFalse(result.usable());
        assertEquals(List.of(AlertCode.ODOMETER_UNREADABLE), codes(result));
    }

    @Test
    void analystReadingWithoutConfidenceShouldBeTrusted() {
        OdometerPolicy.Result result = OdometerPolicy.evaluate(
                new OdometerPolicy.Input(50_000, null, 50_000, null, null), SETTINGS);

        assertTrue(result.usable());
        assertTrue(result.alerts().isEmpty());
    }

    @Test
    void lowerThanAnEarlierDeclaredMileageShouldBeAMediumAlert() {
        OdometerPolicy.Result result = OdometerPolicy.evaluate(
                new OdometerPolicy.Input(60_000, 0.90, 60_000, null, 90_000), SETTINGS);

        assertEquals(List.of(AlertCode.ODOMETER_BELOW_DECLARED_HISTORY), codes(result));
        assertEquals(AlertSeverity.MEDIUM, AlertCode.ODOMETER_BELOW_DECLARED_HISTORY.severity());
    }

    @Test
    void readingFarFromTheDeclaredMileageShouldBeFlagged() {
        OdometerPolicy.Result result = OdometerPolicy.evaluate(
                new OdometerPolicy.Input(150_000, 0.90, 100_000, null, null), SETTINGS);

        assertEquals(List.of(AlertCode.ODOMETER_DECLARED_MISMATCH), codes(result));
    }

    @Test
    void milesShouldBeConvertedToKilometers() {
        assertEquals(16_093, OdometerPolicy.toKilometers("10000", "MI"));
        assertEquals(10_000, OdometerPolicy.toKilometers("10000", "KM"));
        assertNull(OdometerPolicy.toKilometers("", "KM"));
    }

    private static List<AlertCode> codes(OdometerPolicy.Result result) {
        return result.alerts().stream().map(AlertDraft::code).toList();
    }
}
