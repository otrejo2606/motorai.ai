package ai.motoria.inspection.domain;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import static ai.motoria.inspection.domain.TiveCardParserTest.fixture;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** add-lectura-tive-dekra: classification of the defects and validations against the listing. */
class TivePolicyTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 22);
    private static final TivePolicy.Settings SETTINGS = TivePolicy.Settings.defaults();

    private static TivePolicy.Check check(List<TivePolicy.Check> checks, String code) {
        return checks.stream().filter(check -> check.code().equals(code)).findFirst().orElseThrow();
    }

    @Test
    void favorableCardMatchingTheListing() {
        TiveData data = TiveCardParser.parse(fixture("01-favorable.txt"));
        TivePolicy.Expected expected = new TivePolicy.Expected("TVE-101", "9ZZTVE01FAV000101", "Toyota", "Rav4", 2019,
                61000, null);

        TivePolicy.Assessment assessment = TivePolicy.assess(data, SETTINGS, TODAY);
        List<TivePolicy.Check> checks = TivePolicy.validate(data, expected, SETTINGS, TODAY);

        assertEquals(TiveOutcome.FAVORABLE, assessment.outcome());
        assertTrue(assessment.valid());
        assertTrue(assessment.rtvCurrent());
        assertFalse(assessment.suspendsSeal());
        assertEquals(TiveCheckLevel.OK, TivePolicy.worst(checks), checks.toString());
    }

    @Test
    void minorDefectsAreAmberAndTheRtvStillCounts() {
        TivePolicy.Assessment assessment = TivePolicy.assess(TiveCardParser.parse(fixture("02-favorable-leves.txt")),
                SETTINGS, TODAY);

        assertEquals(TiveOutcome.FAVORABLE_MINOR, assessment.outcome());
        assertTrue(assessment.rtvCurrent());
        assertTrue(assessment.defects().stream().allMatch(defect -> defect.effect() == TiveEffect.OBSERVATION));
    }

    @Test
    void graveDefectRequiresANewInspectionWithTheDeadline() {
        TiveData data = TiveCardParser.parse(fixture("03-desfavorable-grave.txt"));

        TivePolicy.Assessment assessment = TivePolicy.assess(data, SETTINGS, TODAY);
        List<TivePolicy.Check> checks = TivePolicy.validate(data, TivePolicy.Expected.NONE, SETTINGS, TODAY);

        assertEquals(TiveOutcome.UNFAVORABLE, assessment.outcome());
        assertTrue(assessment.requiresReinspection());
        assertEquals(LocalDate.of(2027, 1, 15), assessment.reinspectionDeadline());
        assertFalse(assessment.rtvCurrent());
        assertFalse(assessment.suspendsSeal());
        assertEquals(TiveCheckLevel.OK, check(checks, "RESULT_COHERENCE").level());
        TivePolicy.Check reinspection = check(checks, "REINSPECTION_DATE");
        assertEquals(TiveCheckLevel.OK, reinspection.level());
        assertTrue(reinspection.message().contains("Requiere nueva inspección DEKRA"));
    }

    @Test
    void veryGraveDefectSuspendsTheSeal() {
        TivePolicy.Assessment assessment = TivePolicy.assess(TiveCardParser.parse(fixture("04-muy-grave.txt")),
                SETTINGS, TODAY);

        assertEquals(TiveOutcome.DANGEROUS, assessment.outcome());
        assertTrue(assessment.suspendsSeal());
        assertTrue(assessment.requiresReinspection());
    }

    @Test
    void theEffectOfEachRatingIsConfigurable() {
        Map<TiveRating, TiveEffect> effects = new EnumMap<>(TiveRating.class);
        effects.put(TiveRating.GRAVE, TiveEffect.SUSPEND_SEAL);
        TivePolicy.Settings strict = new TivePolicy.Settings(effects, 12, 1000);

        TivePolicy.Assessment assessment = TivePolicy.assess(TiveCardParser.parse(fixture("03-desfavorable-grave.txt")),
                strict, TODAY);

        assertEquals(TiveOutcome.DANGEROUS, assessment.outcome());
        assertTrue(assessment.suspendsSeal());
    }

    @Test
    void incoherentCardRaisesErrorsAndAlerts() {
        TiveData data = TiveCardParser.parse(fixture("05-incoherente.txt"));
        TivePolicy.Expected expected = new TivePolicy.Expected("CL505505", "9ZZTVE051NC000505", "Isuzu", "D-Max", 2015,
                120000, 130000);

        List<TivePolicy.Check> checks = TivePolicy.validate(data, expected, SETTINGS, TODAY);

        assertEquals(TiveCheckLevel.ERROR, check(checks, "RESULT_COHERENCE").level());
        assertEquals(TiveCheckLevel.ERROR, check(checks, "ODOMETER_ORDER").level());
        assertEquals(TiveCheckLevel.ERROR, check(checks, "VALIDITY").level());
        assertEquals(TiveCheckLevel.ALERT, check(checks, "INSPECTION_AGE").level());
        assertEquals(TiveCheckLevel.ERROR, check(checks, "YEAR").level());
        TivePolicy.Check declared = check(checks, "ODOMETER_DECLARED");
        assertEquals(TiveCheckLevel.ALERT, declared.level());
        assertTrue(declared.message().contains("Corrija el kilometraje del anuncio"));
        // Redacción: un dato por verificar, nunca una acusación.
        assertTrue(checks.stream().noneMatch(check -> check.message().contains("alteraci")));
        assertEquals(TiveCheckLevel.ALERT, check(checks, "ODOMETER_INSPECTION").level());
        assertEquals(TiveCheckLevel.OK, check(checks, "PLATE").level());
        assertEquals(TiveCheckLevel.ERROR, TivePolicy.worst(checks));
    }

    @Test
    void plateAndVinMismatchAreErrors() {
        TiveData data = TiveCardParser.parse(fixture("01-favorable.txt"));
        TivePolicy.Expected other = new TivePolicy.Expected("XYZ999", "9ZZOTHER0VIN00001", "Toyota", "RAV4", 2019, null,
                null);

        List<TivePolicy.Check> checks = TivePolicy.validate(data, other, SETTINGS, TODAY);

        assertEquals(TiveCheckLevel.ERROR, check(checks, "PLATE").level());
        assertEquals(TiveCheckLevel.ERROR, check(checks, "VIN").level());
        assertTrue(check(checks, "PLATE").message().startsWith("La placa de la tarjeta (TVE101)"));
    }

    @Test
    void messagesUseUsted() {
        TiveData data = TiveCardParser.parse(fixture("05-incoherente.txt"));
        List<TivePolicy.Check> checks = TivePolicy.validate(data, new TivePolicy.Expected("AAA111", "9ZZOTHER0VIN00001",
                "Ford", "Ranger", 2010, 100, 100), SETTINGS, TODAY);

        for (TivePolicy.Check check : checks) {
            String message = check.message().toLowerCase();
            assertFalse(message.matches(".*\\b(vos|tenés|subí|revisá|podés|sos)\\b.*"), message);
        }
    }
}
