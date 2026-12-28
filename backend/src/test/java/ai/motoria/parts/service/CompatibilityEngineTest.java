package ai.motoria.parts.service;

import ai.motoria.common.domain.TireSize;
import ai.motoria.parts.domain.BoltPattern;
import ai.motoria.parts.domain.DriveRequirement;
import ai.motoria.parts.domain.FitStatus;
import ai.motoria.parts.domain.OfferData;
import ai.motoria.parts.domain.PartOffer;
import ai.motoria.parts.domain.PartsTestData;
import ai.motoria.parts.domain.ProductCondition;
import ai.motoria.parts.domain.TireSpec;
import ai.motoria.parts.domain.TireUsage;
import ai.motoria.parts.domain.VehicleFit;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** add-accesorios-compatibles: every rule of the compatibility engine. */
class CompatibilityEngineTest {

    private static final UUID STORE = UUID.randomUUID();

    /** Mitsubishi Montero Sport 2014 4x4 with low range, 265/65R17, 6×139.7, center 67.1, ET +10…+46. */
    private static final CompatibilityEngine.Vehicle MONTERO = new CompatibilityEngine.Vehicle("MITSUBISHI",
            "MITSUBISHI.MONTERO-SPORT", 2014, "FOUR_WD", "SUV", new TireSize(265, 65, 17),
            new BoltPattern(6, new BigDecimal("139.7")), new BigDecimal("67.1"), 10, 46);

    private static final CompatibilityEngine.Vehicle COROLLA = new CompatibilityEngine.Vehicle("TOYOTA",
            "TOYOTA.COROLLA", 2019, "FWD", "SEDAN", new TireSize(205, 55, 16),
            new BoltPattern(5, new BigDecimal("114.3")), new BigDecimal("60.1"), 35, 50);

    private static final CompatibilityEngine.Vehicle UNKNOWN_CAR = new CompatibilityEngine.Vehicle("MITSUBISHI",
            "MITSUBISHI.MONTERO-SPORT", 2014, null, null, null, null, null, null, null);

    private static PartOffer tire(int width, int profile, int rim) {
        return PartOffer.create(STORE, new OfferData("llantas", ProductCondition.NEW, UUID.randomUUID(), "A/T",
                null, TireSpec.of(new TireSize(width, profile, rim), 112, "T", TireUsage.AT, 2026, 2026), Map.of(),
                true, List.of(), List.of(), null, BigDecimal.valueOf(118_500), 10, true, true, false, null, null, null,
                "SAN_JOSE", "Escazú", null));
    }

    private static PartOffer wheel(Map<String, String> attributes) {
        return PartOffer.create(STORE, PartsTestData.product("aros", ProductCondition.NEW, UUID.randomUUID(), 96_000,
                false, List.of(), attributes));
    }

    private static PartOffer accessory(boolean universal, List<VehicleFit> fits) {
        return PartsTestData.item(STORE, "off-road", 189_000, universal, fits);
    }

    private static List<String> codes(CompatibilityEngine.Verdict verdict) {
        return verdict.reasons().stream().map(CompatibilityEngine.Reason::code).toList();
    }

    // ---------- tires ----------

    @Test
    void theSameTireSizeFits() {
        CompatibilityEngine.Verdict verdict = CompatibilityEngine.check(MONTERO, tire(265, 65, 17), false);
        assertEquals(FitStatus.FITS, verdict.status());
        assertEquals(List.of("SAME_TIRE_SIZE"), codes(verdict));
    }

    @Test
    void oneSizeLargerFitsWithTheDiameterAndTheSpeedometer() {
        CompatibilityEngine.Verdict verdict = CompatibilityEngine.check(MONTERO, tire(265, 70, 17), false);
        assertEquals(FitStatus.FITS_WITH_NOTE, verdict.status());
        CompatibilityEngine.Reason reason = verdict.reasons().get(0);
        assertEquals("TIRE_SIZE_DIFF", reason.code());
        assertEquals("27", reason.values().get(0), "26.5 mm more of overall diameter");
        assertEquals("3.3", reason.values().get(1), "the speedometer reads 3.3 % lower");
        assertEquals("265/65 R17", reason.values().get(2));
    }

    @Test
    void aMuchLargerTireOrAnotherRimDoesNotFit() {
        CompatibilityEngine.Verdict tooBig = CompatibilityEngine.check(MONTERO, tire(285, 75, 17), false);
        assertEquals(FitStatus.NO_FIT, tooBig.status());
        assertEquals(List.of("TIRE_TOO_DIFFERENT"), codes(tooBig));
        CompatibilityEngine.Verdict otherRim = CompatibilityEngine.check(MONTERO, tire(265, 60, 18), false);
        assertEquals(FitStatus.NO_FIT, otherRim.status());
        assertEquals(List.of("18", "17"), otherRim.reasons().get(0).values());
    }

    @Test
    void withoutTheCarSizeATireIsNeverSaidToFit() {
        CompatibilityEngine.Verdict verdict = CompatibilityEngine.check(UNKNOWN_CAR, tire(265, 65, 17), false);
        assertEquals(FitStatus.UNKNOWN, verdict.status());
        assertEquals(List.of("TIRE_SIZE_UNKNOWN"), codes(verdict));
    }

    // ---------- wheels ----------

    @Test
    void aWheelWithThePatternAndCenterFits() {
        CompatibilityEngine.Verdict verdict = CompatibilityEngine.check(MONTERO, wheel(Map.of("rimDiameter", "17",
                "boltPattern", "6x139.7", "rimWidth", "8", "offset", "10", "centerBore", "67.1")), true);
        assertEquals(FitStatus.FITS, verdict.status());
        assertEquals(List.of("BOLT_PATTERN_OK", "CENTER_BORE_OK"), codes(verdict));
    }

    @Test
    void anotherBoltPatternDoesNotFitAndSaysBoth() {
        CompatibilityEngine.Verdict verdict = CompatibilityEngine.check(MONTERO, wheel(Map.of("rimDiameter", "18",
                "boltPattern", "5x114.3", "centerBore", "73.1")), true);
        assertEquals(FitStatus.NO_FIT, verdict.status());
        assertEquals("BOLT_PATTERN", verdict.reasons().get(0).code());
        assertEquals(List.of("5x114.3", "6x139.7"), verdict.reasons().get(0).values());
    }

    @Test
    void aLargerCenterNeedsARingAndASmallerOneDoesNotFit() {
        CompatibilityEngine.Verdict ring = CompatibilityEngine.check(MONTERO, wheel(Map.of("rimDiameter", "17",
                "boltPattern", "6x139.7", "centerBore", "106.1")), true);
        assertEquals(FitStatus.FITS_WITH_NOTE, ring.status());
        assertTrue(codes(ring).contains("CENTER_RING"));
        CompatibilityEngine.Verdict small = CompatibilityEngine.check(MONTERO, wheel(Map.of("rimDiameter", "17",
                "boltPattern", "6x139.7", "centerBore", "60.1")), true);
        assertEquals(FitStatus.NO_FIT, small.status());
        assertEquals(List.of("CENTER_BORE_SMALL"), codes(small));
    }

    @Test
    void anotherDiameterOrAnOffsetOutOfRangeAreNotes() {
        CompatibilityEngine.Verdict verdict = CompatibilityEngine.check(MONTERO, wheel(Map.of("rimDiameter", "18",
                "boltPattern", "6×139,7", "offset", "-12", "centerBore", "67.1")), true);
        assertEquals(FitStatus.FITS_WITH_NOTE, verdict.status());
        assertEquals(List.of("RIM_DIAMETER", "OFFSET_OUT", "BOLT_PATTERN_OK", "CENTER_BORE_OK"), codes(verdict));
        assertEquals(List.of("-12", "10", "46"), verdict.reasons().get(1).values());
    }

    @Test
    void aWheelWithoutCenterOrACarWithoutPatternIsToConfirm() {
        CompatibilityEngine.Verdict noBore = CompatibilityEngine.check(MONTERO, wheel(Map.of("rimDiameter", "17",
                "boltPattern", "6x139.7")), true);
        assertEquals(FitStatus.UNKNOWN, noBore.status());
        assertEquals(List.of("CENTER_BORE_UNKNOWN"), codes(noBore));
        CompatibilityEngine.Verdict noPattern = CompatibilityEngine.check(UNKNOWN_CAR, wheel(Map.of("rimDiameter",
                "17", "boltPattern", "6x139.7", "centerBore", "67.1")), true);
        assertEquals(FitStatus.UNKNOWN, noPattern.status());
        assertEquals(List.of("BOLT_PATTERN_UNKNOWN"), codes(noPattern));
    }

    @Test
    void aWheelWithoutPatternFallsBackToTheDeclaredVehicles() {
        PartOffer declared = PartOffer.create(STORE, PartsTestData.product("aros", ProductCondition.NEW,
                UUID.randomUUID(), 96_000, false, List.of(new VehicleFit("TOYOTA", "TOYOTA.COROLLA", 2014, 2020)),
                Map.of("rimDiameter", "16")));
        assertEquals(FitStatus.FITS, CompatibilityEngine.check(COROLLA, declared, true).status());
        assertEquals(FitStatus.NO_FIT, CompatibilityEngine.check(MONTERO, declared, true).status());
    }

    // ---------- traction, body, declared vehicles and notes ----------

    @Test
    void aFourByFourProductNeedsAFourByFour() {
        PartOffer snorkel = accessory(true, List.of());
        snorkel.requirements(DriveRequirement.FOUR_BY_FOUR, List.of(), null);
        assertEquals(FitStatus.FITS, CompatibilityEngine.check(MONTERO, snorkel, false).status());
        CompatibilityEngine.Verdict corolla = CompatibilityEngine.check(COROLLA, snorkel, false);
        assertEquals(FitStatus.NO_FIT, corolla.status());
        assertEquals(List.of("REQUIRES_FOUR_BY_FOUR"), codes(corolla));
        assertEquals(FitStatus.UNKNOWN, CompatibilityEngine.check(UNKNOWN_CAR, snorkel, false).status());

        PartOffer lowRange = accessory(true, List.of());
        lowRange.requirements(DriveRequirement.LOW_RANGE, List.of(), null);
        CompatibilityEngine.Vehicle noLow = new CompatibilityEngine.Vehicle("MITSUBISHI", "MITSUBISHI.MONTERO-SPORT",
                2014, "FOUR_WD_NO_LOW", "SUV", null, null, null, null, null);
        assertEquals(FitStatus.NO_FIT, CompatibilityEngine.check(noLow, lowRange, false).status());
        PartOffer awd = accessory(true, List.of());
        awd.requirements(DriveRequirement.AWD_OR_4X4, List.of(), null);
        assertEquals(FitStatus.FITS, CompatibilityEngine.check(noLow, awd, false).status());
    }

    @Test
    void theBodyTypesOfTheProductAreChecked() {
        PartOffer rack = accessory(true, List.of());
        rack.requirements(null, List.of("suv", "PICKUP"), null);
        assertEquals(List.of("SUV", "PICKUP"), rack.getBodyTypes());
        assertEquals(FitStatus.FITS, CompatibilityEngine.check(MONTERO, rack, false).status());
        assertEquals(FitStatus.NO_FIT, CompatibilityEngine.check(COROLLA, rack, false).status());
        assertEquals(FitStatus.UNKNOWN, CompatibilityEngine.check(UNKNOWN_CAR, rack, false).status());
    }

    @Test
    void declaredVehiclesUniversalAndUndeclared() {
        PartOffer forMontero = accessory(false, List.of(new VehicleFit("MITSUBISHI", "MITSUBISHI.MONTERO-SPORT",
                2009, 2015)));
        assertEquals(List.of("DECLARED_FIT"), codes(CompatibilityEngine.check(MONTERO, forMontero, false)));
        CompatibilityEngine.Verdict other = CompatibilityEngine.check(COROLLA, forMontero, false);
        assertEquals(FitStatus.NO_FIT, other.status());
        assertEquals(List.of("NOT_FOR_MODEL"), codes(other));
        CompatibilityEngine.Vehicle makeOnly = new CompatibilityEngine.Vehicle("MITSUBISHI", null, null, null, null,
                null, null, null, null, null);
        assertEquals(FitStatus.UNKNOWN, CompatibilityEngine.check(makeOnly, forMontero, false).status());
        CompatibilityEngine.Verdict universal = CompatibilityEngine.check(COROLLA, accessory(true, List.of()), false);
        assertEquals(List.of("UNIVERSAL"), codes(universal));
        CompatibilityEngine.Verdict undeclared = CompatibilityEngine.check(MONTERO, accessory(false, List.of()),
                false);
        assertEquals(FitStatus.UNKNOWN, undeclared.status());
        assertTrue(undeclared.undeclared());
        assertFalse(undeclared.shown());
    }

    @Test
    void theNoteOfTheStoreTurnsAFitAmber() {
        PartOffer mudTire = tire(265, 65, 17);
        mudTire.requirements(null, List.of(), "Calza con nivelación de 1\"");
        CompatibilityEngine.Verdict verdict = CompatibilityEngine.check(MONTERO, mudTire, false);
        assertEquals(FitStatus.FITS_WITH_NOTE, verdict.status());
        assertEquals("STORE_NOTE", verdict.reasons().get(0).code());
        assertEquals(List.of("Calza con nivelación de 1\""), verdict.reasons().get(0).values());
        assertTrue(verdict.shown());
    }

    @Test
    void aBlockWinsOverEverythingElse() {
        PartOffer bumper = accessory(false, List.of(new VehicleFit("TOYOTA", "TOYOTA.HILUX", null, null)));
        bumper.requirements(DriveRequirement.FOUR_BY_FOUR, List.of(), "Requiere base");
        CompatibilityEngine.Verdict verdict = CompatibilityEngine.check(MONTERO, bumper, false);
        assertEquals(FitStatus.NO_FIT, verdict.status());
        assertEquals(List.of("NOT_FOR_MODEL"), codes(verdict));
    }

    @Test
    void boltPatternsAreReadInEveryWriting() {
        assertEquals("6x139.7", BoltPattern.parse("6×139,7").orElseThrow().code());
        assertEquals("5x114.3", BoltPattern.parse(" 5 X 114.3 ").orElseThrow().code());
        assertEquals("4x100", BoltPattern.parse("4x100").orElseThrow().code());
        assertTrue(BoltPattern.parse("6-139").isEmpty());
        assertTrue(BoltPattern.parse("2x100").isEmpty());
        assertEquals(DriveRequirement.LOW_RANGE, DriveRequirement.parse("4x4_baja"));
    }
}
